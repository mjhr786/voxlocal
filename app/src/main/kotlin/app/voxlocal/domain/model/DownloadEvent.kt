package app.voxlocal.domain.model

enum class DownloadEvent {
    Enqueue,
    TransferStarted,
    PreconditionsFailed,
    Progress,
    UserPaused,
    BytesComplete,
    TransportFailed,
    ProcessDied,
    HashMatched,
    HashMismatch,
    Activate,
    Deactivate,
    ActivateOther,
    Delete,
    Retry,
    Cancel,
}
