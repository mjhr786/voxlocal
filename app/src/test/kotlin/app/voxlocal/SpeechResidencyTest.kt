package app.voxlocal

import app.voxlocal.domain.download.ModelJobStore
import app.voxlocal.domain.engine.EngineError
import app.voxlocal.domain.engine.LoadResult
import app.voxlocal.domain.engine.ModelFile
import app.voxlocal.domain.engine.SpeechRecognitionEngine
import app.voxlocal.domain.engine.SpeechSession
import app.voxlocal.domain.engine.TranscribeOptions
import app.voxlocal.domain.model.CatalogEntry
import app.voxlocal.domain.model.DownloadJob
import app.voxlocal.domain.model.DownloadState
import app.voxlocal.domain.model.ModelCatalog
import app.voxlocal.domain.model.ModelFormat
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.model.ModelRole
import app.voxlocal.domain.model.ShippingEngine
import app.voxlocal.domain.model.notDownloadedJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeechResidencyTest {
    @Test
    fun oneVerifiedSpeechFileLoads() = runBlocking {
        val id = ModelId("speech-small")
        val engine = FakeResidentEngine()
        val result = residency(
            jobs = listOf(active(id)),
            entries = listOf(entry(id, fixture = false)),
            paths = mapOf(id to "/data/speech-small.gguf"),
            engine = engine,
        ).sync()

        assertEquals(LoadResult.Loaded, result)
        assertEquals(listOf(ModelFile(id, "/data/speech-small.gguf")), engine.loads)
        assertEquals(0, engine.unloads)
    }

    @Test
    fun aFixtureIsNotLoaded() = runBlocking {
        val fixture = ModelId("fixture-asr")
        val speech = ModelId("speech-small")
        val engine = FakeResidentEngine()
        val result = residency(
            jobs = listOf(active(fixture), active(speech)),
            entries = listOf(entry(fixture, fixture = true), entry(speech, fixture = false)),
            paths = mapOf(speech to "/data/speech-small.gguf"),
            engine = engine,
        ).sync()

        assertEquals(LoadResult.Loaded, result)
        assertEquals(listOf(ModelFile(speech, "/data/speech-small.gguf")), engine.loads)
    }

    @Test
    fun missingFileUnloadsAndDoesNotLoad() = runBlocking {
        val id = ModelId("speech-small")
        val engine = FakeResidentEngine()
        val result = residency(
            jobs = listOf(active(id)),
            entries = listOf(entry(id, fixture = false)),
            paths = emptyMap(),
            engine = engine,
        ).sync()

        assertEquals(LoadResult.Failed(EngineError.NotLoaded), result)
        assertEquals(0, engine.loads.size)
        assertEquals(1, engine.unloads)
    }

    @Test
    fun zeroOrSeveralActiveSpeechRowsUnload() = runBlocking {
        val first = ModelId("one")
        val second = ModelId("two")
        val none = FakeResidentEngine()
        assertNull(
            residency(emptyList(), emptyList(), emptyMap(), none).sync(),
        )
        assertEquals(1, none.unloads)

        val many = FakeResidentEngine()
        assertNull(
            residency(
                jobs = listOf(active(first), active(second)),
                entries = listOf(entry(first, fixture = false), entry(second, fixture = false)),
                paths = mapOf(first to "/data/one.gguf", second to "/data/two.gguf"),
                engine = many,
            ).sync(),
        )
        assertEquals(0, many.loads.size)
        assertEquals(1, many.unloads)
    }

    @Test
    fun aPolishRowIsNotResident() = runBlocking {
        val id = ModelId("polish")
        val engine = FakeResidentEngine()
        val result = residency(
            jobs = listOf(active(id)),
            entries = listOf(entry(id, fixture = false, role = ModelRole.Polish)),
            paths = mapOf(id to "/data/polish.gguf"),
            engine = engine,
        ).sync()

        assertNull(result)
        assertEquals(0, engine.loads.size)
        assertEquals(1, engine.unloads)
    }

    private fun residency(
        jobs: List<DownloadJob>,
        entries: List<CatalogEntry>,
        paths: Map<ModelId, String>,
        engine: FakeResidentEngine,
    ) = SpeechResidency(
        jobs = MemoryJobs(jobs),
        catalog = MemoryCatalog(entries),
        absoluteFinal = { id -> paths[id] },
        engine = engine,
    )

    private fun active(id: ModelId): DownloadJob = notDownloadedJob(id, 1L).copy(state = DownloadState.Active)

    private fun entry(id: ModelId, fixture: Boolean, role: ModelRole = ModelRole.Speech) = CatalogEntry(
        id = id,
        displayName = id.value,
        version = "0",
        languages = listOf("en"),
        role = role,
        format = ModelFormat.Gguf,
        engineId = ShippingEngine.ID,
        url = "https://example.invalid/${id.value}",
        sizeBytes = 1,
        sha256Hex = "ab".repeat(32),
        licenseName = "test",
        attribution = "test",
        minimumRamBytes = 0,
        abi = ShippingEngine.ABI,
        isFixture = fixture,
    )
}

private class MemoryJobs(private val rows: List<DownloadJob>) : ModelJobStore {
    override suspend fun all(): List<DownloadJob> = rows

    override fun observe(): Flow<List<DownloadJob>> = flowOf(rows)

    override suspend fun saveAll(jobs: List<DownloadJob>) = Unit
}

private class MemoryCatalog(override val entries: List<CatalogEntry>) : ModelCatalog

private class FakeResidentEngine : SpeechRecognitionEngine {
    val loads = mutableListOf<ModelFile>()
    var unloads: Int = 0

    override val engineId: String = ShippingEngine.ID
    override var residentModelId: ModelId? = null

    override fun libraryVersion(): String = "0.6.0"

    override suspend fun load(file: ModelFile): LoadResult {
        loads += file
        residentModelId = file.modelId
        return LoadResult.Loaded
    }

    override suspend fun unload() {
        unloads += 1
        residentModelId = null
    }

    override fun openSession(options: TranscribeOptions): SpeechSession = error("unused")
}
