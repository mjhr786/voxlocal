package app.voxlocal

import app.voxlocal.domain.download.CommandResult
import app.voxlocal.domain.download.DownloadCoordinator
import app.voxlocal.domain.model.DownloadError
import app.voxlocal.domain.model.ModelId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Screen tests have no database. Production uses [AppGraph.from]. */
object IdleDownloadCoordinator : DownloadCoordinator {
    override val activeDisplayName: Flow<String?> = flowOf(null)

    override suspend fun enqueue(modelId: ModelId): CommandResult = rejected()

    override suspend fun activate(modelId: ModelId): CommandResult = rejected()

    override suspend fun deactivate(modelId: ModelId): CommandResult = rejected()

    override suspend fun delete(modelId: ModelId): CommandResult = rejected()

    override suspend fun pause(modelId: ModelId): CommandResult = rejected()

    override suspend fun resume(modelId: ModelId): CommandResult = rejected()

    override suspend fun cancel(modelId: ModelId): CommandResult = rejected()

    override suspend fun reconcileOnStartup() = Unit

    private fun rejected() = CommandResult.Rejected(DownloadError.Unknown)
}
