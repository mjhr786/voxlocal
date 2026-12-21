package app.voxlocal.engine

import app.voxlocal.domain.engine.EngineError
import app.voxlocal.domain.engine.LoadResult
import app.voxlocal.domain.engine.ModelFile
import app.voxlocal.domain.engine.PcmFrame
import app.voxlocal.domain.engine.SpeechRecognitionEngine
import app.voxlocal.domain.engine.SpeechSession
import app.voxlocal.domain.engine.TranscriptResult
import app.voxlocal.domain.engine.TranscribeOptions
import app.voxlocal.domain.model.InferenceGate
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.model.ShippingEngine
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 16 kHz mono PCM16. The recorder resamples before finish. This engine does not. */
internal const val SPEECH_SAMPLE_RATE_HZ = 16_000

/**
 * One resident speech model. Native transcription runs on one background thread,
 * and only from [SpeechSession.finish]. Partials stay empty. Trim is ignored.
 * The native session is created with the model and kept until unload.
 */
class TranscribeCppEngine internal constructor(
    private val native: SpeechNative,
    private val dispatcher: CoroutineDispatcher,
) : SpeechRecognitionEngine, InferenceGate {
    constructor() : this(JniSpeechNative, speechDispatcher())

    override val engineId: String = ShippingEngine.ID

    @Volatile
    private var resident: ModelId? = null

    @Volatile
    private var handle: Long = 0

    private val gate = Mutex()

    override val residentModelId: ModelId?
        get() = resident

    override fun isIdle(): Boolean = !gate.isLocked

    override fun libraryVersion(): String? = try {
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
                return@withContext LoadResult.Failed(error.toEngineError())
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

    override fun openSession(options: TranscribeOptions): SpeechSession = BufferingSession(options)

    private suspend fun finishBuffer(
        pcm: ShortArray,
        trim: Boolean,
        cancelled: AtomicBoolean,
    ): TranscriptResult = withContext(dispatcher) {
        if (!gate.tryLock()) return@withContext TranscriptResult.Failure(EngineError.Busy)
        try {
            if (cancelled.get()) return@withContext TranscriptResult.Failure(EngineError.Cancelled)
            val current = handle
            if (current == 0L) return@withContext TranscriptResult.Failure(EngineError.NotLoaded)
            val result = try {
                native.transcribe(current, pcm, SPEECH_SAMPLE_RATE_HZ, trim)
            } catch (error: CancellationException) {
                throw error
            } catch (error: IllegalStateException) {
                return@withContext TranscriptResult.Failure(error.toEngineError())
            } catch (error: LinkageError) {
                return@withContext TranscriptResult.Failure(EngineError.Native)
            } catch (error: OutOfMemoryError) {
                return@withContext TranscriptResult.Failure(EngineError.OutOfMemory)
            } catch (error: Exception) {
                return@withContext TranscriptResult.Failure(EngineError.Native)
            }
            if (cancelled.get()) return@withContext TranscriptResult.Failure(EngineError.Cancelled)
            TranscriptResult.Text(
                text = result.getOrNull(0).orEmpty(),
                language = result.getOrNull(1)?.takeIf { it.isNotEmpty() },
                vadApplied = false,
            )
        } finally {
            gate.unlock()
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
            // The pointer is already dropped. The next load starts clean.
        } catch (error: Exception) {
            // Same as a linkage failure: do not keep a handle we no longer own.
        }
    }

    private inner class BufferingSession(
        options: TranscribeOptions,
    ) : SpeechSession {
        @Suppress("unused")
        private val dictionaryHint: String? = options.hint

        private val trim = options.trimNonSpeech
        private val cancelled = AtomicBoolean(false)
        private val chunks = ArrayList<ShortArray>()
        private var sampleRate = 0
        private var invalidRate = false

        override val partials: Flow<String> = emptyFlow()

        override suspend fun accept(frame: PcmFrame) {
            if (cancelled.get() || frame.samples.isEmpty()) return
            synchronized(chunks) {
                if (sampleRate == 0) {
                    sampleRate = frame.sampleRateHz
                } else if (sampleRate != frame.sampleRateHz) {
                    invalidRate = true
                }
                chunks += frame.samples.copyOf()
            }
        }

        override fun cancel() {
            if (!cancelled.compareAndSet(false, true)) return
            native.cancel(handle)
        }

        override suspend fun finish(): TranscriptResult {
            if (cancelled.get()) return TranscriptResult.Failure(EngineError.Cancelled)
            val pcm: ShortArray
            val rate: Int
            val badRate: Boolean
            synchronized(chunks) {
                rate = sampleRate
                badRate = invalidRate
                var count = 0
                for (chunk in chunks) count += chunk.size
                val assembled = ShortArray(count)
                var at = 0
                for (chunk in chunks) {
                    chunk.copyInto(assembled, at)
                    at += chunk.size
                }
                pcm = assembled
            }
            if (cancelled.get()) return TranscriptResult.Failure(EngineError.Cancelled)
            if (badRate || pcm.isEmpty() || rate != SPEECH_SAMPLE_RATE_HZ) {
                return TranscriptResult.Failure(EngineError.InvalidAudio)
            }
            return finishBuffer(pcm, trim, cancelled)
        }
    }
}

private fun speechDispatcher(): CoroutineDispatcher =
    Executors.newSingleThreadExecutor { runnable ->
        Thread({
            try {
                // The native workers are created from this thread and inherit its priority.
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO)
            } catch (_: RuntimeException) {
                // A host without a real Android process keeps the default priority.
            }
            runnable.run()
        }, "voxlocal-speech").apply { isDaemon = true }
    }.asCoroutineDispatcher()

private fun IllegalStateException.toEngineError(): EngineError = when (message) {
    "OutOfMemory" -> EngineError.OutOfMemory
    "Cancelled" -> EngineError.Cancelled
    "InvalidAudio" -> EngineError.InvalidAudio
    else -> EngineError.Native
}
