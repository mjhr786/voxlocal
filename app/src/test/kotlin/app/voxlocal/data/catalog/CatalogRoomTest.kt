package app.voxlocal.data.catalog

import android.app.Application
import androidx.room.Room
import app.voxlocal.data.db.AppDatabase
import app.voxlocal.domain.download.CommandResult
import app.voxlocal.domain.download.UnattendedResume
import app.voxlocal.domain.model.CatalogEntry
import app.voxlocal.domain.model.ChecksumResult
import app.voxlocal.domain.model.DownloadError
import app.voxlocal.domain.model.DownloadJob
import app.voxlocal.domain.model.DownloadState
import app.voxlocal.domain.model.EpochClock
import app.voxlocal.domain.model.FileFacts
import app.voxlocal.domain.model.InferenceGate
import app.voxlocal.domain.model.ModelCatalog
import app.voxlocal.domain.model.ModelFileStore
import app.voxlocal.domain.model.ModelFormat
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.model.ModelPaths
import app.voxlocal.domain.model.ModelRole
import app.voxlocal.domain.model.ShippingEngine
import app.voxlocal.domain.settings.Settings
import app.voxlocal.FakeSettingsRepository
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CatalogRoomTest {
    @Test
    fun historyIsSchemaVersionOneAndHasNoRows() = runBlocking {
        withDatabase { database ->
            assertEquals(0, database.history().count())
            assertEquals(1, database.openHelper.writableDatabase.version)
            assertEquals(HISTORY_COLUMNS, pragmaColumns(database, "history"))
            assertEquals(JOB_COLUMNS, pragmaColumns(database, "download_jobs"))
            val indexes = pragmaNames(database, "PRAGMA index_list(`history`)")
            assertTrue(indexes.any { it.contains("createdAtEpochMs") })
        }
    }

    @Test
    fun theFixtureCannotBeQueuedOrActivated() = runBlocking {
        harness(listOf(FixtureCatalog.speech)).use { stand ->
            assertEquals(
                CommandResult.Rejected(DownloadError.FixtureBlocked),
                stand.coordinator.enqueue(FixtureCatalog.speech.id),
            )
            assertEquals(
                CommandResult.Rejected(DownloadError.FixtureBlocked),
                stand.coordinator.activate(FixtureCatalog.speech.id),
            )
            assertTrue(stand.jobs.all().isEmpty())
            assertTrue(stand.resume.ids.isEmpty())
        }
    }

    @Test
    fun enqueueOfARealEntryOnlyQueuesAndDoesNotScheduleATransfer() = runBlocking {
        val entry = speech("real-asr")
        harness(listOf(entry)).use { stand ->
            assertEquals(CommandResult.Applied, stand.coordinator.enqueue(entry.id))
            val job = stand.jobs.all().single()
            assertEquals(DownloadState.Queued, job.state)
            assertTrue(stand.resume.ids.isEmpty())
        }
    }

    @Test
    fun activatingASecondSpeechModelDemotesTheFirstAndTheCacheFollowsRoom() = runBlocking {
        val first = speech("a-speech")
        val second = speech("b-speech")
        val polish = speech("polish-local", role = ModelRole.Polish)
        harness(listOf(first, second, polish)).use { stand ->
            stand.files.put(first.id, sha = first.sha256Hex, size = first.sizeBytes)
            stand.files.put(second.id, sha = second.sha256Hex, size = second.sizeBytes)
            stand.files.put(polish.id, sha = polish.sha256Hex, size = polish.sizeBytes)
            stand.jobs.saveAll(
                listOf(
                    downloaded(first),
                    downloaded(second),
                    downloaded(polish).copy(state = DownloadState.Active),
                ),
            )
            assertEquals(CommandResult.Applied, stand.coordinator.activate(first.id))
            assertEquals(CommandResult.Applied, stand.coordinator.activate(second.id))
            val rows = stand.jobs.all().associateBy { it.modelId }
            assertEquals(DownloadState.Downloaded, rows.getValue(first.id).state)
            assertEquals(DownloadState.Active, rows.getValue(second.id).state)
            assertEquals(DownloadState.Active, rows.getValue(polish.id).state)
            assertEquals(second.id.value, stand.settings.current().activeModelId)
            assertEquals(second.displayName, stand.names())
        }
    }

    @Test
    fun anIncompatibleAbiIsNotActivated() = runBlocking {
        val entry = speech("wide-asr", abi = "x86_64")
        harness(listOf(entry)).use { stand ->
            stand.files.put(entry.id, sha = entry.sha256Hex, size = entry.sizeBytes)
            stand.jobs.saveAll(listOf(downloaded(entry)))
            val result = stand.coordinator.activate(entry.id)
            assertEquals(CommandResult.Rejected(DownloadError.Incompatible), result)
            assertEquals(DownloadState.Downloaded, stand.jobs.all().single().state)
        }
    }

    @Test
    fun aBadChecksumCannotBecomeActive() = runBlocking {
        val entry = speech("bad-asr")
        harness(listOf(entry)).use { stand ->
            stand.files.put(entry.id, sha = "ffff", size = entry.sizeBytes)
            stand.jobs.saveAll(listOf(downloaded(entry)))
            val result = stand.coordinator.activate(entry.id)
            assertEquals(CommandResult.Rejected(DownloadError.ChecksumMismatch), result)
            val job = stand.jobs.all().single()
            assertEquals(DownloadState.Failed, job.state)
            assertEquals(DownloadError.ChecksumMismatch, job.errorCode)
            assertEquals(listOf(entry.id.value), stand.files.deleted)
        }
    }

    @Test
    fun theActiveRowIsNotDeletedUntilItIsDeactivated() = runBlocking {
        val entry = speech("kept-asr")
        harness(listOf(entry)).use { stand ->
            stand.files.put(entry.id, sha = entry.sha256Hex, size = entry.sizeBytes)
            stand.jobs.saveAll(listOf(downloaded(entry).copy(state = DownloadState.Active)))
            val result = stand.coordinator.delete(entry.id)
            assertTrue(result is CommandResult.Rejected)
            assertEquals(DownloadState.Active, stand.jobs.all().single().state)
            assertTrue(stand.files.deleted.isEmpty())
            assertEquals(CommandResult.Applied, stand.coordinator.deactivate(entry.id))
            assertEquals(CommandResult.Applied, stand.coordinator.delete(entry.id))
            assertEquals(DownloadState.NotDownloaded, stand.jobs.all().single().state)
            assertEquals(listOf(entry.id.value), stand.files.deleted)
            assertNull(stand.settings.current().activeModelId)
        }
    }

    @Test
    fun deletionWhileBusyIsRefused() = runBlocking {
        val entry = speech("busy-asr")
        harness(listOf(entry)).use { stand ->
            stand.gate.idle = false
            stand.jobs.saveAll(listOf(downloaded(entry)))
            assertEquals(
                CommandResult.Rejected(DownloadError.Busy),
                stand.coordinator.delete(entry.id),
            )
            assertEquals(DownloadState.Downloaded, stand.jobs.all().single().state)
            assertTrue(stand.files.deleted.isEmpty())
        }
    }

    @Test
    fun startupTrustsAVerifiedRoomRowOverTheCache() = runBlocking {
        val entry = speech("warm-asr")
        harness(listOf(entry), Settings.Default.copy(activeModelId = "stale-id")).use { stand ->
            stand.files.put(entry.id, sha = entry.sha256Hex, size = entry.sizeBytes)
            stand.jobs.saveAll(listOf(downloaded(entry).copy(state = DownloadState.Active)))
            stand.coordinator.reconcileOnStartup()
            assertEquals(DownloadState.Active, stand.jobs.all().single().state)
            assertEquals(entry.id.value, stand.settings.current().activeModelId)
            assertEquals(entry.displayName, stand.names())
            assertTrue(stand.swept)
        }
    }

    @Test
    fun aMissingOrBadActiveFileClearsTheCacheAndIsNotPromotedFromIt() = runBlocking {
        val missing = speech("gone-asr")
        val bad = speech("tampered-asr")
        harness(listOf(missing), Settings.Default.copy(activeModelId = missing.id.value)).use { stand ->
            stand.jobs.saveAll(listOf(downloaded(missing).copy(state = DownloadState.Active)))
            stand.coordinator.reconcileOnStartup()
            val job = stand.jobs.all().single()
            assertEquals(DownloadState.Failed, job.state)
            assertEquals(DownloadError.MissingFile, job.errorCode)
            assertNull(stand.settings.current().activeModelId)
            assertNull(stand.names())
        }
        harness(listOf(bad), Settings.Default.copy(activeModelId = bad.id.value)).use { stand ->
            stand.files.put(bad.id, sha = "ffff", size = bad.sizeBytes)
            stand.jobs.saveAll(listOf(downloaded(bad).copy(state = DownloadState.Active)))
            stand.coordinator.reconcileOnStartup()
            assertEquals(DownloadState.Failed, stand.jobs.all().single().state)
            assertEquals(DownloadError.MissingFile, stand.jobs.all().single().errorCode)
            assertNull(stand.settings.current().activeModelId)
        }
        harness(listOf(speech("idle-asr")), Settings.Default.copy(activeModelId = "cache-only")).use { stand ->
            stand.coordinator.reconcileOnStartup()
            assertTrue(stand.jobs.all().isEmpty())
            assertNull(stand.settings.current().activeModelId)
        }
    }

    @Test
    fun twoVerifiedActiveSpeechRowsKeepOneAndDemoteTheOther() = runBlocking {
        val first = speech("a-speech")
        val second = speech("b-speech")
        harness(listOf(first, second)).use { stand ->
            stand.files.put(first.id, sha = first.sha256Hex, size = first.sizeBytes)
            stand.files.put(second.id, sha = second.sha256Hex, size = second.sizeBytes)
            stand.jobs.saveAll(
                listOf(
                    downloaded(first).copy(state = DownloadState.Active),
                    downloaded(second).copy(state = DownloadState.Active),
                ),
            )
            stand.coordinator.reconcileOnStartup()
            val rows = stand.jobs.all().associateBy { it.modelId }
            assertEquals(DownloadState.Active, rows.getValue(first.id).state)
            assertEquals(DownloadState.Downloaded, rows.getValue(second.id).state)
            assertEquals(first.id.value, stand.settings.current().activeModelId)
        }
    }

    @Test
    fun anAlreadyPausedProcessDeathRowIsResumedAndAUserPauseIsNot() = runBlocking {
        val dead = speech("dead-asr")
        val user = speech("user-asr")
        harness(listOf(dead, user)).use { stand ->
            stand.jobs.saveAll(
                listOf(
                    downloaded(dead).copy(
                        state = DownloadState.Paused,
                        errorCode = DownloadError.ProcessDeath,
                        checksumResult = ChecksumResult.NotChecked,
                    ),
                    downloaded(user).copy(
                        state = DownloadState.Paused,
                        errorCode = null,
                        checksumResult = ChecksumResult.NotChecked,
                    ),
                ),
            )
            stand.coordinator.reconcileOnStartup()
            assertEquals(listOf(dead.id), stand.resume.ids)
            val rows = stand.jobs.all().associateBy { it.modelId }
            assertEquals(DownloadState.Paused, rows.getValue(user.id).state)
            assertNull(rows.getValue(user.id).errorCode)
        }
    }

    @Test
    fun aDeadTransferPausesAndOnlyANonFixtureAsksForResume() = runBlocking {
        val real = speech("real-asr")
        val partial = ModelPaths.partialRelative(real.id)
        harness(listOf(real, FixtureCatalog.speech)).use { stand ->
            stand.jobs.saveAll(
                listOf(
                    downloaded(real).copy(
                        state = DownloadState.Downloading,
                        partialRelativePath = partial,
                        checksumResult = ChecksumResult.NotChecked,
                    ),
                    downloaded(FixtureCatalog.speech).copy(state = DownloadState.Verifying),
                ),
            )
            stand.coordinator.reconcileOnStartup()
            val rows = stand.jobs.all().associateBy { it.modelId }
            assertEquals(DownloadState.Paused, rows.getValue(real.id).state)
            assertEquals(DownloadError.ProcessDeath, rows.getValue(real.id).errorCode)
            assertEquals(partial, rows.getValue(real.id).partialRelativePath)
            assertEquals(DownloadState.Paused, rows.getValue(FixtureCatalog.speech.id).state)
            assertEquals(listOf(real.id), stand.resume.ids)
        }
    }

    @Test
    fun anActiveFixtureIsNotKeptAndDoesNotFillTheCache() = runBlocking {
        harness(
            listOf(FixtureCatalog.speech),
            Settings.Default.copy(activeModelId = FixtureCatalog.speech.id.value),
        ).use { stand ->
            stand.jobs.saveAll(
                listOf(downloaded(FixtureCatalog.speech).copy(state = DownloadState.Active)),
            )
            stand.coordinator.reconcileOnStartup()
            val job = stand.jobs.all().single()
            assertEquals(DownloadState.Failed, job.state)
            assertEquals(DownloadError.MissingFile, job.errorCode)
            assertNull(stand.settings.current().activeModelId)
            assertNull(stand.names())
        }
    }

    @Test
    fun aFailedCacheWriteDoesNotRollBackTheRoomRow() = runBlocking {
        val entry = speech("cached-asr")
        harness(listOf(entry)).use { stand ->
            stand.files.put(entry.id, sha = entry.sha256Hex, size = entry.sizeBytes)
            stand.jobs.saveAll(listOf(downloaded(entry)))
            stand.settings.failActiveWrite = true
            assertEquals(CommandResult.Applied, stand.coordinator.activate(entry.id))
            assertEquals(DownloadState.Active, stand.jobs.all().single().state)
            assertNull(stand.settings.current().activeModelId)
            assertEquals(entry.displayName, stand.names())
        }
    }

    @Test
    fun cancelOfAnUnverifiedTransferRemovesTheManagedFiles() = runBlocking {
        val entry = speech("cancel-asr")
        harness(listOf(entry)).use { stand ->
            stand.jobs.saveAll(
                listOf(
                    downloaded(entry).copy(
                        state = DownloadState.Downloading,
                        checksumResult = ChecksumResult.NotChecked,
                        remoteSize = null,
                    ),
                ),
            )
            assertEquals(CommandResult.Applied, stand.coordinator.cancel(entry.id))
            val job = stand.jobs.all().single()
            assertEquals(DownloadState.NotDownloaded, job.state)
            assertEquals(ChecksumResult.NotChecked, job.checksumResult)
            assertEquals(listOf(entry.id.value), stand.files.deleted)
        }
    }

    @Test
    fun cancelKeepsAVerifiedFileAndDeletesOnlyThePartial() = runBlocking {
        val entry = speech("kept-download")
        harness(listOf(entry)).use { stand ->
            stand.files.put(entry.id, sha = entry.sha256Hex, size = entry.sizeBytes)
            stand.jobs.saveAll(listOf(downloaded(entry).copy(state = DownloadState.Downloading)))
            assertEquals(CommandResult.Applied, stand.coordinator.cancel(entry.id))
            assertEquals(DownloadState.Downloaded, stand.jobs.all().single().state)
            assertEquals(listOf("partial:${entry.id.value}"), stand.files.deleted)
            assertTrue(stand.files.inspect(entry.id, null).exists)
        }
    }

    @Test
    fun anActiveRowCannotBeCancelled() = runBlocking {
        val entry = speech("active-asr")
        harness(listOf(entry)).use { stand ->
            stand.files.put(entry.id, sha = entry.sha256Hex, size = entry.sizeBytes)
            stand.jobs.saveAll(listOf(downloaded(entry).copy(state = DownloadState.Active)))
            assertEquals(
                CommandResult.Rejected(DownloadError.Unknown),
                stand.coordinator.cancel(entry.id),
            )
            assertEquals(DownloadState.Active, stand.jobs.all().single().state)
            assertEquals(emptyList<String>(), stand.files.deleted)
        }
    }

    @Test
    fun aFixtureCannotBeCancelled() = runBlocking {
        harness(listOf(FixtureCatalog.speech)).use { stand ->
            assertEquals(
                CommandResult.Rejected(DownloadError.FixtureBlocked),
                stand.coordinator.cancel(FixtureCatalog.speech.id),
            )
            assertEquals(emptyList<String>(), stand.files.deleted)
        }
    }

    private class Harness(
        val jobs: RoomModelRepository,
        val coordinator: RoomDownloadCoordinator,
        val files: MemoryFiles,
        val settings: FakeSettingsRepository,
        val resume: MemoryResume,
        val database: AppDatabase,
        val gate: ToggleGate,
        private val sweepFlag: SweepFlag,
    ) : AutoCloseable {
        val swept: Boolean get() = sweepFlag.done

        suspend fun names(): String? = coordinator.activeDisplayName.first()

        override fun close() {
            database.close()
        }
    }

    private suspend fun Harness.use(block: suspend (Harness) -> Unit) {
        try {
            block(this)
        } finally {
            close()
        }
    }

    private fun harness(entries: List<CatalogEntry>, settings: Settings = Settings.Default): Harness {
        val database = database()
        val files = MemoryFiles()
        val repository = FakeSettingsRepository(settings)
        val resume = MemoryResume()
        val gate = ToggleGate()
        val sweepFlag = SweepFlag()
        val jobs = RoomModelRepository(database)
        val coordinator = RoomDownloadCoordinator(
            catalog = MemoryCatalog(entries),
            jobs = jobs,
            files = files,
            settings = repository,
            gate = gate,
            clock = EpochClock { 1_700_000_000_000 },
            resume = resume,
            sweepAudio = { sweepFlag.done = true },
        )
        return Harness(jobs, coordinator, files, repository, resume, database, gate, sweepFlag)
    }
}

