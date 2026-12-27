package app.voxlocal.domain.text

import app.voxlocal.FakeSettingsRepository
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.session.POLISH_DEADLINE_MS
import app.voxlocal.domain.session.STOP_TO_TEXT_BUDGET_MS
import app.voxlocal.domain.settings.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class OnDeviceLlmPolishTest {
    @Test
    fun speechThatAlreadyUsedTheBudgetSkipsTheLanguageModel() = runTest {
        val model = ScriptedModel()
        val polish = polish(model)
        val result = polish.polish("hello there", STOP_TO_TEXT_BUDGET_MS)
        assertEquals(0, model.calls)
        assertEquals(PolishMode.Deterministic, result.mode)
        assertNull(result.modelId)
        assertTrue(result.deliveredText.isNotBlank())
    }

    @Test
    fun aModelThatIsNotResidentIsSkipped() = runTest {
        val model = ScriptedModel(resident = false)
        val result = polish(model).polish("hello there", 10)
        assertEquals(0, model.calls)
        assertEquals(PolishMode.Deterministic, result.mode)
    }

    @Test
    fun anAcceptedCleanupKeepsTheModelIdAndOneTrailingSpace() = runTest {
        val model = ScriptedModel(text = "Hello there.")
        val result = polish(model, trailing = true).polish("um hello there", 10)
        assertEquals(1, model.calls)
        assertEquals(PolishMode.OnDeviceLlm, result.mode)
        assertEquals(ModelId("qwen2.5-0.5b-instruct"), result.modelId)
        assertEquals("Hello there. ", result.deliveredText)
    }

    @Test
    fun anEmptyOrRejectedReplyFallsBack() = runTest {
        val empty = ScriptedModel(text = "  ")
        assertEquals(PolishMode.Deterministic, polish(empty).polish("hello", 10).mode)
        val marker = ScriptedModel(text = "hello tool_call now")
        assertEquals(PolishMode.Deterministic, polish(marker).polish("hello", 10).mode)
        val long = ScriptedModel(text = "x".repeat(400))
        assertEquals(PolishMode.Deterministic, polish(long).polish("hi", 10).mode)
    }

    @Test
    fun aThrowFallsBack() = runTest {
        val model = ScriptedModel(error = IllegalStateException("native"))
        val result = polish(model).polish("hello", 10)
        assertEquals(PolishMode.Deterministic, result.mode)
        assertNull(result.modelId)
    }

    @Test
    fun aLateSuccessPastTheHangCapIsDiscarded() = runTest {
        val clock = ManualClock()
        val model = ScriptedModel(text = "Hello.", clock = clock, advanceMs = POLISH_DEADLINE_MS)
        val result = polish(model, clock).polish("hello", 10)
        assertEquals(PolishMode.Deterministic, result.mode)
        assertTrue(result.durationMs >= POLISH_DEADLINE_MS)
    }

    @Test
    fun theHangCapCancelsACompletionThatDoesNotReturn() = runTest {
        val clock = ManualClock()
        val model = HoldingModel(clock)
        val result = polish(model, clock).polish("hello", 10)
        assertEquals(1, model.cancels)
        assertEquals(PolishMode.Deterministic, result.mode)
    }

    @Test
    fun cancellationIsRethrown() = runTest {
        val model = ScriptedModel(error = CancellationException("stop"))
        try {
            polish(model).polish("hello", 10)
            fail("expected cancellation")
        } catch (error: CancellationException) {
            assertEquals("stop", error.message)
        }
    }

    @Test
    fun acceptPolishRejectsABlankMarkerOrAMuchLongerReply() {
        assertEquals("Hello.", acceptPolish("um hello", "  Hello. "))
        assertNull(acceptPolish("hello", " "))
        assertNull(acceptPolish("hello", "see <|end|>"))
        assertNull(acceptPolish("hi", "x".repeat(400)))
        assertEquals("Hello.\n- one", acceptPolish("hello", "Hello.\n- one"))
        assertEquals("Hello. ", applyTrailingSpace("Hello.", true))
        assertEquals("Hello. ", applyTrailingSpace("Hello. ", true))
        assertEquals("Hello.", applyTrailingSpace("Hello.", false))
    }

    private fun polish(
        model: LanguageModel,
        clock: ManualClock = ManualClock(),
        trailing: Boolean = false,
    ): OnDeviceLlmPolish {
        val settings = FakeSettingsRepository(Settings.Default.copy(trailingSpace = trailing))
        return OnDeviceLlmPolish(DeterministicPolish(settings, clock), model, settings, clock)
    }
}

private class ManualClock : app.voxlocal.domain.audio.ElapsedClock {
    var now: Long = 0

    override fun elapsedRealtime(): Long = now
}

private class ScriptedModel(
    private val resident: Boolean = true,
    private val text: String = "",
    private val error: Throwable? = null,
    private val clock: ManualClock? = null,
    private val advanceMs: Long = 0,
) : LanguageModel {
    var calls: Int = 0

    override fun isResident(): Boolean = resident

    override fun residentModelId(): ModelId? = if (resident) ModelId("qwen2.5-0.5b-instruct") else null

    override suspend fun complete(transcript: String): String {
        calls += 1
        if (advanceMs > 0) clock?.now = clock.now + advanceMs
        error?.let { throw it }
        return text
    }

    override fun cancel() = Unit
}

private class HoldingModel(
    private val clock: ManualClock,
) : LanguageModel {
    var cancels: Int = 0

    override fun isResident(): Boolean = true

    override fun residentModelId(): ModelId = ModelId("qwen2.5-0.5b-instruct")

    override suspend fun complete(transcript: String): String {
        delay(POLISH_DEADLINE_MS + 1)
        return "Late text"
    }

    override fun cancel() {
        cancels += 1
        clock.now += POLISH_DEADLINE_MS
    }
}
