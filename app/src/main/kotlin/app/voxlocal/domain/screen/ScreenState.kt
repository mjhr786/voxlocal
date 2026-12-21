package app.voxlocal.domain.screen

/** The only phase this shell can show. Recording states arrive with the recorder. */
enum class HomePhase {
    Idle,
}

data class HomeScreenState(
    val phase: HomePhase,
    val activeModelName: String?,
    val deliveredText: String,
    val downloadsAvailable: Boolean,
    val transcriptionAvailable: Boolean,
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

data class ModelsScreenState(
    val speechModelCount: Int,
    val polishAvailable: Boolean,
    val downloadsAvailable: Boolean,
    val transcriptionAvailable: Boolean,
) {
    companion object {
        val Empty = ModelsScreenState(
            speechModelCount = 0,
            polishAvailable = false,
            downloadsAvailable = false,
            transcriptionAvailable = false,
        )
    }
}

data class ModelDetailScreenState(
    val hasModel: Boolean,
    val downloadsAvailable: Boolean,
    val transcriptionAvailable: Boolean,
) {
    companion object {
        val Empty = ModelDetailScreenState(
            hasModel = false,
            downloadsAvailable = false,
            transcriptionAvailable = false,
        )
    }
}

data class HistoryScreenState(
    val entryCount: Int,
) {
    val canDeleteAll: Boolean get() = entryCount > 0

    companion object {
        val Empty = HistoryScreenState(entryCount = 0)
    }
}
