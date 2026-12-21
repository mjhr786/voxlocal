package app.voxlocal.domain.session

import app.voxlocal.domain.screen.HomePhase
import kotlinx.coroutines.flow.StateFlow

data class StartRequest(
    val origin: SessionOrigin,
    val permissionGranted: Boolean,
    val secretField: Boolean,
    val hasInputConnection: Boolean,
)

sealed interface StartResult {
    data object Accepted : StartResult

    data class Rejected(val reason: FailReason) : StartResult
}

data class PendingMic(
    val sessionId: String,
    val capSeconds: Int,
    val origin: SessionOrigin,
)

data class DictationState(
    val phase: HomePhase,
    val deliveredText: String,
    val failure: FailReason?,
    val remainingSeconds: Int?,
    val closeReason: CloseReason?,
) {
    companion object {
        val Idle = DictationState(
            phase = HomePhase.Idle,
            deliveredText = "",
            failure = null,
            remainingSeconds = null,
            closeReason = null,
        )
    }
}

interface DictationCoordinator {
    val state: StateFlow<DictationState>

    val pendingMic: StateFlow<PendingMic?>

    val permissionPrompt: StateFlow<Boolean>

    suspend fun start(request: StartRequest): StartResult

    suspend fun stop()

    suspend fun cancel()

    /** The caller dropped the recognizer session. Send neither results nor error. */
    suspend fun callerAbandoned() {}

    fun acknowledgeMic(sessionId: String)

    fun acknowledgePermission()
}
