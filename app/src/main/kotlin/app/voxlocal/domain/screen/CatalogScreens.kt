package app.voxlocal.domain.screen

import app.voxlocal.domain.model.ModelCatalog
import app.voxlocal.domain.model.ModelRole

/** Downloads and transcription stay off until those milestones exist. */
fun ModelCatalog.modelsScreenState(): ModelsScreenState = ModelsScreenState(
    speech = entries.filter { it.role == ModelRole.Speech }.map { entry ->
        SpeechCatalogRow(
            id = entry.id.value,
            displayName = entry.displayName,
            fixture = entry.isFixture,
        )
    },
    polishAvailable = entries.any { it.role == ModelRole.Polish },
    downloadsAvailable = false,
    transcriptionAvailable = false,
)

/** The detail page shows the one speech row. A chooser arrives with more than one real model. */
fun ModelCatalog.modelDetailState(): ModelDetailScreenState {
    val speech = entries.firstOrNull { it.role == ModelRole.Speech } ?: return ModelDetailScreenState.Empty
    return ModelDetailScreenState(
        hasModel = true,
        displayName = speech.displayName,
        fixture = speech.isFixture,
        sizeBytes = speech.sizeBytes,
        licenseName = speech.licenseName,
        language = speech.languages.joinToString(separator = ", "),
        minimumRamBytes = speech.minimumRamBytes,
        downloadsAvailable = false,
        transcriptionAvailable = false,
    )
}
