package app.voxlocal.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Schema version 1. The recorder writes the first row. This table has none until then.
 */
@Entity(
    tableName = "history",
    indices = [Index(value = ["createdAtEpochMs"])],
)
data class HistoryEntity(
    @PrimaryKey val id: String,
    val createdAtEpochMs: Long,
    val transcript: String,
    val deliveredText: String,
    val polishMode: String,
    val modelId: String,
    val polishModelId: String?,
    val durationMs: Long,
    val asrDurationMs: Long,
    val polishDurationMs: Long,
    val language: String?,
    val insertionOutcome: String,
    val origin: String,
)