private class MemoryCatalog(override val entries: List<CatalogEntry>) : ModelCatalog

private class ToggleGate : InferenceGate {
    var idle: Boolean = true
    override fun isIdle(): Boolean = idle
}

private class SweepFlag {
    var done: Boolean = false
}

private class MemoryResume : UnattendedResume {
    val ids = mutableListOf<ModelId>()
    override fun schedule(modelId: ModelId) {
        ids += modelId
    }
}

private class MemoryFiles : ModelFileStore {
    private val facts = mutableMapOf<String, FileFacts>()
    val deleted = mutableListOf<String>()

    fun put(id: ModelId, sha: String, size: Long) {
        facts[id.value] = FileFacts(
            exists = true,
            lengthBytes = size,
            sha256Hex = sha,
            relativePath = ModelPaths.finalRelative(id),
        )
    }

    override fun inspect(modelId: ModelId, relativePath: String?): FileFacts =
        facts[modelId.value] ?: FileFacts.Missing

    override fun deleteManaged(modelId: ModelId) {
        deleted += modelId.value
        facts.remove(modelId.value)
    }

    override fun deletePartial(modelId: ModelId) {
        deleted += "partial:${modelId.value}"
    }

    override fun absoluteFinal(modelId: ModelId): String? = null
}

private fun speech(
    id: String,
    role: ModelRole = ModelRole.Speech,
    abi: String = ShippingEngine.ABI,
) = CatalogEntry(
    id = ModelId(id),
    displayName = id,
    version = "1",
    languages = listOf("en"),
    role = role,
    format = ModelFormat.Gguf,
    engineId = ShippingEngine.ID,
    url = "https://example.invalid/$id.gguf",
    sizeBytes = 4,
    sha256Hex = "abcd",
    licenseName = "test",
    attribution = "test",
    minimumRamBytes = 0,
    abi = abi,
    isFixture = false,
)

