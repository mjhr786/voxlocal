package app.voxlocal.data.catalog

import app.voxlocal.data.db.AppDatabase
import app.voxlocal.data.db.HistoryEntity
import app.voxlocal.domain.history.HistoryEntry
import app.voxlocal.domain.history.HistoryId
import app.voxlocal.domain.history.HistoryRepository
import app.voxlocal.domain.history.NewHistoryEntry
import app.voxlocal.domain.model.EpochClock
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.session.InsertionOutcome
import app.voxlocal.domain.session.SessionOrigin
import app.voxlocal.domain.text.PolishMode
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomHistoryRepository(
    private val database: AppDatabase,
    private val clock: EpochClock,
) : HistoryRepository {
    override fun observeAll(): Flow<List<HistoryEntry>> =
        database.history().observeAll().map { rows -> rows.map(::toEntry) }

    override suspend fun get(id: HistoryId): HistoryEntry? =
        database.history().get(id.value)?.let(::toEntry)

    override suspend fun append(entry: NewHistoryEntry): HistoryId {
        val id = HistoryId(UUID.randomUUID().toString())
        database.history().insert(
            HistoryEntity(
                id = id.value,
                createdAtEpochMs = clock.nowEpochMs(),
                transcript = entry.transcript,
                deliveredText = entry.deliveredText,
                polishMode = entry.polishMode.name,
                modelId = entry.modelId.value,
                polishModelId = entry.polishModelId?.value,
                durationMs = entry.durationMs,
                asrDurationMs = entry.asrDurationMs,
                polishDurationMs = entry.polishDurationMs,
                language = entry.language,
                insertionOutcome = entry.insertionOutcome.name,
                origin = entry.origin.name,
            ),
        )
        return id
    }

    override suspend fun updateOutcome(id: HistoryId, outcome: InsertionOutcome) {
        database.history().updateOutcome(id.value, outcome.name)
    }

    override suspend fun delete(id: HistoryId) {
        database.history().delete(id.value)
    }

    override suspend fun deleteAll() {
        database.history().deleteAll()
    }

    private fun toEntry(row: HistoryEntity) = HistoryEntry(
        id = HistoryId(row.id),
        createdAtEpochMs = row.createdAtEpochMs,
        transcript = row.transcript,
        deliveredText = row.deliveredText,
        polishMode = PolishMode.valueOf(row.polishMode),
        modelId = ModelId(row.modelId),
        polishModelId = row.polishModelId?.let(::ModelId),
        durationMs = row.durationMs,
        asrDurationMs = row.asrDurationMs,
        polishDurationMs = row.polishDurationMs,
        language = row.language,
        insertionOutcome = InsertionOutcome.valueOf(row.insertionOutcome),
        origin = SessionOrigin.valueOf(row.origin),
    )
}
