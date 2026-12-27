package app.voxlocal.speech

import app.voxlocal.FakeSettingsRepository
import app.voxlocal.domain.audio.ElapsedClock
import app.voxlocal.domain.audio.PcmStore
import app.voxlocal.domain.engine.EngineError
import app.voxlocal.domain.engine.LoadResult
import app.voxlocal.domain.engine.ModelFile
import app.voxlocal.domain.engine.PcmFrame
import app.voxlocal.domain.engine.SpeechRecognitionEngine
import app.voxlocal.domain.engine.SpeechSession
import app.voxlocal.domain.engine.TranscriptResult
import app.voxlocal.domain.engine.TranscribeOptions
import app.voxlocal.domain.history.HistoryEntry
import app.voxlocal.domain.history.HistoryId
import app.voxlocal.domain.history.HistoryRepository
import app.voxlocal.domain.history.NewHistoryEntry
import app.voxlocal.domain.history.TranscriptClipboard
import app.voxlocal.domain.model.IdleInference
import app.voxlocal.domain.model.InferenceGate
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.screen.HomePhase
import app.voxlocal.domain.session.CloseReason
import app.voxlocal.domain.session.ExternalDelivery
import app.voxlocal.domain.session.FailReason
import app.voxlocal.domain.session.NoExternalDelivery
import app.voxlocal.domain.session.InsertionOutcome
import app.voxlocal.domain.session.IME_RESHOW_DEADLINE_MS
import app.voxlocal.domain.session.SessionOrigin
import app.voxlocal.domain.session.StartRequest
import app.voxlocal.domain.session.StartResult
import app.voxlocal.domain.settings.Settings
import app.voxlocal.domain.text.DeterministicPolish
import app.voxlocal.domain.text.PolishMode
import app.voxlocal.domain.text.PolishResult
import app.voxlocal.domain.text.TextPolish
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Session logs go through android.util.Log, so this runs on Robolectric rather than a bare JVM. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class InProcessDictationTest {
    @Test
    fun noModelRejectsWithoutAMicrophoneRequest() = runTest {
        val harness = harness(this, resident = null)
        val result = harness.dictation.start(granted())
        assertEquals(StartResult.Rejected(FailReason.NotLoaded), result)
        assertNull(harness.dictation.pendingMic.value)
        assertEquals(HomePhase.Failed, harness.dictation.state.value.phase)
        assertEquals(FailReason.NotLoaded, harness.dictation.state.value.failure)
        assertEquals(0, harness.engine.opened)
    }

    @Test
    fun noPermissionOpensTheExplanationAndDoesNotRequestTheMicrophone() = runTest {
        val harness = harness(this)
        val result = harness.dictation.start(granted().copy(permissionGranted = false))
        assertEquals(StartResult.Rejected(FailReason.NoPermission), result)
        assertTrue(harness.dictation.permissionPrompt.value)
        assertNull(harness.dictation.pendingMic.value)
        assertEquals(0, harness.engine.opened)
    }

    @Test
    fun aSecretFieldRejectsWithoutAMicrophoneRequest() = runTest {
        val harness = harness(this)
        val result = harness.dictation.start(granted().copy(secretField = true))
        assertEquals(StartResult.Rejected(FailReason.SecretField), result)
        assertNull(harness.dictation.pendingMic.value)
        assertEquals(0, harness.engine.opened)
    }

    @Test
    fun aBusyGateRejectsWithoutAMicrophoneRequest() = runTest {
        val harness = harness(this, gate = FlagGate(idle = false))
        val result = harness.dictation.start(granted())
        assertEquals(StartResult.Rejected(FailReason.Busy), result)
        assertNull(harness.dictation.pendingMic.value)
        assertEquals(0, harness.engine.opened)
    }

    @Test
    fun focusLostBeforeRecordingDoesNotOpenTheEngine() = runTest {
        val harness = harness(this)
        assertEquals(StartResult.Accepted, harness.dictation.start(granted()))
        val id = harness.dictation.pendingMic.value!!.sessionId
        harness.dictation.focusLost(id)
        assertEquals(FailReason.AudioInit, harness.dictation.state.value.failure)
        assertEquals(0, harness.engine.opened)
        assertNull(harness.dictation.pendingMic.value)
    }

    @Test
    fun stopPersistsTheTranscriptAndTheTrailingSpace() = runTest {
        val harness = harness(this, trailingSpace = true)
        val id = harness.startRecording()
        harness.dictation.stop()
        harness.dictation.captureClosed(id, 1_000, CloseReason.UserStop)
        testScheduler.advanceUntilIdle()
        assertEquals(HomePhase.Completed, harness.dictation.state.value.phase)
        assertEquals("hello world ", harness.dictation.state.value.deliveredText)
        assertEquals(CloseReason.UserStop, harness.dictation.state.value.closeReason)
        assertEquals(1, harness.engine.finished)
        assertEquals(16_000, harness.engine.acceptedRate)
        val row = harness.history.rows.single()
        assertEquals("hello   world", row.transcript)
        assertEquals("hello world ", row.deliveredText)
        assertEquals(PolishMode.Deterministic, row.polishMode)
        assertEquals(SessionOrigin.InApp, row.origin)
        assertEquals(InsertionOutcome.NotRequested, row.insertionOutcome)
        assertEquals("en", row.language)
        assertNull(row.polishModelId)
        assertEquals(1, harness.clipboard.clears)
    }

    @Test
    fun cancelBeforeCloseDoesNotFinishOrWriteHistory() = runTest {
        val harness = harness(this)
        val id = harness.startRecording()
        harness.dictation.cancel()
        harness.dictation.captureClosed(id, 1_000, CloseReason.UserStop)
        testScheduler.advanceUntilIdle()
        assertEquals(HomePhase.Cancelled, harness.dictation.state.value.phase)
        assertEquals(0, harness.engine.finished)
        assertEquals(1, harness.engine.cancelled)
        assertTrue(harness.history.rows.isEmpty())
        assertEquals("", harness.dictation.state.value.deliveredText)
    }

    @Test
    fun aShortCaptureDoesNotFinish() = runTest {
        val harness = harness(this)
        val id = harness.startRecording()
        harness.dictation.stop()
        harness.dictation.captureClosed(id, 249, CloseReason.UserStop)
        testScheduler.advanceUntilIdle()
        assertEquals(FailReason.NoSpeech, harness.dictation.state.value.failure)
        assertEquals(0, harness.engine.finished)
        assertTrue(harness.history.rows.isEmpty())
    }

    @Test
    fun overrunDoesNotFinish() = runTest {
        val harness = harness(this)
        val id = harness.startRecording()
        harness.dictation.audioOverrun(id)
        testScheduler.advanceUntilIdle()
        assertEquals(FailReason.AudioOverrun, harness.dictation.state.value.failure)
        assertEquals(0, harness.engine.finished)
        assertTrue(harness.history.rows.isEmpty())
        assertEquals("", harness.dictation.state.value.deliveredText)
    }

    @Test
    fun anEmptyTranscriptWritesNothing() = runTest {
        val harness = harness(this, result = TranscriptResult.Text("", null, false))
        val id = harness.startRecording()
        harness.dictation.stop()
        harness.dictation.captureClosed(id, 1_000, CloseReason.UserStop)
        testScheduler.advanceUntilIdle()
        assertEquals(FailReason.Empty, harness.dictation.state.value.failure)
        assertEquals("", harness.dictation.state.value.deliveredText)
        assertEquals(1, harness.engine.finished)
        assertTrue(harness.history.rows.isEmpty())
    }

    @Test
    fun anEngineFailureWritesNothing() = runTest {
        val harness = harness(this, result = TranscriptResult.Failure(EngineError.Native))
        val id = harness.startRecording()
        harness.dictation.stop()
        harness.dictation.captureClosed(id, 1_000, CloseReason.UserStop)
        testScheduler.advanceUntilIdle()
        assertEquals(FailReason.Engine, harness.dictation.state.value.failure)
        assertEquals("", harness.dictation.state.value.deliveredText)
        assertEquals(1, harness.engine.finished)
        assertTrue(harness.history.rows.isEmpty())
    }

    @Test
    fun aPolishThrowStillPersistsCleanupText() = runTest {
        val harness = harness(this, trailingSpace = true, polishThrows = true)
        val id = harness.startRecording()
        harness.dictation.stop()
        harness.dictation.captureClosed(id, 1_000, CloseReason.UserStop)
        testScheduler.advanceUntilIdle()
        assertEquals(HomePhase.Completed, harness.dictation.state.value.phase)
        assertEquals("hello world ", harness.dictation.state.value.deliveredText)
        val row = harness.history.rows.single()
        assertEquals("hello   world", row.transcript)
        assertEquals("hello world ", row.deliveredText)
        assertEquals(PolishMode.Deterministic, row.polishMode)
    }

    @Test
    fun aRecognizerTranscriptIsDeliveredAfterItIsStored() = runTest {
        val delivery = RecordingDelivery()
        val harness = harness(this, delivery = delivery)
        val id = harness.startRecording(granted(SessionOrigin.RecognitionService))
        harness.dictation.micOpened(id)
        harness.dictation.stop()
        harness.dictation.captureClosed(id, 1_000, CloseReason.UserStop)
        testScheduler.advanceUntilIdle()
        assertEquals(HomePhase.Completed, harness.dictation.state.value.phase)
        assertEquals(listOf(id), delivery.opened)
        assertEquals(listOf(SessionOrigin.RecognitionService to "hello world"), delivery.transcripts)
        assertEquals(InsertionOutcome.ReturnedToCaller, harness.history.rows.single().insertionOutcome)
        assertTrue(delivery.failures.isEmpty())
    }

    @Test
    fun voiceInputCommitsOnlyTheConnectionDeliveredAfterThePanelFinishes() = runTest {
        val delivery = RecordingDelivery()
        val armedDuringFinish = mutableListOf<Boolean>()
        lateinit var dictation: InProcessDictation
        val harness = harness(
            scope = this,
            delivery = delivery,
            finishPanel = { sessionId -> armedDuringFinish += dictation.imeWaitArmed(sessionId) },
        )
        dictation = harness.dictation
        val preStart = FakeCommitter()
        val postFinish = FakeCommitter()
        val id = harness.startRecording(granted(SessionOrigin.VoiceIme))
        harness.dictation.onImeConnection(id, secretField = false, preStart)
        harness.dictation.onImeWindowHidden()
        harness.dictation.stop()
        harness.dictation.captureClosed(id, 1_000, CloseReason.UserStop)
        drainReady()
        assertEquals(listOf(false), armedDuringFinish)
        assertTrue(harness.dictation.imeWaitArmed(id))
        assertEquals(HomePhase.Inserting, harness.dictation.state.value.phase)
        assertEquals(0, preStart.commits)
        harness.dictation.onImeWindowHidden()
        assertEquals(HomePhase.Inserting, harness.dictation.state.value.phase)
        harness.dictation.onImeConnection(id, secretField = false, postFinish)
        assertEquals(1, postFinish.commits)
        assertEquals("hello world", postFinish.text)
        assertEquals(0, preStart.commits)
        assertEquals(HomePhase.Completed, harness.dictation.state.value.phase)
        assertEquals(InsertionOutcome.Committed, harness.history.rows.single().insertionOutcome)
        assertTrue(delivery.transcripts.isEmpty())
        testScheduler.advanceTimeBy(IME_RESHOW_DEADLINE_MS)
        testScheduler.runCurrent()
        assertEquals(HomePhase.Completed, harness.dictation.state.value.phase)
        assertEquals(1, postFinish.commits)
    }

    @Test
    fun aSecretFieldAfterThePanelFinishesDoesNotCommit() = runTest {
        val harness = harness(this)
        val postFinish = FakeCommitter()
        val id = prepareVoiceInsert(harness)
        harness.dictation.onImeConnection(id, secretField = true, postFinish)
        assertEquals(0, postFinish.commits)
        assertEquals(HomePhase.Completed, harness.dictation.state.value.phase)
        assertEquals(InsertionOutcome.CopyOffered, harness.history.rows.single().insertionOutcome)
        assertEquals(StartResult.Accepted, harness.dictation.start(granted(SessionOrigin.VoiceIme)))
    }

    @Test
    fun aRejectedCommitKeepsTheRowForCopy() = runTest {
        val harness = harness(this)
        val rejected = FakeCommitter(result = CommitResult.NoConnection)
        val id = prepareVoiceInsert(harness)
        harness.dictation.onImeConnection(id, secretField = false, rejected)
        assertEquals(1, rejected.commits)
        assertEquals(HomePhase.Completed, harness.dictation.state.value.phase)
        assertEquals(InsertionOutcome.CopyOffered, harness.history.rows.single().insertionOutcome)
        assertEquals(StartResult.Accepted, harness.dictation.start(granted(SessionOrigin.VoiceIme)))
    }

    @Test
    fun aMissedInputMethodShowEndsTheWaitAndAllowsAnotherStart() = runTest {
        val harness = harness(this)
        val committer = FakeCommitter()
        val id = prepareVoiceInsert(harness)
        testScheduler.advanceTimeBy(IME_RESHOW_DEADLINE_MS - 1)
        testScheduler.runCurrent()
        assertEquals(HomePhase.Inserting, harness.dictation.state.value.phase)
        testScheduler.advanceTimeBy(1)
        testScheduler.runCurrent()
        assertEquals(HomePhase.Completed, harness.dictation.state.value.phase)
        assertEquals(InsertionOutcome.CopyOffered, harness.history.rows.single().insertionOutcome)
        harness.dictation.onImeConnection(id, secretField = false, committer)
        assertEquals(0, committer.commits)
        assertEquals(StartResult.Accepted, harness.dictation.start(granted(SessionOrigin.VoiceIme)))
    }

    private fun harness(
        scope: CoroutineScope,
        resident: ModelId? = ModelId("speech-1"),
        result: TranscriptResult = TranscriptResult.Text("hello   world", "en", false),
        trailingSpace: Boolean = false,
        polishThrows: Boolean = false,
        gate: InferenceGate = IdleInference,
        delivery: ExternalDelivery = NoExternalDelivery,
        finishPanel: (String) -> Unit = {},
    ): Harness {
        val engine = FakeEngine(resident, result)
        val settings = FakeSettingsRepository(Settings.Default.copy(trailingSpace = trailingSpace))
        val clock = ManualClock()
        val history = MemoryHistory()
        val pcm = MemoryPcm()
        val clipboard = MemoryClipboard()
        val polish: TextPolish = if (polishThrows) {
            ThrowingPolish()
        } else {
            DeterministicPolish(settings, clock)
        }
        val dictation = InProcessDictation(
            engine = engine,
            gate = gate,
            polish = polish,
            history = history,
            settings = settings,
            pcm = pcm,
            elapsed = clock,
            clipboard = clipboard,
            scope = scope,
            external = delivery,
            finishVoicePanel = finishPanel,
        )
        return Harness(dictation, engine, history, pcm, clipboard)
    }

    private suspend fun Harness.startRecording(request: StartRequest = granted()): String {
        assertEquals(StartResult.Accepted, dictation.start(request))
        val id = dictation.pendingMic.value!!.sessionId
        dictation.micReady(id, 16_000)
        pcm.append(id, byteArrayOf(0xE8.toByte(), 0x03))
        return id
    }

    private suspend fun TestScope.prepareVoiceInsert(harness: Harness): String {
        val id = harness.startRecording(granted(SessionOrigin.VoiceIme))
        harness.dictation.stop()
        harness.dictation.captureClosed(id, 1_000, CloseReason.UserStop)
        drainReady()
        assertEquals(HomePhase.Inserting, harness.dictation.state.value.phase)
        return id
    }

    private fun TestScope.drainReady() {
        repeat(8) { testScheduler.runCurrent() }
    }
}

