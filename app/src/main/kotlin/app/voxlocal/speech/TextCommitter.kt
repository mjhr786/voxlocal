package app.voxlocal.speech

/** The only field operation this app performs. Reading the field is not part of the port. */
interface TextCommitter {
    fun commit(text: String): CommitResult
}

sealed interface CommitResult {
    data object Ok : CommitResult

    data object NoConnection : CommitResult
}

/** The voice input method reports a later connection here. A start-tap connection is not one. */
interface VoiceImeSink {
    suspend fun onImeConnection(sessionId: String, secretField: Boolean, committer: TextCommitter)

    fun onImeWindowHidden()
}

object NoVoiceIme : VoiceImeSink {
    override suspend fun onImeConnection(sessionId: String, secretField: Boolean, committer: TextCommitter) = Unit

    override fun onImeWindowHidden() = Unit
}
