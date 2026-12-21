package app.voxlocal.domain.history

import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.session.InsertionOutcome
import app.voxlocal.domain.session.SessionOrigin
import app.voxlocal.domain.text.PolishMode
import kotlinx.coroutines.flow.Flow

@JvmInline
value class HistoryId(val value: String)

data class HistoryEntry(
    val id: HistoryId,
    val createdAtEpochMs: Long,
    val transcript: String,
    val deliveredText: String,
    val polishMode: PolishMode,
    val modelId: ModelId,
    val polishModelId: ModelId?,
    val durationMs: Long,
    val asrDurationMs: Long,
    val polishDurationMs: Long,
    val language: String?,
    val insertionOutcome: InsertionOutcome,
    val origin: SessionOrigin,
)

data class NewHistoryEntry(
    val transcript: String,
    val deliveredText: String,
    val polishMode: PolishMode,
    val modelId: ModelId,
    val polishModelId: ModelId?,
    val durationMs: Long,
    val asrDurationMs: Long,
    val polishDurationMs: Long,
    val language: String?,
    val insertionOutcome: InsertionOutcome,
    val origin: SessionOrigin,
)

interface HistoryRepository {
    fun observeAll(): Flow<List<HistoryEntry>>

    suspend fun get(id: HistoryId): HistoryEntry?

    suspend fun append(entry: NewHistoryEntry): HistoryId

    suspend fun updateOutcome(id: HistoryId, outcome: InsertionOutcome)

    suspend fun delete(id: HistoryId)

    suspend fun deleteAll()
}

/** Copy is explicit. The implementation clears only after the user has left and come back. */
interface TranscriptClipboard {
    fun copy(text: String)

    fun clearIfReturning()

    fun clearForNextTake()
}

object NoClipboard : TranscriptClipboard {
    override fun copy(text: String) = Unit

    override fun clearIfReturning() = Unit

    override fun clearForNextTake() = Unit
}
