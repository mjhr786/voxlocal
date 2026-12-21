package app.voxlocal.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadJobDao {
    @Query("SELECT * FROM download_jobs")
    suspend fun all(): List<DownloadJobEntity>

    @Query("SELECT * FROM download_jobs")
    fun observe(): Flow<List<DownloadJobEntity>>

    @Upsert
    suspend fun upsert(entity: DownloadJobEntity)
}
