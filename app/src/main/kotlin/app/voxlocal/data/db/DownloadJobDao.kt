package app.voxlocal.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface DownloadJobDao {
    @Query("SELECT * FROM download_jobs")
    suspend fun all(): List<DownloadJobEntity>

    @Upsert
    suspend fun upsert(entity: DownloadJobEntity)
}
