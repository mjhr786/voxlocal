package app.voxlocal.data.db

import androidx.room.Dao
import androidx.room.Query

/** Read-only until the recorder stores a transcript. There is no insert. */
@Dao
interface HistoryDao {
    @Query("SELECT COUNT(*) FROM history")
    suspend fun count(): Int
}
