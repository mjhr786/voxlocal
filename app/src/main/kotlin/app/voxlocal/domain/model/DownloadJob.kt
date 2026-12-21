package app.voxlocal.domain.model

data class DownloadJob(
    val modelId: ModelId,
    val state: DownloadState,
    val bytesDownloaded: Long,
    val remoteSize: Long?,
    val partialRelativePath: String?,
    val finalRelativePath: String?,
    val checksumResult: ChecksumResult,
    val errorCode: DownloadError?,
    val supportsRange: Boolean?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

fun DownloadJob.advance(applied: Transition.Applied, now: Long): DownloadJob {
    val cleared = applied.state == DownloadState.NotDownloaded
    return copy(
        state = applied.state,
        errorCode = applied.error,
        checksumResult = applied.checksum ?: checksumResult,
        bytesDownloaded = if (cleared) 0 else bytesDownloaded,
        remoteSize = if (cleared) null else remoteSize,
        partialRelativePath = if (cleared) null else partialRelativePath,
        finalRelativePath = if (cleared) null else finalRelativePath,
        supportsRange = if (cleared) null else supportsRange,
        updatedAtEpochMs = now,
    )
}

fun notDownloadedJob(modelId: ModelId, nowEpochMs: Long): DownloadJob = DownloadJob(
    modelId = modelId,
    state = DownloadState.NotDownloaded,
    bytesDownloaded = 0,
    remoteSize = null,
    partialRelativePath = null,
    finalRelativePath = null,
    checksumResult = ChecksumResult.NotChecked,
    errorCode = null,
    supportsRange = null,
    createdAtEpochMs = nowEpochMs,
    updatedAtEpochMs = nowEpochMs,
)
