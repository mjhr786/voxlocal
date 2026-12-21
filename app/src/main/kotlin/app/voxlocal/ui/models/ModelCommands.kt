package app.voxlocal.ui.models

import app.voxlocal.domain.download.CommandResult
import app.voxlocal.domain.download.DownloadCoordinator
import app.voxlocal.domain.download.TransferSignal
import app.voxlocal.domain.model.ModelId
import kotlinx.coroutines.CancellationException

/** Catalog commands for one model id. A missing coordinator ignores the tap. */
class ModelCommands(
    private val models: DownloadCoordinator? = null,
    private val watch: suspend (ModelId) -> Unit = {},
    private val signal: (ModelId, TransferSignal) -> Unit = { _, _ -> },
) {
    suspend fun download(id: String) {
        val modelId = ModelId(id)
        val coordinator = models ?: return
        if (coordinator.resume(modelId) !is CommandResult.Applied) return
        try {
            watch(modelId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The row stays queued. Cancel is still available.
        }
    }

    fun pause(id: String) {
        signal(ModelId(id), TransferSignal.Pause)
    }

    fun cancel(id: String) {
        signal(ModelId(id), TransferSignal.Cancel)
    }

    suspend fun activate(id: String) {
        models?.activate(ModelId(id))
    }

    suspend fun delete(id: String) {
        models?.delete(ModelId(id))
    }
}