private fun downloaded(entry: CatalogEntry) = DownloadJob(
    modelId = entry.id,
    state = DownloadState.Downloaded,
    bytesDownloaded = entry.sizeBytes,
    remoteSize = entry.sizeBytes,
    partialRelativePath = null,
    finalRelativePath = ModelPaths.finalRelative(entry.id),
    checksumResult = ChecksumResult.Match,
    errorCode = null,
    supportsRange = null,
    createdAtEpochMs = 1,
    updatedAtEpochMs = 1,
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

private suspend fun withDatabase(block: suspend (AppDatabase) -> Unit) {
    val database = database()
    try {
        block(database)
    } finally {
        database.close()
    }
}

private fun pragmaColumns(database: AppDatabase, table: String): Set<String> =
    pragmaNames(database, "PRAGMA table_info(`$table`)")

private fun pragmaNames(database: AppDatabase, sql: String): Set<String> {
    val names = linkedSetOf<String>()
    database.openHelper.writableDatabase.query(sql).use { cursor ->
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

private val JOB_COLUMNS = setOf(
    "modelId",
    "state",
    "bytesDownloaded",
    "remoteSize",
    "partialRelativePath",
    "finalRelativePath",
    "checksumResult",
    "errorCode",
    "supportsRange",
    "createdAtEpochMs",
    "updatedAtEpochMs",
)
