package app.voxlocal.domain.download

import app.voxlocal.domain.model.DownloadError
import app.voxlocal.domain.model.DownloadJob
import app.voxlocal.domain.model.ModelId
import kotlinx.coroutines.flow.Flow

sealed interface CommandResult {
    data object Applied : CommandResult
    data class Rejected(val error: DownloadError) : CommandResult
}

/** Asks for an unattended resume. The catalog binding does not open a socket. */
fun interface UnattendedResume {
    fun schedule(modelId: ModelId)
}

/**
 * Catalog commands. Room is the authority for the active model.
 * The cache write follows the Room commit and is repaired on the next start.
 */
interface DownloadCoordinator {
    /** Display name of the verified active speech row, after repair. Absent until then. */
    val activeDisplayName: Flow<String?>

    suspend fun enqueue(modelId: ModelId): CommandResult

    suspend fun activate(modelId: ModelId): CommandResult

    suspend fun deactivate(modelId: ModelId): CommandResult

    suspend fun delete(modelId: ModelId): CommandResult

    suspend fun pause(modelId: ModelId): CommandResult

    /** Moves a paused or failed row back to queued. It does not open a socket. */
    suspend fun resume(modelId: ModelId): CommandResult

    suspend fun cancel(modelId: ModelId): CommandResult

    suspend fun reconcileOnStartup()
}

interface ModelJobStore {
    suspend fun all(): List<DownloadJob>

    fun observe(): Flow<List<DownloadJob>>

    suspend fun saveAll(jobs: List<DownloadJob>)
}
