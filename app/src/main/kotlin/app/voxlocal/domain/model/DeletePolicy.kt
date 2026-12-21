package app.voxlocal.domain.model

object DeletePolicy {
    fun allow(state: DownloadState, inferenceIdle: Boolean): PolicyDecision {
        if (!inferenceIdle) return PolicyDecision.Deny(DownloadError.Busy)
        if (state == DownloadState.Active) return PolicyDecision.Deny(DownloadError.Unknown)
        if (state == DownloadState.Downloaded ||
            state == DownloadState.Failed ||
            state == DownloadState.NotDownloaded ||
            state == DownloadState.Paused
        ) {
            return PolicyDecision.Allow
        }
        return PolicyDecision.Deny(DownloadError.Unknown)
    }
}