private fun granted(origin: SessionOrigin = SessionOrigin.InApp) = StartRequest(
    origin = origin,
    permissionGranted = true,
    secretField = false,
    hasInputConnection = true,
)

private class RecordingDelivery : ExternalDelivery {
    val opened = mutableListOf<String>()
    val transcripts = mutableListOf<Pair<SessionOrigin, String>>()
    val failures = mutableListOf<FailReason>()

    override fun onMicOpen(sessionId: String) {
        opened += sessionId
    }

    override fun onTranscript(origin: SessionOrigin, sessionId: String, text: String): Boolean {
        transcripts += origin to text
        return true
    }

    override fun onFailed(sessionId: String, reason: FailReason) {
        failures += reason
    }
}

private class Harness(
    val dictation: InProcessDictation,
    val engine: FakeEngine,
    val history: MemoryHistory,
    val pcm: MemoryPcm,
    val clipboard: MemoryClipboard,
)

private class FakeEngine(
    private val resident: ModelId?,
    private val result: TranscriptResult,
) : SpeechRecognitionEngine {
    override val engineId: String = "fake"
    override val residentModelId: ModelId? get() = resident
    var opened: Int = 0
    var finished: Int = 0
    var cancelled: Int = 0
    var acceptedRate: Int? = null

    override fun libraryVersion(): String? = null

    override suspend fun load(file: ModelFile): LoadResult = LoadResult.Loaded

    override suspend fun unload() = Unit

    override fun openSession(options: TranscribeOptions): SpeechSession {
        opened += 1
        return FakeSession(this, result)
    }
}

