package app.voxlocal.engine

import app.voxlocal.domain.engine.EngineError
import app.voxlocal.domain.engine.LoadResult
import app.voxlocal.domain.engine.ModelFile
import app.voxlocal.domain.engine.PcmFrame
import app.voxlocal.domain.engine.SpeechRecognitionEngine
import app.voxlocal.domain.engine.SpeechSession
import app.voxlocal.domain.engine.TranscriptResult
import app.voxlocal.domain.engine.TranscribeOptions
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.model.ShippingEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** Test and fallback binding. It does not load a library and it does not open a socket. */
class UnavailableSpeechEngine : SpeechRecognitionEngine {
    override val engineId: String = ShippingEngine.ID

    override val residentModelId: ModelId? = null

    override fun libraryVersion(): String? = null

    override suspend fun load(file: ModelFile): LoadResult = LoadResult.Failed(EngineError.Unavailable)

    override suspend fun unload() = Unit

    override fun openSession(options: TranscribeOptions): SpeechSession = UnavailableSession
}

private object UnavailableSession : SpeechSession {
    override val partials: Flow<String> = emptyFlow()

    override suspend fun accept(frame: PcmFrame) = Unit

    override suspend fun finish(): TranscriptResult = TranscriptResult.Failure(EngineError.Unavailable)

    override fun cancel() = Unit
}
