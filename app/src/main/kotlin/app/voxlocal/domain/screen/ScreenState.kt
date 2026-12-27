package app.voxlocal.domain.screen

import app.voxlocal.domain.session.CloseReason
import app.voxlocal.domain.session.FailReason

enum class HomePhase {
    Idle,
    Starting,
    Recording,
    Stopping,
    Transcribing,
    Polishing,
    Persisting,
    Inserting,
    Completed,
    Cancelled,
    Failed,
}

data class HomeScreenState(
    val phase: HomePhase,
    val activeModelName: String?,
    val deliveredText: String,
    val downloadsAvailable: Boolean,
    val transcriptionAvailable: Boolean,
    val remainingSeconds: Int? = null,
    val failure: FailReason? = null,
    val closeReason: CloseReason? = null,
) {
    companion object {
        val Unavailable = HomeScreenState(
            phase = HomePhase.Idle,
            activeModelName = null,
            deliveredText = "",
            downloadsAvailable = false,
            transcriptionAvailable = false,
        )
    }
}

data class SpeechCatalogRow(
    val id: String,
    val displayName: String,
    val fixture: Boolean,
    val phase: ModelTransferPhase = ModelTransferPhase.Unavailable,
    val bytesDownloaded: Long = 0L,
    val sizeBytes: Long = 0L,
)

enum class ModelTransferPhase {
    Unavailable,
    NotDownloaded,
    Queued,
    Downloading,
    Paused,
    Verifying,
    Downloaded,
    Active,
    Failed,
}

data class ModelsScreenState(
    val speech: List<SpeechCatalogRow>,
    val polish: List<SpeechCatalogRow> = emptyList(),
    val polishAvailable: Boolean,
    val downloadsAvailable: Boolean,
    val transcriptionAvailable: Boolean,
) {
    companion object {
        val Empty = ModelsScreenState(
            speech = emptyList(),
            polish = emptyList(),
            polishAvailable = false,
            downloadsAvailable = false,
            transcriptionAvailable = false,
        )
    }
}

data class ModelDetailScreenState(
    val hasModel: Boolean,
    val displayName: String?,
    val fixture: Boolean,
    val sizeBytes: Long?,
    val licenseName: String?,
    val language: String?,
    val minimumRamBytes: Long?,
    val downloadsAvailable: Boolean,
    val transcriptionAvailable: Boolean,
    val modelId: String? = null,
    val phase: ModelTransferPhase = ModelTransferPhase.Unavailable,
    val bytesDownloaded: Long = 0L,
) {
    companion object {
        val Empty = ModelDetailScreenState(
            hasModel = false,
            displayName = null,
            fixture = false,
            sizeBytes = null,
            licenseName = null,
            language = null,
            minimumRamBytes = null,
            downloadsAvailable = false,
            transcriptionAvailable = false,
        )
    }
}

data class HistoryListItem(
    val id: String,
    val deliveredText: String,
)

data class HistoryScreenState(
    val entryCount: Int,
    val entries: List<HistoryListItem> = emptyList(),
) {
    val canDeleteAll: Boolean get() = entryCount > 0

    companion object {
        val Empty = HistoryScreenState(entryCount = 0)
    }
}