private class FakeSession(
    private val engine: FakeEngine,
    private val result: TranscriptResult,
) : SpeechSession {
    override val partials: Flow<String> = emptyFlow()

    override suspend fun accept(frame: PcmFrame) {
        engine.acceptedRate = frame.sampleRateHz
    }

    override suspend fun finish(): TranscriptResult {
        engine.finished += 1
        return result
    }

    override fun cancel() {
        engine.cancelled += 1
    }
}

private class MemoryHistory : HistoryRepository {
    val rows = mutableListOf<HistoryEntry>()
    private val updates = MutableStateFlow<List<HistoryEntry>>(emptyList())

    override fun observeAll(): Flow<List<HistoryEntry>> = updates

    override suspend fun get(id: HistoryId): HistoryEntry? = rows.find { it.id == id }

    override suspend fun append(entry: NewHistoryEntry): HistoryId {
        val id = HistoryId("h${rows.size + 1}")
        rows += HistoryEntry(
            id = id,
            createdAtEpochMs = 0,
            transcript = entry.transcript,
            deliveredText = entry.deliveredText,
            polishMode = entry.polishMode,
            modelId = entry.modelId,
            polishModelId = entry.polishModelId,
            durationMs = entry.durationMs,
            asrDurationMs = entry.asrDurationMs,
            polishDurationMs = entry.polishDurationMs,
            language = entry.language,
            insertionOutcome = entry.insertionOutcome,
            origin = entry.origin,
        )
        updates.value = rows.toList()
        return id
    }

