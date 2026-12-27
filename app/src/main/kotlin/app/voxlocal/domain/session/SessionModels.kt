package app.voxlocal.domain.session

import app.voxlocal.domain.engine.EngineError
import app.voxlocal.domain.text.PolishMode

enum class CloseReason {
    UserStop,
    Cap,
    FocusLost,
    Interrupted,
}

enum class FailReason {
    NoPermission,
    SecretField,
    Busy,
    NotLoaded,
    NoSpeech,
    Interrupted,
    AudioInit,
    AudioOverrun,
    Empty,
    Engine,
}

sealed interface SessionState {
    val terminal: Boolean get() = false
}

data object Idle : SessionState

data class Starting(
    val origin: SessionOrigin,
    val sessionId: String,
    val capSeconds: Int,
    val modelId: String,
) : SessionState

data class Recording(
    val origin: SessionOrigin,
    val sessionId: String,
    val capSeconds: Int,
    val modelId: String,
    val startedAtElapsedMs: Long,
) : SessionState

data class Stopping(
    val origin: SessionOrigin,
    val sessionId: String,
    val capSeconds: Int,
    val modelId: String,
    val startedAtElapsedMs: Long,
    val closeReason: CloseReason,
) : SessionState

data class Transcribing(
    val origin: SessionOrigin,
    val sessionId: String,
    val modelId: String,
    val durationMs: Long,
    val closeReason: CloseReason,
) : SessionState

data class Polishing(
    val origin: SessionOrigin,
    val sessionId: String,
    val modelId: String,
    val durationMs: Long,
    val closeReason: CloseReason,
    val transcript: String,
    val language: String?,
    val asrDurationMs: Long,
) : SessionState

data class Persisting(
    val origin: SessionOrigin,
    val sessionId: String,
    val modelId: String,
    val durationMs: Long,
    val closeReason: CloseReason,
    val transcript: String,
    val language: String?,
    val asrDurationMs: Long,
    val deliveredText: String,
    val polishMode: PolishMode,
    val polishDurationMs: Long,
) : SessionState

data class Inserting(
    val origin: SessionOrigin,
    val sessionId: String,
    val entryId: String,
    val deliveredText: String,
    val outcome: InsertionOutcome,
    val closeReason: CloseReason,
) : SessionState

data class Completed(
    val origin: SessionOrigin,
    val deliveredText: String,
    val outcome: InsertionOutcome,
    val closeReason: CloseReason,
) : SessionState {
    override val terminal: Boolean get() = true
}

data object Cancelled : SessionState {
    override val terminal: Boolean get() = true
}

data class Failed(
    val reason: FailReason,
    val deliveredText: String = "",
) : SessionState {
    override val terminal: Boolean get() = true
}

sealed interface SessionEvent

data class StartRequested(
    val origin: SessionOrigin,
    val permissionGranted: Boolean,
    val secretField: Boolean,
    val gateFree: Boolean,
    val modelResident: Boolean,
    val capSeconds: Int,
    val sessionId: String,
    val modelId: String,
) : SessionEvent

data class MicReady(val startedAtElapsedMs: Long) : SessionEvent

data object StartFailed : SessionEvent

data object CancelRequested : SessionEvent

data object StopRequested : SessionEvent

data object CapReached : SessionEvent

data object FocusLost : SessionEvent

data object AudioInterrupted : SessionEvent

data object AudioFailed : SessionEvent

data object AudioOverrun : SessionEvent

data class CaptureClosed(
    val durationMs: Long,
    val reason: CloseReason,
) : SessionEvent

data class TranscriptReady(
    val text: String,
    val language: String?,
    val asrDurationMs: Long,
) : SessionEvent

data class EngineFailed(val code: EngineError) : SessionEvent

data class PolishReady(
    val deliveredText: String,
    val mode: PolishMode,
    val durationMs: Long,
    val polishModelId: String? = null,
) : SessionEvent

data class PolishFallback(
    val deliveredText: String,
    val durationMs: Long,
) : SessionEvent

data class RowWritten(val entryId: String) : SessionEvent

data object RowWriteFailed : SessionEvent

data object DeliverySucceeded : SessionEvent

data object DeliveryFailed : SessionEvent

data object ImeReshowDeadlineElapsed : SessionEvent

data class HistoryDraft(
    val transcript: String,
    val deliveredText: String,
    val polishMode: PolishMode,
    val modelId: String,
    val durationMs: Long,
    val asrDurationMs: Long,
    val polishDurationMs: Long,
    val language: String?,
    val origin: SessionOrigin,
    val outcome: InsertionOutcome,
    val polishModelId: String? = null,
)

sealed interface SessionEffect

data class StartForegroundMic(
    val sessionId: String,
    val capSeconds: Int,
) : SessionEffect

data object OpenPermissionScreen : SessionEffect

data class CloseCapture(val reason: CloseReason) : SessionEffect

data object ReleaseMic : SessionEffect

data object DiscardAudio : SessionEffect

data object ResampleAndInfer : SessionEffect

data class PolishTranscript(
    val transcript: String,
    val asrDurationMs: Long,
) : SessionEffect

data object DropResultWhenReady : SessionEffect

data class Persist(val draft: HistoryDraft) : SessionEffect

data class Insert(
    val origin: SessionOrigin,
    val deliveredText: String,
) : SessionEffect

data class ShowFailure(val reason: FailReason) : SessionEffect

data class SessionStep(
    val state: SessionState,
    val effects: List<SessionEffect>,
)
