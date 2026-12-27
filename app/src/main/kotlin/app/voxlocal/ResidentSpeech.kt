package app.voxlocal

import app.voxlocal.domain.download.CommandResult
import app.voxlocal.domain.download.DownloadCoordinator
import app.voxlocal.domain.download.ModelJobStore
import app.voxlocal.domain.engine.EngineError
import app.voxlocal.domain.engine.LoadResult
import app.voxlocal.domain.engine.ModelFile
import app.voxlocal.domain.engine.SpeechRecognitionEngine
import app.voxlocal.domain.model.DownloadState
import app.voxlocal.domain.model.ModelCatalog
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.model.ModelRole
import app.voxlocal.domain.text.PolishRuntime

/**
 * Loads the one verified active speech file after Room repair, activation, deactivation, or delete.
 * DataStore is not read. A stop tap does not come through here.
 */
class SpeechResidency(
    private val jobs: ModelJobStore,
    private val catalog: ModelCatalog,
    private val absoluteFinal: (ModelId) -> String?,
    private val engine: SpeechRecognitionEngine,
) {
    suspend fun sync(): LoadResult? {
        val active = jobs.all().filter { job ->
            if (job.state != DownloadState.Active) return@filter false
            val entry = catalog.find(job.modelId) ?: return@filter false
            entry.role == ModelRole.Speech && !entry.isFixture
        }
        if (active.size != 1) {
            engine.unload()
            return null
        }
        val modelId = active[0].modelId
        val path = absoluteFinal(modelId)
        if (path == null) {
            engine.unload()
            return LoadResult.Failed(EngineError.NotLoaded)
        }
        return engine.load(ModelFile(modelId, path))
    }
}

/**
 * Loads the one verified active language-model file.
 * A failure unloads only that model. Speech residency is a separate call.
 */
class PolishResidency(
    private val jobs: ModelJobStore,
    private val catalog: ModelCatalog,
    private val absoluteFinal: (ModelId) -> String?,
    private val runtime: PolishRuntime,
) {
    suspend fun sync(): LoadResult? {
        val active = jobs.all().filter { job ->
            if (job.state != DownloadState.Active) return@filter false
            val entry = catalog.find(job.modelId) ?: return@filter false
            entry.role == ModelRole.Polish && !entry.isFixture
        }
        if (active.size != 1) {
            runtime.unload()
            return null
        }
        val modelId = active[0].modelId
        val path = absoluteFinal(modelId)
        if (path == null) {
            runtime.unload()
            return LoadResult.Failed(EngineError.NotLoaded)
        }
        return runtime.load(ModelFile(modelId, path))
    }
}

/** Room stays the authority. Speech is synced before polish, and polish never unloads speech. */
class ResidentDownloadCoordinator(
    private val inner: DownloadCoordinator,
    private val residency: SpeechResidency,
    private val polish: PolishResidency,
) : DownloadCoordinator by inner {
    override suspend fun activate(modelId: ModelId): CommandResult {
        val result = inner.activate(modelId)
        if (result is CommandResult.Applied) syncBoth()
        return result
    }

    override suspend fun deactivate(modelId: ModelId): CommandResult {
        val result = inner.deactivate(modelId)
        if (result is CommandResult.Applied) syncBoth()
        return result
    }

    override suspend fun delete(modelId: ModelId): CommandResult {
        val result = inner.delete(modelId)
        if (result is CommandResult.Applied) syncBoth()
        return result
    }

    override suspend fun reconcileOnStartup() {
        inner.reconcileOnStartup()
        syncBoth()
    }

    private suspend fun syncBoth() {
        log(residency.sync(), polish = false)
        log(polish.sync(), polish = true)
    }

    private fun log(result: LoadResult?, polish: Boolean) {
        when (result) {
            null -> Unit
            LoadResult.Loaded -> AppLog.event(
                LogCode.EngineLoaded,
                mapOf("state" to if (polish) "PolishLoaded" else "Loaded"),
            )
            is LoadResult.Failed -> AppLog.event(
                LogCode.EngineLoadFailed,
                mapOf("state" to result.code.name),
            )
        }
    }
}
