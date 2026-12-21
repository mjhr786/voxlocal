package app.voxlocal.domain.engine

import app.voxlocal.domain.model.ModelId

/**
 * The speech model stays resident across utterances.
 * This port does not load the polish model, and it has no one-shot file call.
 */
interface SpeechRecognitionEngine {
    val engineId: String

    val residentModelId: ModelId?

    /** Loaded native version, or null when the library did not load. */
    fun libraryVersion(): String?

    suspend fun load(file: ModelFile): LoadResult

    suspend fun unload()

    fun openSession(options: TranscribeOptions = TranscribeOptions()): SpeechSession
}

data class ModelFile(
    val modelId: ModelId,
    val absolutePath: String,
)

sealed interface LoadResult {
    data object Loaded : LoadResult

    data class Failed(val code: EngineError) : LoadResult
}

sealed interface TranscriptResult {
    data class Text(
        val text: String,
        val language: String?,
        val vadApplied: Boolean,
    ) : TranscriptResult

    data class Failure(val code: EngineError) : TranscriptResult
}

enum class EngineError {
    Unavailable,
    NotLoaded,
    Busy,
    InvalidAudio,
    Native,
    OutOfMemory,
    Cancelled,
}