    override suspend fun updateOutcome(id: HistoryId, outcome: InsertionOutcome) {
        val index = rows.indexOfFirst { it.id == id }
        if (index < 0) return
        rows[index] = rows[index].copy(insertionOutcome = outcome)
        updates.value = rows.toList()
    }

    override suspend fun delete(id: HistoryId) {
        rows.removeAll { it.id == id }
        updates.value = rows.toList()
    }

    override suspend fun deleteAll() {
        rows.clear()
        updates.value = emptyList()
    }
}

private class MemoryPcm : PcmStore {
    private val files = HashMap<String, ByteArray>()

    override fun create(sessionId: String) {
        files[sessionId] = ByteArray(0)
    }

    override fun append(sessionId: String, pcm: ByteArray) {
        files[sessionId] = (files[sessionId] ?: ByteArray(0)) + pcm
    }

    override fun read(sessionId: String): ByteArray = files[sessionId] ?: ByteArray(0)

    override fun delete(sessionId: String) {
        files.remove(sessionId)
    }

    override fun sweep() {
        files.clear()
    }
}

private class MemoryClipboard : TranscriptClipboard {
    var clears: Int = 0

    override fun copy(text: String) = Unit

    override fun clearIfReturning() = Unit

    override fun clearForNextTake() {
        clears += 1
    }
}

private class ManualClock : ElapsedClock {
    var now: Long = 5_000

    override fun elapsedRealtime(): Long = now
}

private class FlagGate(private val idle: Boolean) : InferenceGate {
    override fun isIdle(): Boolean = idle
}

private class ThrowingPolish : TextPolish {
    override suspend fun polish(transcript: String, speechElapsedMs: Long): PolishResult {
        throw IllegalStateException("polish")
    }
}

private class FakeCommitter(
    private val result: CommitResult = CommitResult.Ok,
) : TextCommitter {
    var commits: Int = 0
    var text: String = ""

    override fun commit(text: String): CommitResult {
        commits += 1
        this.text = text
        return result
    }
}
