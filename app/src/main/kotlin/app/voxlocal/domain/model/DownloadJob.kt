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
