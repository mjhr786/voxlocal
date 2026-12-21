package app.voxlocal.data.catalog

import androidx.room.withTransaction
import app.voxlocal.data.db.AppDatabase
import app.voxlocal.data.db.DownloadJobEntity
import app.voxlocal.domain.download.ModelJobStore
import app.voxlocal.domain.model.ChecksumResult
import app.voxlocal.domain.model.DownloadError
import app.voxlocal.domain.model.DownloadJob
import app.voxlocal.domain.model.DownloadState
import app.voxlocal.domain.model.ModelId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomModelRepository(
    private val database: AppDatabase,
) : ModelJobStore {
    override suspend fun all(): List<DownloadJob> = database.downloadJobs().all().map { it.toJob() }

    override fun observe(): Flow<List<DownloadJob>> =
        database.downloadJobs().observe().map { rows -> rows.map { it.toJob() } }

    override suspend fun saveAll(jobs: List<DownloadJob>) {
        if (jobs.isEmpty()) return
        database.withTransaction {
            val dao = database.downloadJobs()
            jobs.forEach { job -> dao.upsert(job.toEntity()) }
        }
    }
}

private fun DownloadJobEntity.toJob(): DownloadJob = DownloadJob(
    modelId = ModelId(modelId),
    state = DownloadState.valueOf(state),
    bytesDownloaded = bytesDownloaded,
    remoteSize = remoteSize,
    partialRelativePath = partialRelativePath,
    finalRelativePath = finalRelativePath,
    checksumResult = ChecksumResult.valueOf(checksumResult),
    errorCode = errorCode?.let(DownloadError::valueOf),
    supportsRange = supportsRange,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
)

private fun DownloadJob.toEntity(): DownloadJobEntity = DownloadJobEntity(
    modelId = modelId.value,
    state = state.name,
    bytesDownloaded = bytesDownloaded,
    remoteSize = remoteSize,
    partialRelativePath = partialRelativePath,
    finalRelativePath = finalRelativePath,
    checksumResult = checksumResult.name,
    errorCode = errorCode?.name,
    supportsRange = supportsRange,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
)
