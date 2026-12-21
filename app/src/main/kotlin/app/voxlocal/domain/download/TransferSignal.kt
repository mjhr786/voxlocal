package app.voxlocal.domain.download

/** A tap forwarded to the download service. It does not open a socket by itself. */
enum class TransferSignal {
    Pause,
    Cancel,
}
