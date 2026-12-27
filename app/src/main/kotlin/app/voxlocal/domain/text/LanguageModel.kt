package app.voxlocal.domain.text

import app.voxlocal.domain.engine.LoadResult
import app.voxlocal.domain.engine.ModelFile
import app.voxlocal.domain.model.ModelId

/** One resident language model. Loading it must not unload the speech model. */
interface PolishRuntime {
    suspend fun load(file: ModelFile): LoadResult

    suspend fun unload()
}

/**
 * A short completion of dictated text.
 * [cancel] is safe to call from another thread while [complete] is running.
 */
interface LanguageModel {
    fun isResident(): Boolean

    fun residentModelId(): ModelId?

    suspend fun complete(transcript: String): String

    fun cancel()
}
