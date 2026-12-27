package app.voxlocal.speech

import app.voxlocal.AppLog
import app.voxlocal.LogCode
import app.voxlocal.domain.audio.DurationCapPolicy
import app.voxlocal.domain.audio.ElapsedClock
import app.voxlocal.domain.audio.Pcm16Mono
import app.voxlocal.domain.audio.PcmResampler
import app.voxlocal.domain.audio.PcmStore
import app.voxlocal.domain.engine.EngineError
import app.voxlocal.domain.engine.PcmFrame
import app.voxlocal.domain.engine.SpeechRecognitionEngine
import app.voxlocal.domain.engine.SpeechSession
import app.voxlocal.domain.engine.TranscriptResult
import app.voxlocal.domain.history.HistoryId
import app.voxlocal.domain.history.HistoryRepository
import app.voxlocal.domain.history.NewHistoryEntry
import app.voxlocal.domain.history.TranscriptClipboard
import app.voxlocal.domain.model.InferenceGate
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.screen.HomePhase
import app.voxlocal.domain.session.AudioFailed
import app.voxlocal.domain.session.AudioInterrupted
import app.voxlocal.domain.session.AudioOverrun
import app.voxlocal.domain.session.CapReached
import app.voxlocal.domain.session.CancelRequested
import app.voxlocal.domain.session.Cancelled
import app.voxlocal.domain.session.CaptureClosed
import app.voxlocal.domain.session.CloseCapture
import app.voxlocal.domain.session.CloseReason
import app.voxlocal.domain.session.Completed
import app.voxlocal.domain.session.DeliveryFailed
import app.voxlocal.domain.session.DeliverySucceeded
import app.voxlocal.domain.session.DictationCoordinator
import app.voxlocal.domain.session.DictationState
import app.voxlocal.domain.session.DiscardAudio
import app.voxlocal.domain.session.DropResultWhenReady
import app.voxlocal.domain.session.EngineFailed
import app.voxlocal.domain.session.ExternalDelivery
import app.voxlocal.domain.session.NoExternalDelivery
import app.voxlocal.domain.session.FailReason
import app.voxlocal.domain.session.Failed
import app.voxlocal.domain.session.FocusLost
import app.voxlocal.domain.session.Idle
import app.voxlocal.domain.session.ImeReshowDeadlineElapsed
import app.voxlocal.domain.session.Insert
import app.voxlocal.domain.session.Inserting
import app.voxlocal.domain.session.MicReady
import app.voxlocal.domain.session.OpenPermissionScreen
import app.voxlocal.domain.session.PendingMic
import app.voxlocal.domain.session.Persist
import app.voxlocal.domain.session.Persisting
import app.voxlocal.domain.session.PolishFallback
import app.voxlocal.domain.session.PolishReady
import app.voxlocal.domain.session.PolishTranscript
import app.voxlocal.domain.session.Polishing
import app.voxlocal.domain.session.Recording
import app.voxlocal.domain.session.ReleaseMic
import app.voxlocal.domain.session.ResampleAndInfer
import app.voxlocal.domain.session.RowWriteFailed
import app.voxlocal.domain.session.RowWritten
import app.voxlocal.domain.session.SessionEffect
import app.voxlocal.domain.session.SessionEvent
import app.voxlocal.domain.session.SessionOrigin
import app.voxlocal.domain.session.SessionReducer
import app.voxlocal.domain.session.SessionState
import app.voxlocal.domain.session.ShowFailure
import app.voxlocal.domain.session.StartFailed
import app.voxlocal.domain.session.StartForegroundMic
import app.voxlocal.domain.session.StartRequest
import app.voxlocal.domain.session.StartRequested
import app.voxlocal.domain.session.StartResult
import app.voxlocal.domain.session.successOutcome
import app.voxlocal.domain.session.Starting
import app.voxlocal.domain.session.StopRequested
import app.voxlocal.domain.session.Stopping
import app.voxlocal.domain.session.TranscriptReady
import app.voxlocal.domain.session.Transcribing
import app.voxlocal.domain.settings.SettingsRepository
import app.voxlocal.domain.text.TextPolish
import app.voxlocal.domain.text.cleanup
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface CaptureControl {
    fun close(reason: CloseReason)

    fun release()
}

/** Callbacks from [RecorderService]. The service does not touch Room or the speech model. */
interface RecorderHost {
    fun expectsMic(sessionId: String): Boolean

    fun isRecording(sessionId: String): Boolean

    fun registerCapture(control: CaptureControl?)

