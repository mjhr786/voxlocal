package app.voxlocal.engine

import app.voxlocal.domain.engine.EngineError
import app.voxlocal.domain.engine.LoadResult
import app.voxlocal.domain.engine.ModelFile
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.text.LanguageModel
import app.voxlocal.domain.text.PolishRuntime
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Transcripts longer than this never reach the native prompt. */
internal const val POLISH_MAX_TRANSCRIPT_CHARS = 4_000

/**
 * One resident language model. Load and complete share one lock.
 * [cancel] only sets the native abort flag, so a deadline can stop a running completion.
 * This class does not unload the speech model.
 */
class LlamaCppModel internal constructor(
    private val native: PolishNative,
    private val dispatcher: CoroutineDispatcher,
) : PolishRuntime, LanguageModel {
    constructor() : this(JniPolishNative, polishDispatcher())

    @Volatile
    private var resident: ModelId? = null

    @Volatile
    private var handle: Long = 0

    private val gate = Mutex()

    override fun isResident(): Boolean = resident != null && handle != 0L

    override fun residentModelId(): ModelId? = resident

    fun libraryVersion(): String? = try {
        native.version().ifEmpty { null }
    } catch (error: LinkageError) {
        null
    } catch (error: Exception) {
        null
    }

    override suspend fun load(file: ModelFile): LoadResult = withContext(dispatcher) {
        if (!gate.tryLock()) return@withContext LoadResult.Failed(EngineError.Busy)
        try {
            if (resident == file.modelId && handle != 0L) return@withContext LoadResult.Loaded
            releaseLocked()
            val loaded = try {
                native.load(file.absolutePath)
            } catch (error: CancellationException) {
                throw error
            } catch (error: IllegalStateException) {
                return@withContext LoadResult.Failed(error.toPolishError())
            } catch (error: LinkageError) {
                return@withContext LoadResult.Failed(EngineError.Native)
            } catch (error: OutOfMemoryError) {
                return@withContext LoadResult.Failed(EngineError.OutOfMemory)
            } catch (error: Exception) {
                return@withContext LoadResult.Failed(EngineError.Native)
            }
            if (loaded == 0L) return@withContext LoadResult.Failed(EngineError.Native)
            handle = loaded
            resident = file.modelId
            LoadResult.Loaded
        } finally {
            gate.unlock()
        }
    }

    override suspend fun unload() {
        withContext(dispatcher) {
            gate.withLock {
                releaseLocked()
            }
        }
    }

    override suspend fun complete(transcript: String): String = withContext(dispatcher) {
        if (transcript.length > POLISH_MAX_TRANSCRIPT_CHARS) return@withContext ""
        if (!gate.tryLock()) return@withContext ""
        try {
            val current = handle
            if (current == 0L) return@withContext ""
            try {
                native.complete(current, transcript)
            } catch (error: CancellationException) {
                throw error
            } catch (error: IllegalStateException) {
                if (error.message == "OutOfMemory") releaseLocked()
                ""
            } catch (error: LinkageError) {
                ""
            } catch (error: OutOfMemoryError) {
                releaseLocked()
                ""
            } catch (error: Exception) {
                ""
            }
        } finally {
            gate.unlock()
        }
    }

    override fun cancel() {
        val current = handle
        if (current == 0L) return
        try {
            native.cancel(current)
        } catch (error: LinkageError) {
            // The library is already gone. The next load starts clean.
        } catch (error: Exception) {
            // A stale handle is ignored by the native lifetime check.
        }
    }

    private fun releaseLocked() {
        val current = handle
        handle = 0
        resident = null
        if (current == 0L) return
        try {
            native.unload(current)
        } catch (error: CancellationException) {
            throw error
        } catch (error: LinkageError) {
            // The pointer is already dropped.
        } catch (error: Exception) {
            // Same as a linkage failure: do not keep a handle we no longer own.
        }
    }
}

private fun polishDispatcher(): CoroutineDispatcher =
    Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "voxlocal-polish").apply { isDaemon = true }
    }.asCoroutineDispatcher()

private fun IllegalStateException.toPolishError(): EngineError = when (message) {
    "OutOfMemory" -> EngineError.OutOfMemory
    "Cancelled" -> EngineError.Cancelled
    else -> EngineError.Native
}
