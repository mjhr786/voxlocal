package app.voxlocal.engine

import app.voxlocal.domain.engine.EngineError
import app.voxlocal.domain.engine.LoadResult
import app.voxlocal.domain.engine.ModelFile
import app.voxlocal.domain.model.ModelId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LlamaCppModelTest {
    @Test
    fun theSameIdDoesNotLoadAgain() = runBlocking {
        val native = FakePolishNative()
        val model = LlamaCppModel(native, Dispatchers.Unconfined)
        val file = ModelFile(ModelId("qwen"), "/data/qwen.gguf")
        assertEquals(LoadResult.Loaded, model.load(file))
        assertEquals(LoadResult.Loaded, model.load(file))
        assertEquals(1, native.loads)
        assertEquals(0, native.unloads)
        assertTrue(model.isResident())
        assertEquals(file.modelId, model.residentModelId())
    }

    @Test
    fun aDifferentIdUnloadsFirst() = runBlocking {
        val native = FakePolishNative()
        val model = LlamaCppModel(native, Dispatchers.Unconfined)
        model.load(ModelFile(ModelId("one"), "/one.gguf"))
        model.load(ModelFile(ModelId("two"), "/two.gguf"))
        assertEquals(2, native.loads)
        assertEquals(1, native.unloads)
        assertEquals(ModelId("two"), model.residentModelId())
    }

    @Test
    fun loadWhileTheGateIsHeldIsBusy() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val native = FakePolishNative(onLoad = {
            entered.countDown()
            assertTrue(release.await(2, TimeUnit.SECONDS))
            4L
        })
        val model = LlamaCppModel(native, Dispatchers.Unconfined)
        val worker = Thread {
            runBlocking { model.load(ModelFile(ModelId("one"), "/one.gguf")) }
        }
        worker.start()
        assertTrue(entered.await(2, TimeUnit.SECONDS))
        val second = runBlocking { model.load(ModelFile(ModelId("two"), "/two.gguf")) }
        assertEquals(LoadResult.Failed(EngineError.Busy), second)
        release.countDown()
        worker.join(2_000)
        assertFalse(worker.isAlive)
    }

    @Test
    fun aLongTranscriptDoesNotReachNative() = runBlocking {
        val native = FakePolishNative()
        val model = LlamaCppModel(native, Dispatchers.Unconfined)
        model.load(ModelFile(ModelId("qwen"), "/qwen.gguf"))
        assertEquals("", model.complete("a".repeat(POLISH_MAX_TRANSCRIPT_CHARS + 1)))
        assertEquals(0, native.completes)
        assertTrue(model.isResident())
    }

    @Test
    fun anOutOfMemoryCompletionUnloadsOnlyThisModel() = runBlocking {
        val native = FakePolishNative(completeError = IllegalStateException("OutOfMemory"))
        val model = LlamaCppModel(native, Dispatchers.Unconfined)
        model.load(ModelFile(ModelId("qwen"), "/qwen.gguf"))
        assertEquals("", model.complete("hello"))
        assertFalse(model.isResident())
        assertEquals(1, native.unloads)
    }

    @Test
    fun cancelSetsTheNativeFlagWithoutUnloading() = runBlocking {
        val native = FakePolishNative()
        val model = LlamaCppModel(native, Dispatchers.Unconfined)
        model.load(ModelFile(ModelId("qwen"), "/qwen.gguf"))
        model.cancel()
        assertEquals(1, native.cancels)
        assertEquals(0, native.unloads)
        assertTrue(model.isResident())
    }
}

private class FakePolishNative(
    private val onLoad: () -> Long = { 11L },
    private val completeError: Throwable? = null,
) : PolishNative {
    var loads: Int = 0
    var unloads: Int = 0
    var completes: Int = 0
    var cancels: Int = 0

    override fun version(): String = "1.2.0"

    override fun load(path: String): Long {
        loads += 1
        return onLoad()
    }

    override fun complete(handle: Long, transcript: String): String {
        completes += 1
        completeError?.let { throw it }
        return transcript
    }

    override fun unload(handle: Long) {
        unloads += 1
    }

    override fun cancel(handle: Long) {
        cancels += 1
    }
}