    suspend fun micReady(sessionId: String, sampleRateHz: Int)

    fun micOpened(sessionId: String)

    suspend fun startFailed(sessionId: String)

    suspend fun captureClosed(sessionId: String, durationMs: Long, reason: CloseReason)

    suspend fun audioOverrun(sessionId: String)

    suspend fun audioFailed(sessionId: String)

    suspend fun focusLost(sessionId: String)

    suspend fun capReached(sessionId: String, durationMs: Long)

    suspend fun abandoned(sessionId: String, durationMs: Long)
}

/**
 * One in-app dictation at a time. Native work stays on the speech engine's thread.
 * Cancel drops the result and writes no history row.
 */
class InProcessDictation(
    private val engine: SpeechRecognitionEngine,
    private val gate: InferenceGate,
    private val polish: TextPolish,
    private val history: HistoryRepository,
    private val settings: SettingsRepository,
    private val pcm: PcmStore,
    private val elapsed: ElapsedClock,
    private val clipboard: TranscriptClipboard,
    private val scope: CoroutineScope,
    private val external: ExternalDelivery = NoExternalDelivery,
    private val finishVoicePanel: (String) -> Unit = {},
) : DictationCoordinator, RecorderHost, VoiceImeSink {
    private val mutex = Mutex()
    private val snapshot = MutableStateFlow(DictationState.Idle)
    private val mic = MutableStateFlow<PendingMic?>(null)
    private val permission = MutableStateFlow(false)

    @Volatile
    private var session: SessionState = Idle

    @Volatile
    private var capture: CaptureControl? = null

    private var speech: SpeechSession? = null
    private var activeSessionId: String? = null
    private var sampleRateHz: Int = PcmResampler.OUTPUT_RATE_HZ
    private var dropping = false
    @Volatile private var callerCancel = false
    private val ticks = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var ticker: Job? = null
    private val voiceInsertion = ImeInsertion(scope, ::resolveVoiceInsert)

    override val state: StateFlow<DictationState> = snapshot
    override val pendingMic: StateFlow<PendingMic?> = mic
    override val permissionPrompt: StateFlow<Boolean> = permission

    override suspend fun start(request: StartRequest): StartResult {
        val cap = DurationCapPolicy.clamp(settings.settings.first().durationCapSeconds)
        val model = engine.residentModelId
        val next = apply(
            StartRequested(
                origin = request.origin,
                permissionGranted = request.permissionGranted,
                secretField = request.secretField,
                gateFree = gate.isIdle(),
                modelResident = model != null,
                capSeconds = cap,
                sessionId = UUID.randomUUID().toString(),
                modelId = model?.value.orEmpty(),
            ),
        )
        return when (next) {
            is Starting -> StartResult.Accepted
            is Failed -> StartResult.Rejected(next.reason)
            else -> StartResult.Rejected(FailReason.Busy)
        }
    }

    override suspend fun stop() {
        apply(StopRequested)
    }

    override suspend fun cancel() {
        apply(CancelRequested)
    }

    override suspend fun callerAbandoned() {
        val id = mutex.withLock { sessionIdOf(session) }
        if (id != null) external.suppress(id)
        callerCancel = true
        try {
            apply(CancelRequested)
        } finally {
            callerCancel = false
        }
    }

    override fun acknowledgeMic(sessionId: String) {
        scope.launch {
            mutex.withLock {
                if (mic.value?.sessionId == sessionId) mic.value = null
            }
        }
    }

    override fun acknowledgePermission() {
        permission.value = false
    }

    override suspend fun onImeConnection(sessionId: String, secretField: Boolean, committer: TextCommitter) {
        voiceInsertion.onConnection(sessionId, secretField, committer)
    }

    override fun onImeWindowHidden() {
        voiceInsertion.onWindowHidden()
    }

    internal fun imeWaitArmed(sessionId: String): Boolean = voiceInsertion.isArmed(sessionId)

    override fun expectsMic(sessionId: String): Boolean {
        val current = session
        return current is Starting && current.sessionId == sessionId
    }

    override fun isRecording(sessionId: String): Boolean {
        val current = session
        return current is Recording && current.sessionId == sessionId
    }

    override fun registerCapture(control: CaptureControl?) {
        capture = control
    }

    override suspend fun micReady(sessionId: String, sampleRateHz: Int) {
        val starting = session
        if (starting !is Starting || starting.sessionId != sessionId) return
        this.sampleRateHz = sampleRateHz
        activeSessionId = sessionId
        dropping = false
        speech = try {
            engine.openSession()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            apply(StartFailed)
            return
        }
        pcm.create(sessionId)
        val accepted = apply(MicReady(elapsed.elapsedRealtime()))
        if (accepted !is Recording) {
            speech?.cancel()
            speech = null
            pcm.delete(sessionId)
        }
    }

    override fun micOpened(sessionId: String) {
        val recording = session
        if (recording is Recording &&
            recording.sessionId == sessionId &&
            recording.origin == SessionOrigin.RecognitionService
        ) {
            external.onMicOpen(sessionId)
        }
    }

    override suspend fun startFailed(sessionId: String) {
        val current = session
        if (current is Starting && current.sessionId == sessionId) apply(StartFailed)
    }

    override suspend fun captureClosed(sessionId: String, durationMs: Long, reason: CloseReason) {
        val current = session
        if (current is Stopping && current.sessionId == sessionId) {
            apply(CaptureClosed(durationMs, reason))
        }
    }

    override suspend fun audioOverrun(sessionId: String) {
        if (isLive(sessionId)) apply(AudioOverrun)
    }

    override suspend fun audioFailed(sessionId: String) {
        if (isLive(sessionId)) apply(AudioFailed)
    }

    override suspend fun focusLost(sessionId: String) {
        val current = session
        when {
            current is Starting && current.sessionId == sessionId -> apply(StartFailed)
            current is Recording && current.sessionId == sessionId -> apply(FocusLost)
        }
    }

    override suspend fun capReached(sessionId: String, durationMs: Long) {
        if (!isLive(sessionId)) return
        apply(CapReached)
        apply(CaptureClosed(durationMs, CloseReason.Cap))
    }

    override suspend fun abandoned(sessionId: String, durationMs: Long) {
        if (!isLive(sessionId)) return
        apply(AudioInterrupted)
        apply(CaptureClosed(durationMs, CloseReason.Interrupted))
    }

    private fun isLive(sessionId: String): Boolean {
        val current = session
        return when (current) {
            is Starting -> current.sessionId == sessionId
            is Recording -> current.sessionId == sessionId
            else -> false
        }
    }

    private suspend fun apply(event: SessionEvent): SessionState {
        val outcome = mutex.withLock {
            val previous = session
            val step = SessionReducer.reduce(previous, event)
            session = step.state
            if (step.state.terminal) {
                mic.value = null
                activeSessionId = null
            }
            publish(step.state)
            logTransition(previous, step.state)
            Applied(
                state = step.state,
                clearClipboard = previous !is Recording && step.state is Recording,
                effects = step.effects,
                notice = noticeFor(previous, step.state, event),
            )
        }
        if (outcome.clearClipboard) clipboard.clearForNextTake()
        outcome.notice?.let(::dispatchNotice)
        outcome.effects.forEach { perform(it) }
        return outcome.state
    }

    private fun noticeFor(previous: SessionState, next: SessionState, event: SessionEvent): DeliveryNotice? {
        if (callerCancel) return null
        val id = sessionIdOf(previous) ?: return null
        return when {
            next is Failed -> DeliveryNotice.CallerFailed(id, next.reason)
            next is Cancelled -> DeliveryNotice.CallerCancelled(id)
            event is RowWriteFailed && next is Completed -> DeliveryNotice.HistoryLost(id)
            else -> null
        }
    }

    private fun dispatchNotice(notice: DeliveryNotice) {
        when (notice) {
            is DeliveryNotice.CallerFailed -> external.onFailed(notice.sessionId, notice.reason)
            is DeliveryNotice.CallerCancelled -> external.onCancelled(notice.sessionId)
            is DeliveryNotice.HistoryLost -> external.onHistoryLost(notice.sessionId)
        }
    }

    private fun sessionIdOf(state: SessionState): String? = when (state) {
        is Starting -> state.sessionId
        is Recording -> state.sessionId
        is Stopping -> state.sessionId
        is Transcribing -> state.sessionId
        is Polishing -> state.sessionId
        is Persisting -> state.sessionId
        is Inserting -> state.sessionId
        Idle -> null
        is Completed -> null
        Cancelled -> null
        is Failed -> null
    }

    private suspend fun perform(effect: SessionEffect) {
        when (effect) {
            is StartForegroundMic -> {
                val origin = mutex.withLock {
                    when (val current = session) {
                        is Starting -> current.origin
                        is Recording -> current.origin
                        else -> null
                    }
                } ?: return
                mic.value = PendingMic(effect.sessionId, effect.capSeconds, origin)
            }
            OpenPermissionScreen -> permission.value = true
            is CloseCapture -> capture?.close(effect.reason)
            ReleaseMic -> capture?.release()
            DiscardAudio -> discard()
            ResampleAndInfer -> scope.launch { resampleAndFinish() }
            is PolishTranscript -> scope.launch { polishTranscript(effect.transcript, effect.asrDurationMs) }
            DropResultWhenReady -> dropResult()
            is Persist -> writeHistory(effect)
            is Insert -> deliver(effect)
            is ShowFailure -> AppLog.event(LogCode.SessionFailed, mapOf("state" to effect.reason.name))
        }
    }

    private fun discard() {
        dropping = true
        speech?.cancel()
        speech = null
        activeSessionId?.let(pcm::delete)
    }

    private fun dropResult() {
        dropping = true
        speech?.cancel()
    }

    private suspend fun resampleAndFinish() {
        val id = activeSessionId ?: return
        val current = speech ?: return
        val rate = sampleRateHz
        val bytes = pcm.read(id)
        val samples = try {
            PcmResampler.to16k(Pcm16Mono.fromLittleEndian(bytes), rate)
        } catch (error: IllegalArgumentException) {
            pcm.delete(id)
            if (!shouldDrop()) apply(EngineFailed(EngineError.InvalidAudio))
            return
        }
        pcm.delete(id)
        if (shouldDrop()) return
        if (samples.isEmpty()) {
            apply(TranscriptReady("", null, 0))
            return
        }
        val started = elapsed.elapsedRealtime()
        val result = try {
            current.accept(PcmFrame(PcmResampler.OUTPUT_RATE_HZ, samples))
            current.finish()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (!shouldDrop()) apply(EngineFailed(EngineError.Native))
            return
        }
        if (shouldDrop()) return
        val asrDuration = (elapsed.elapsedRealtime() - started).coerceAtLeast(0)
        when (result) {
            is TranscriptResult.Text -> {
                AppLog.event(
                    LogCode.SpeechComputed,
                    mapOf(
                        "asrMs" to asrDuration,
                        "audioMs" to samples.size * 1_000L / PcmResampler.OUTPUT_RATE_HZ,
                    ),
                )
                apply(TranscriptReady(result.text, result.language, asrDuration))
            }
            is TranscriptResult.Failure -> if (result.code != EngineError.Cancelled) {
                apply(EngineFailed(result.code))
            }
        }
    }

    private suspend fun polishTranscript(transcript: String, asrDurationMs: Long) {
        val started = elapsed.elapsedRealtime()
        val result = try {
            polish.polish(transcript, asrDurationMs)
        } catch (error: CancellationException) {
            throw error
        } catch (error: OutOfMemoryError) {
            null
        } catch (error: Exception) {
            null
        }
        val polishMs = (elapsed.elapsedRealtime() - started).coerceAtLeast(0)
        AppLog.event(LogCode.PolishComputed, mapOf("polishMs" to polishMs))
        if (shouldDrop()) return
        if (result == null || result.deliveredText.isBlank()) {
            val trailing = settings.settings.first().trailingSpace
            val fallback = cleanup(transcript, trailing).ifBlank { transcript }
            apply(PolishFallback(fallback, polishMs))
        } else {
            apply(
                PolishReady(
                    result.deliveredText,
                    result.mode,
                    result.durationMs,
                    result.modelId?.value,
                ),
            )
        }
    }

    private suspend fun writeHistory(effect: Persist) {
        if (shouldDrop()) return
        val draft = effect.draft
        try {
            val id = history.append(
                NewHistoryEntry(
                    transcript = draft.transcript,
                    deliveredText = draft.deliveredText,
                    polishMode = draft.polishMode,
                    modelId = ModelId(draft.modelId),
                    polishModelId = draft.polishModelId?.let(::ModelId),
                    durationMs = draft.durationMs,
                    asrDurationMs = draft.asrDurationMs,
                    polishDurationMs = draft.polishDurationMs,
                    language = draft.language,
                    insertionOutcome = draft.outcome,
                    origin = draft.origin,
                ),
            )
            apply(RowWritten(id.value))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.event(LogCode.HistoryWriteFailed, mapOf("state" to "Failed"))
            apply(RowWriteFailed)
        }
    }

    private suspend fun deliver(effect: Insert) {
        val inserting = mutex.withLock { session as? Inserting } ?: return
        if (effect.origin == SessionOrigin.VoiceIme) {
            voiceInsertion.deliver(inserting.sessionId, effect.deliveredText) {
                finishVoicePanel(inserting.sessionId)
            }
            return
        }
        val ok = if (effect.origin == SessionOrigin.InApp) {
            true
        } else {
            external.onTranscript(effect.origin, inserting.sessionId, effect.deliveredText)
        }
        if (!ok && effect.origin == SessionOrigin.Bubble) {
            clipboard.copy(effect.deliveredText)
        }
        if (ok && effect.origin != SessionOrigin.InApp) {
            try {
                history.updateOutcome(HistoryId(inserting.entryId), successOutcome(effect.origin))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLog.event(LogCode.HistoryWriteFailed, mapOf("state" to "Failed"))
            }
        }
        apply(if (ok) DeliverySucceeded else DeliveryFailed)
    }

    private suspend fun resolveVoiceInsert(sessionId: String, committed: Boolean, deadline: Boolean) {
        val inserting = mutex.withLock { session as? Inserting } ?: return
        if (inserting.sessionId != sessionId) return
        if (committed) {
            try {
                history.updateOutcome(HistoryId(inserting.entryId), successOutcome(inserting.origin))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLog.event(LogCode.HistoryWriteFailed, mapOf("state" to "Failed"))
            }
            apply(DeliverySucceeded)
        } else if (deadline) {
            apply(ImeReshowDeadlineElapsed)
        } else {
            apply(DeliveryFailed)
        }
    }

    private suspend fun shouldDrop(): Boolean = mutex.withLock {
        dropping || session is Cancelled
    }

    private fun publish(state: SessionState) {
        snapshot.value = project(state)
        if (state is Recording) startTicker() else stopTicker()
    }

    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = ticks.launch {
            while (true) {
                delay(250)
                mutex.withLock {
                    val recording = session as? Recording ?: return@withLock
                    snapshot.value = snapshot.value.copy(remainingSeconds = remaining(recording))
                }
            }
        }
    }

    private fun stopTicker() {
        ticker?.cancel()
        ticker = null
    }

    private fun remaining(state: Recording): Int {
        val used = elapsed.elapsedRealtime() - state.startedAtElapsedMs
        val left = state.capSeconds * 1_000L - used
        return (left / 1_000L).toInt().coerceAtLeast(0)
    }

    private fun project(state: SessionState): DictationState {
        val text = when (state) {
            is Persisting -> state.deliveredText
            is Inserting -> state.deliveredText
            is Completed -> state.deliveredText
            is Failed -> state.deliveredText
            else -> ""
        }
        val close = when (state) {
            is Completed -> state.closeReason
            else -> null
        }
        return DictationState(
            phase = phaseOf(state),
            deliveredText = text,
            failure = (state as? Failed)?.reason,
            remainingSeconds = (state as? Recording)?.let(::remaining),
            closeReason = close,
        )
    }

    private fun logTransition(previous: SessionState, next: SessionState) {
        if (previous::class == next::class) return
        when (next) {
            is Failed -> AppLog.event(LogCode.SessionFailed, mapOf("state" to next.reason.name))
            else -> AppLog.event(LogCode.SessionTransition, mapOf("state" to phaseOf(next).name))
        }
    }

    private data class Applied(
        val state: SessionState,
        val clearClipboard: Boolean,
        val effects: List<SessionEffect>,
        val notice: DeliveryNotice?,
    )

    private sealed interface DeliveryNotice {
        data class CallerFailed(val sessionId: String, val reason: FailReason) : DeliveryNotice

        data class CallerCancelled(val sessionId: String) : DeliveryNotice

        data class HistoryLost(val sessionId: String) : DeliveryNotice
    }
}

internal fun phaseOf(state: SessionState): HomePhase = when (state) {
    Idle -> HomePhase.Idle
    is Starting -> HomePhase.Starting
    is Recording -> HomePhase.Recording
    is Stopping -> HomePhase.Stopping
    is Transcribing -> HomePhase.Transcribing
    is Polishing -> HomePhase.Polishing
    is Persisting -> HomePhase.Persisting
    is Inserting -> HomePhase.Inserting
    is Completed -> HomePhase.Completed
    Cancelled -> HomePhase.Cancelled
    is Failed -> HomePhase.Failed
}

/** Production clock. Domain stays free of the platform type. */
object SystemElapsedClock : ElapsedClock {
    override fun elapsedRealtime(): Long = android.os.SystemClock.elapsedRealtime()
}
