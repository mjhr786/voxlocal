package app.voxlocal.domain.screen

import app.voxlocal.domain.model.CatalogEntry
import app.voxlocal.domain.model.DownloadJob
import app.voxlocal.domain.model.DownloadState
import app.voxlocal.domain.model.ModelCatalog
import app.voxlocal.domain.model.ModelRole

/** The models screen does not transcribe. A non-fixture speech row can be downloaded. */
fun ModelCatalog.modelsScreenState(jobs: List<DownloadJob> = emptyList()): ModelsScreenState {
    val byId = jobs.associateBy { it.modelId }
    return ModelsScreenState(
        speech = entries.filter { it.role == ModelRole.Speech }.map { entry ->
            rowOf(entry, byId[entry.id])
        },
        polish = entries.filter { it.role == ModelRole.Polish && !it.isFixture }.map { entry ->
            rowOf(entry, byId[entry.id])
        },
        polishAvailable = entries.any { it.role == ModelRole.Polish && !it.isFixture },
        downloadsAvailable = entries.any { it.role == ModelRole.Speech && !it.isFixture },
        transcriptionAvailable = false,
    )
}

/** Detail prefers the real speech file. A fixture-only catalog still shows the fixture. */
fun ModelCatalog.modelDetailState(jobs: List<DownloadJob> = emptyList()): ModelDetailScreenState {
    val speech = entries.firstOrNull { it.role == ModelRole.Speech && !it.isFixture }
        ?: entries.firstOrNull { it.role == ModelRole.Speech }
        ?: return ModelDetailScreenState.Empty
    val job = jobs.firstOrNull { it.modelId == speech.id }
    return ModelDetailScreenState(
        hasModel = true,
        displayName = speech.displayName,
        fixture = speech.isFixture,
        sizeBytes = speech.sizeBytes,
        licenseName = speech.licenseName,
        language = speech.languages.joinToString(separator = ", "),
        minimumRamBytes = speech.minimumRamBytes,
        downloadsAvailable = !speech.isFixture,
        transcriptionAvailable = false,
        modelId = speech.id.value,
        phase = if (speech.isFixture) ModelTransferPhase.Unavailable else phaseOf(job),
        bytesDownloaded = job?.bytesDownloaded ?: 0L,
    )
}

private fun rowOf(entry: CatalogEntry, job: DownloadJob?) = SpeechCatalogRow(
    id = entry.id.value,
    displayName = entry.displayName,
    fixture = entry.isFixture,
    phase = if (entry.isFixture) ModelTransferPhase.Unavailable else phaseOf(job),
    bytesDownloaded = job?.bytesDownloaded ?: 0L,
    sizeBytes = entry.sizeBytes,
)

private fun phaseOf(job: DownloadJob?): ModelTransferPhase = when (job?.state) {
    null, DownloadState.NotDownloaded -> ModelTransferPhase.NotDownloaded
    DownloadState.Queued -> ModelTransferPhase.Queued
    DownloadState.Downloading -> ModelTransferPhase.Downloading
    DownloadState.Paused -> ModelTransferPhase.Paused
    DownloadState.Verifying -> ModelTransferPhase.Verifying
    DownloadState.Downloaded -> ModelTransferPhase.Downloaded
    DownloadState.Active -> ModelTransferPhase.Active
    DownloadState.Failed -> ModelTransferPhase.Failed
}
