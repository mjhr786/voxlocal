package app.voxlocal

import app.voxlocal.domain.download.ModelJobStore
import app.voxlocal.domain.engine.EngineError
import app.voxlocal.domain.engine.LoadResult
import app.voxlocal.domain.engine.ModelFile
import app.voxlocal.domain.model.CatalogEntry
import app.voxlocal.domain.model.DownloadState
import app.voxlocal.domain.model.ModelCatalog
import app.voxlocal.domain.model.ModelFormat
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.model.ModelRole
import app.voxlocal.domain.model.PolishEngine
import app.voxlocal.domain.model.ShippingEngine
import app.voxlocal.domain.model.notDownloadedJob
import app.voxlocal.domain.text.PolishRuntime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PolishResidencyTest {
    @Test
    fun oneActivePolishFileIsLoaded() = runBlocking {
        val id = ModelId("qwen")
        val runtime = FakePolishRuntime()
        val result = residency(
            jobs = listOf(active(id)),
            entries = listOf(entry(id)),
            paths = mapOf(id to "/data/qwen.gguf"),
            runtime = runtime,
        ).sync()
        assertEquals(LoadResult.Loaded, result)
        assertEquals(listOf("/data/qwen.gguf"), runtime.loads.map { it.absolutePath })
        assertEquals(0, runtime.unloads)
    }

    @Test
    fun aSpeechRowIsNotLoadedByPolishResidency() = runBlocking {
        val id = ModelId("whisper-small")
        val runtime = FakePolishRuntime()
        val result = residency(
            jobs = listOf(active(id)),
            entries = listOf(entry(id, role = ModelRole.Speech, engineId = ShippingEngine.ID)),
            paths = mapOf(id to "/data/speech.gguf"),
            runtime = runtime,
        ).sync()
        assertNull(result)
        assertEquals(0, runtime.loads.size)
        assertEquals(1, runtime.unloads)
    }

    @Test
    fun aFailedLoadIsReportedAndDoesNotDeleteTheRow() = runBlocking {
        val id = ModelId("qwen")
        val runtime = FakePolishRuntime(result = LoadResult.Failed(EngineError.OutOfMemory))
        val result = residency(
            jobs = listOf(active(id)),
            entries = listOf(entry(id)),
            paths = mapOf(id to "/data/qwen.gguf"),
            runtime = runtime,
        ).sync()
        assertEquals(LoadResult.Failed(EngineError.OutOfMemory), result)
        assertEquals(1, runtime.loads.size)
        assertEquals(0, runtime.unloads)
    }

    private fun residency(
        jobs: List<app.voxlocal.domain.model.DownloadJob>,
        entries: List<CatalogEntry>,
        paths: Map<ModelId, String>,
        runtime: FakePolishRuntime,
    ) = PolishResidency(
        jobs = MemoryJobStore(jobs),
        catalog = MemoryModelCatalog(entries),
        absoluteFinal = { id -> paths[id] },
        runtime = runtime,
    )

    private fun active(id: ModelId) = notDownloadedJob(id, 1L).copy(state = DownloadState.Active)

    private fun entry(
        id: ModelId,
        role: ModelRole = ModelRole.Polish,
        engineId: String = PolishEngine.ID,
    ) = CatalogEntry(
        id = id,
        displayName = id.value,
        version = "0",
        languages = listOf("en"),
        role = role,
        format = ModelFormat.Gguf,
        engineId = engineId,
        url = "https://example.invalid/${id.value}",
        sizeBytes = 1,
        sha256Hex = "ab".repeat(32),
        licenseName = "test",
        attribution = "test",
        minimumRamBytes = 0,
        abi = ShippingEngine.ABI,
        isFixture = false,
    )
}

private class MemoryJobStore(
    private val rows: List<app.voxlocal.domain.model.DownloadJob>,
) : ModelJobStore {
    override suspend fun all() = rows

    override fun observe(): Flow<List<app.voxlocal.domain.model.DownloadJob>> = flowOf(rows)

    override suspend fun saveAll(jobs: List<app.voxlocal.domain.model.DownloadJob>) = Unit
}

private class MemoryModelCatalog(
    override val entries: List<CatalogEntry>,
) : ModelCatalog

private class FakePolishRuntime(
    private val result: LoadResult = LoadResult.Loaded,
) : PolishRuntime {
    val loads = mutableListOf<ModelFile>()
    var unloads: Int = 0

    override suspend fun load(file: ModelFile): LoadResult {
        loads += file
        return result
    }

    override suspend fun unload() {
        unloads += 1
    }
}
