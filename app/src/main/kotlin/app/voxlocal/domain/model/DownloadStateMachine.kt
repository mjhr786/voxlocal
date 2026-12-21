package app.voxlocal.domain.model

sealed interface Transition {
    data class Applied(
        val state: DownloadState,
        val error: DownloadError?,
        val checksum: ChecksumResult?,
    ) : Transition

    data class Rejected(val error: DownloadError) : Transition
}

/**
 * Legal download transitions. Illegal ones return [Transition.Rejected].
 * [onOrThrow] is for tests of legal paths: a rejected transition throws.
 */
object DownloadStateMachine {
    fun on(
        state: DownloadState,
        event: DownloadEvent,
        inferenceIdle: Boolean = true,
        verifiedFileExists: Boolean = false,
        failure: DownloadError = DownloadError.Unknown,
    ): Transition {
        if (event == DownloadEvent.Delete) {
            return when (val decision = DeletePolicy.allow(state, inferenceIdle)) {
                PolicyDecision.Allow -> Transition.Applied(
                    state = DownloadState.NotDownloaded,
                    error = null,
                    checksum = ChecksumResult.NotChecked,
                )
                is PolicyDecision.Deny -> Transition.Rejected(decision.error)
            }
        }
        if (event == DownloadEvent.Deactivate && !inferenceIdle) {
            return Transition.Rejected(DownloadError.Busy)
        }
        return apply(state, event, verifiedFileExists, failure)
            ?: Transition.Rejected(DownloadError.Unknown)
    }

    fun onOrThrow(
        state: DownloadState,
        event: DownloadEvent,
        inferenceIdle: Boolean = true,
        verifiedFileExists: Boolean = false,
        failure: DownloadError = DownloadError.Unknown,
    ): Transition.Applied = when (val result = on(state, event, inferenceIdle, verifiedFileExists, failure)) {
        is Transition.Applied -> result
        is Transition.Rejected -> error(result.error.name)
    }

    private fun apply(
        state: DownloadState,
        event: DownloadEvent,
        verifiedFileExists: Boolean,
        failure: DownloadError,
    ): Transition.Applied? = when (event) {
        DownloadEvent.Enqueue ->
            if (state == DownloadState.NotDownloaded || state == DownloadState.Failed || state == DownloadState.Paused) {
                applied(DownloadState.Queued)
            } else {
                null
            }
        DownloadEvent.TransferStarted ->
            if (state == DownloadState.Queued) applied(DownloadState.Downloading) else null
        DownloadEvent.PreconditionsFailed ->
            if (state == DownloadState.Queued) applied(DownloadState.Failed, failure) else null
        DownloadEvent.Progress ->
            if (state == DownloadState.Downloading) applied(DownloadState.Downloading) else null
        DownloadEvent.UserPaused ->
            if (state == DownloadState.Downloading) applied(DownloadState.Paused) else null
        DownloadEvent.BytesComplete ->
            if (state == DownloadState.Downloading) applied(DownloadState.Verifying) else null
        DownloadEvent.TransportFailed ->
            if (state == DownloadState.Downloading) applied(DownloadState.Failed, failure) else null
        DownloadEvent.ProcessDied ->
            if (state == DownloadState.Downloading || state == DownloadState.Verifying) {
                applied(DownloadState.Paused, DownloadError.ProcessDeath)
            } else {
                null
            }
        DownloadEvent.HashMatched ->
            if (state == DownloadState.Verifying) {
                applied(DownloadState.Downloaded, checksum = ChecksumResult.Match)
            } else {
                null
            }
        DownloadEvent.HashMismatch ->
            if (state == DownloadState.Verifying) {
                applied(
                    DownloadState.Failed,
                    DownloadError.ChecksumMismatch,
                    ChecksumResult.Mismatch,
                )
            } else {
                null
            }
        DownloadEvent.Activate ->
            if (state == DownloadState.Downloaded) applied(DownloadState.Active) else null
        DownloadEvent.Deactivate ->
            if (state == DownloadState.Active) applied(DownloadState.Downloaded) else null
        DownloadEvent.ActivateOther ->
            if (state == DownloadState.Active) applied(DownloadState.Downloaded) else null
        DownloadEvent.Retry ->
            if (state == DownloadState.Failed) applied(DownloadState.Queued) else null
        DownloadEvent.Cancel -> when {
            state == DownloadState.Active -> null
            verifiedFileExists -> applied(DownloadState.Downloaded, checksum = ChecksumResult.Match)
            else -> applied(DownloadState.NotDownloaded, checksum = ChecksumResult.NotChecked)
        }
        DownloadEvent.Delete -> null
    }

    private fun applied(
        state: DownloadState,
        error: DownloadError? = null,
        checksum: ChecksumResult? = null,
    ) = Transition.Applied(state, error, checksum)
}
