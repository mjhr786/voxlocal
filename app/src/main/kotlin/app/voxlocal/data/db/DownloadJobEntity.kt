package app.voxlocal.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "download_jobs")
data class DownloadJobEntity(
    @PrimaryKey val modelId: String,
    val state: String,
    val bytesDownloaded: Long,
    val remoteSize: Long?,
    val partialRelativePath: String?,
    val finalRelativePath: String?,
    val checksumResult: String,
    val errorCode: String?,
    val supportsRange: Boolean?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)
