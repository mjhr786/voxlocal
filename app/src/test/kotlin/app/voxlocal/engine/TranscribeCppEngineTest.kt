package app.voxlocal.engine

import app.voxlocal.domain.engine.EngineError
import app.voxlocal.domain.engine.LoadResult
import app.voxlocal.domain.engine.ModelFile
import app.voxlocal.domain.engine.PcmFrame
import app.voxlocal.domain.engine.TranscriptResult
import app.voxlocal.domain.engine.TranscribeOptions
import app.voxlocal.domain.model.ModelId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscribeCppEngineTest {
    private val native = FakeSpeechNative()
    private val dispatcher = Executors.newFixedThreadPool(2) { runnable ->
        Thread(runnable, "voxlocal-speech-test").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    private val engine = TranscribeCppEngine(native, dispatcher)

    @After
    fun tearDown() {
        dispatcher.close()
    }

    @Test
    fun finishSendsTheConcatenatedFramesOnce() = runBlocking {
        load()
        val session = engine.openSession()
        val first = shortArrayOf(1, 2)
        session.accept(PcmFrame(SPEECH_SAMPLE_RATE_HZ, first))
        first[0] = 9
        session.accept(PcmFrame(SPEECH_SAMPLE_RATE_HZ, shortArrayOf(3)))
        val values = mutableListOf<String>()
        session.partials.collect { values += it }

        val result = session.finish()

        assertTrue(values.isEmpty())
        assertEquals(TranscriptResult.Text("hello", "en", vadApplied = false), result)
        assertEquals(1, native.transcribeCalls)
        assertEquals(SPEECH_SAMPLE_RATE_HZ, native.lastRate)
        assertEquals(false, native.lastTrim)
        assertArrayEquals(shortArrayOf(1, 2, 3), native.lastPcm!!)
    }

    @Test
    fun cancelBeforeFinishDoesNotTranscribe() = runBlocking {
        load()
        val session = engine.openSession()
        session.accept(PcmFrame(SPEECH_SAMPLE_RATE_HZ, shortArrayOf(1)))
        session.cancel()

        assertEquals(TranscriptResult.Failure(EngineError.Cancelled), session.finish())
        assertEquals(0, native.transcribeCalls)
        assertEquals(1, native.cancelCalls)
    }

    @Test
    fun cancelDuringNativeDiscardsTheText() = runBlocking {
        load()
        val session = engine.openSession()
        session.accept(PcmFrame(SPEECH_SAMPLE_RATE_HZ, shortArrayOf(1)))
        native.onTranscribe = { session.cancel() }

        assertEquals(TranscriptResult.Failure(EngineError.Cancelled), session.finish())
        assertEquals(1, native.transcribeCalls)
    }

    @Test
    fun emptyAudioAndAWrongRateDoNotTranscribe() = runBlocking {
        load()
        val empty = engine.openSession()
        empty.accept(PcmFrame(SPEECH_SAMPLE_RATE_HZ, shortArrayOf()))
        assertEquals(TranscriptResult.Failure(EngineError.InvalidAudio), empty.finish())

        val otherRate = engine.openSession()
        otherRate.accept(PcmFrame(48_000, shortArrayOf(1, 2)))
        assertEquals(TranscriptResult.Failure(EngineError.InvalidAudio), otherRate.finish())

        val mixed = engine.openSession()
        mixed.accept(PcmFrame(SPEECH_SAMPLE_RATE_HZ, shortArrayOf(1)))
        mixed.accept(PcmFrame(48_000, shortArrayOf(2)))
        assertEquals(TranscriptResult.Failure(EngineError.InvalidAudio), mixed.finish())
        assertEquals(0, native.transcribeCalls)
    }

    @Test
    fun hintIsNotPassedToNative() = runBlocking {
        load()
        val session = engine.openSession(TranscribeOptions(hint = "dictionary", trimNonSpeech = true))
        session.accept(PcmFrame(SPEECH_SAMPLE_RATE_HZ, shortArrayOf(4)))

        session.finish()

        assertEquals(true, native.lastTrim)
        assertEquals(1, native.transcribeCalls)
        assertFalse(native.loadPaths.any { it.contains("dictionary") })
    }

    @Test
    fun loadSameIdDoesNotCallNativeAgain() = runBlocking {
        val file = ModelFile(ModelId("speech"), "/models/speech.gguf")
        assertEquals(LoadResult.Loaded, engine.load(file))
        assertEquals(LoadResult.Loaded, engine.load(file))
        assertEquals(1, native.loadCalls)
        assertEquals(0, native.unloadCalls)
        assertEquals(ModelId("speech"), engine.residentModelId)
    }

    @Test
    fun loadOfADifferentIdUnloadsFirst() = runBlocking {
        native.nextHandle = 4
        assertEquals(LoadResult.Loaded, engine.load(ModelFile(ModelId("one"), "/models/one.gguf")))
        native.nextHandle = 5
        assertEquals(LoadResult.Loaded, engine.load(ModelFile(ModelId("two"), "/models/two.gguf")))
        assertEquals(1, native.unloadCalls)
        assertEquals(listOf("/models/one.gguf", "/models/two.gguf"), native.loadPaths)
        assertEquals(ModelId("two"), engine.residentModelId)
    }

    @Test
    fun zeroHandleIsNativeFailure() = runBlocking {
        native.nextHandle = 0
        assertEquals(
            LoadResult.Failed(EngineError.Native),
            engine.load(ModelFile(ModelId("speech"), "/models/speech.gguf")),
        )
        assertNull(engine.residentModelId)
    }

    @Test
    fun finishWithoutAModelIsNotLoaded() = runBlocking {
        val session = engine.openSession()
        session.accept(PcmFrame(SPEECH_SAMPLE_RATE_HZ, shortArrayOf(1)))
        assertEquals(TranscriptResult.Failure(EngineError.NotLoaded), session.finish())
        assertEquals(0, native.transcribeCalls)
    }

    @Test
    fun nativeFailuresMapToEngineErrors() = runBlocking {
        load()
        native.transcribeError = IllegalStateException("OutOfMemory")
        assertEquals(failure(EngineError.OutOfMemory), finishOne())

        native.transcribeError = IllegalStateException("Cancelled")
        assertEquals(failure(EngineError.Cancelled), finishOne())

        native.transcribeError = IllegalStateException("InvalidAudio")
        assertEquals(failure(EngineError.InvalidAudio), finishOne())

        native.transcribeError = IllegalStateException("broken")
        assertEquals(failure(EngineError.Native), finishOne())

        native.transcribeError = LinkageError("missing")
        assertEquals(failure(EngineError.Native), finishOne())
    }

    @Test
    fun emptyNativeTextIsStillText() = runBlocking {
        load()
        native.transcribeResult = arrayOf("", "")
        assertEquals(TranscriptResult.Text("", null, vadApplied = false), finishOne())

        native.transcribeResult = arrayOf("", "en")
        assertEquals(TranscriptResult.Text("", "en", vadApplied = false), finishOne())
    }

    @Test
    fun aSecondFinishWhileNativeIsRunningIsBusy() = runBlocking {
        load()
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        native.onTranscribe = {
            started.countDown()
            assertTrue(release.await(10, TimeUnit.SECONDS))
        }
        val first = engine.openSession()
        val second = engine.openSession()
        first.accept(PcmFrame(SPEECH_SAMPLE_RATE_HZ, shortArrayOf(1)))
        second.accept(PcmFrame(SPEECH_SAMPLE_RATE_HZ, shortArrayOf(2)))
        try {
            val running = async(Dispatchers.IO) { first.finish() }
            assertTrue(started.await(10, TimeUnit.SECONDS))
            assertFalse(engine.isIdle())
            val busyFinish = async(Dispatchers.IO) { second.finish() }
            assertEquals(failure(EngineError.Busy), withTimeout(10_000) { busyFinish.await() })
            val busyLoad = async(Dispatchers.IO) {
                engine.load(ModelFile(ModelId("other"), "/models/other.gguf"))
            }
            assertEquals(LoadResult.Failed(EngineError.Busy), withTimeout(10_000) { busyLoad.await() })
            release.countDown()
            assertEquals(TranscriptResult.Text("hello", "en", vadApplied = false), withTimeout(10_000) { running.await() })
            assertTrue(engine.isIdle())
            assertEquals(1, native.transcribeCalls)
        } finally {
            release.countDown()
        }
    }

    @Test
    fun libraryVersionDropsAnEmptyStringAndALinkageError() {
        assertEquals("0.6.0", engine.libraryVersion())
        native.versionText = ""
        assertNull(engine.libraryVersion())
        native.versionText = "0.6.0"
        native.versionError = LinkageError("unloaded")
        assertNull(engine.libraryVersion())
    }

    private suspend fun load() {
        assertEquals(LoadResult.Loaded, engine.load(ModelFile(ModelId("speech"), "/models/speech.gguf")))
    }

    private suspend fun finishOne(): TranscriptResult {
        val session = engine.openSession()
        session.accept(PcmFrame(SPEECH_SAMPLE_RATE_HZ, shortArrayOf(1)))
        return session.finish()
    }

    private fun failure(code: EngineError) = TranscriptResult.Failure(code)
}

private class FakeSpeechNative : SpeechNative {
    var versionText: String = "0.6.0"
    var versionError: Throwable? = null
    var nextHandle: Long = 4
    var transcribeError: Throwable? = null
    var transcribeResult: Array<String> = arrayOf("hello", "en")
    var onTranscribe: (() -> Unit)? = null
    var loadCalls: Int = 0
    var transcribeCalls: Int = 0
    var unloadCalls: Int = 0
    var cancelCalls: Int = 0
    val loadPaths = mutableListOf<String>()
    var lastPcm: ShortArray? = null
    var lastRate: Int = 0
    var lastTrim: Boolean? = null

    override fun version(): String {
        versionError?.let { throw it }
        return versionText
    }

    override fun load(path: String): Long {
        loadCalls += 1
        loadPaths += path
        return nextHandle
    }

    override fun transcribe(handle: Long, pcm: ShortArray, sampleRate: Int, trim: Boolean): Array<String> {
        transcribeCalls += 1
        lastPcm = pcm.copyOf()
        lastRate = sampleRate
        lastTrim = trim
        onTranscribe?.invoke()
        transcribeError?.let { throw it }
        return transcribeResult
    }

    override fun unload(handle: Long) {
        unloadCalls += 1
    }

    override fun cancel(handle: Long) {
        cancelCalls += 1
    }
}
