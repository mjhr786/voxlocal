package app.voxlocal.data.catalog

import android.app.Application
import androidx.room.Room
import app.voxlocal.data.db.AppDatabase
import app.voxlocal.domain.history.NewHistoryEntry
import app.voxlocal.domain.model.EpochClock
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.session.InsertionOutcome
import app.voxlocal.domain.session.SessionOrigin
import app.voxlocal.domain.text.PolishMode
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class HistoryRoomTest {
    @Test
    fun appendGetAndDeleteKeepSchemaVersionOne() = runBlocking {
        val database = database()
        try {
            var now = 1_700_000_000_000L
            val repository = RoomHistoryRepository(database, EpochClock { now })
            assertEquals(0, database.history().count())
            assertEquals(1, database.openHelper.writableDatabase.version)
            assertEquals(HISTORY_COLUMNS, columns(database))

            val first = repository.append(entry("hello", "hello "))
            now = 1_700_000_000_100L
            val second = repository.append(entry("again", "again"))
            val newestFirst = repository.observeAll().first().map { it.id }
            assertEquals(listOf(second, first), newestFirst)

            val stored = repository.get(first)
            assertEquals("hello", stored?.transcript)
            assertEquals("hello ", stored?.deliveredText)
            assertEquals(PolishMode.Deterministic, stored?.polishMode)
            assertEquals(ModelId("speech-1"), stored?.modelId)
            assertNull(stored?.polishModelId)
            assertEquals(1_000L, stored?.durationMs)
            assertEquals(40L, stored?.asrDurationMs)
            assertEquals(5L, stored?.polishDurationMs)
            assertEquals("en", stored?.language)
            assertEquals(InsertionOutcome.NotRequested, stored?.insertionOutcome)
            assertEquals(SessionOrigin.InApp, stored?.origin)
            assertEquals(1_700_000_000_000L, stored?.createdAtEpochMs)

            repository.updateOutcome(first, InsertionOutcome.CopyOffered)
            assertEquals(InsertionOutcome.CopyOffered, repository.get(first)?.insertionOutcome)

            repository.delete(first)
            assertNull(repository.get(first))
            assertEquals(1, database.history().count())
            repository.deleteAll()
            assertEquals(0, database.history().count())
            assertEquals(HISTORY_COLUMNS, columns(database))
        } finally {
            database.close()
        }
    }
}

private fun entry(transcript: String, delivered: String) = NewHistoryEntry(
    transcript = transcript,
    deliveredText = delivered,
    polishMode = PolishMode.Deterministic,
    modelId = ModelId("speech-1"),
    polishModelId = null,
    durationMs = 1_000,
    asrDurationMs = 40,
    polishDurationMs = 5,
    language = "en",
    insertionOutcome = InsertionOutcome.NotRequested,
    origin = SessionOrigin.InApp,
)

private fun database(): AppDatabase {
    val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "voxlocal-room-test").apply { isDaemon = true }
    }
    return Room.inMemoryDatabaseBuilder(
        RuntimeEnvironment.getApplication(),
        AppDatabase::class.java,
    )
        .allowMainThreadQueries()
        .setQueryExecutor(executor)
        .setTransactionExecutor(executor)
        .build()
}

private fun columns(database: AppDatabase): Set<String> {
    val names = linkedSetOf<String>()
    database.openHelper.writableDatabase.query("PRAGMA table_info(`history`)").use { cursor ->
        while (cursor.moveToNext()) names += cursor.getString(1)
    }
    return names
}

private val HISTORY_COLUMNS = setOf(
    "id",
    "createdAtEpochMs",
    "transcript",
    "deliveredText",
    "polishMode",
    "modelId",
    "polishModelId",
    "durationMs",
    "asrDurationMs",
    "polishDurationMs",
    "language",
    "insertionOutcome",
    "origin",
)
