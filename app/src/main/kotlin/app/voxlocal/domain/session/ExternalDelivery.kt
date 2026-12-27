package app.voxlocal.domain.session

/**
 * Hands a finished transcript to a process outside Home.
 * The voice input method is not handled here. The floating button is.
 * In-app dictation does not call this.
 */
interface ExternalDelivery {
    fun onMicOpen(sessionId: String) = Unit

    /** Return true only when the caller received the text. */
    fun onTranscript(origin: SessionOrigin, sessionId: String, text: String): Boolean = false

    fun onFailed(sessionId: String, reason: FailReason) = Unit

    fun onCancelled(sessionId: String) = Unit

    fun onHistoryLost(sessionId: String) = Unit

    fun suppress(sessionId: String) = Unit
}

object NoExternalDelivery : ExternalDelivery
