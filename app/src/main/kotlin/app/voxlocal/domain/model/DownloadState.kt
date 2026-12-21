package app.voxlocal.domain.model

enum class DownloadState {
    NotDownloaded,
    Queued,
    Downloading,
    Paused,
    Verifying,
    Downloaded,
    Failed,
    Active,
}

enum class ChecksumResult {
    NotChecked,
    Match,
    Mismatch,
}

enum class DownloadError {
    None,
    Offline,
    Http,
    DiskFull,
    SizeMismatch,
    ChecksumMismatch,
    RedirectRejected,
    MissingFile,
    Busy,
    Cancelled,
    ProcessDeath,
    Incompatible,
    FixtureBlocked,
    Unknown,
}
