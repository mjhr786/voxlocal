package app.voxlocal.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Query("SELECT COUNT(*) FROM history")
    suspend fun count(): Int

    @Query("SELECT * FROM history ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE id = :id")
    suspend fun get(id: String): HistoryEntity?

    @Insert
    suspend fun insert(entity: HistoryEntity)

    @Query("UPDATE history SET insertionOutcome = :outcome WHERE id = :id")
    suspend fun updateOutcome(id: String, outcome: String)

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM history")
    suspend fun deleteAll()
}
