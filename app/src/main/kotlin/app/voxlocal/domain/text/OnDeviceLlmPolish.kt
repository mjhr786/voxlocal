package app.voxlocal.domain.text

import app.voxlocal.domain.audio.ElapsedClock
import app.voxlocal.domain.session.POLISH_DEADLINE_MS
import app.voxlocal.domain.session.STOP_TO_TEXT_BUDGET_MS
import app.voxlocal.domain.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Tries the resident language model only when speech left time inside the
 * stop-to-text budget. A skip, a throw, an empty or rejected result, or the
 * polish hang cap returns the deterministic text.
 */
class OnDeviceLlmPolish(
    private val deterministic: DeterministicPolish,
    private val model: LanguageModel,
    private val settings: SettingsRepository,
    private val clock: ElapsedClock,
) : TextPolish {
    override suspend fun polish(transcript: String, speechElapsedMs: Long): PolishResult {
        val started = clock.elapsedRealtime()
        val fallback = deterministic.polish(transcript, speechElapsedMs)
        if (!model.isResident() || speechElapsedMs >= STOP_TO_TEXT_BUDGET_MS) {
            return fallback.copy(durationMs = elapsed(started))
        }
        val generated = try {
            coroutineScope {
                val watchdog = launch {
                    delay(POLISH_DEADLINE_MS)
                    model.cancel()
                }
                try {
                    model.complete(transcript)
                } finally {
                    watchdog.cancel()
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            return fallback.copy(durationMs = elapsed(started))
        }
        val duration = elapsed(started)
        if (duration >= POLISH_DEADLINE_MS) {
            return fallback.copy(durationMs = duration)
        }
        val accepted = acceptPolish(transcript, generated) ?: return fallback.copy(durationMs = duration)
        val trailing = settings.settings.first().trailingSpace
        return PolishResult(
            deliveredText = applyTrailingSpace(accepted, trailing),
            mode = PolishMode.OnDeviceLlm,
            durationMs = duration,
            modelId = model.residentModelId(),
        )
    }

    private fun elapsed(started: Long): Long = (clock.elapsedRealtime() - started).coerceAtLeast(0)
}

/**
 * Keeps a cleanup that is still the speaker's text.
 * A blank line, a chat marker, or a much longer reply is rejected.
 */
internal fun acceptPolish(transcript: String, generated: String): String? {
    val text = generated.trim()
    if (text.isEmpty()) return null
    if (text.contains("<|") || text.contains("tool_call")) return null
    val limit = maxOf(transcript.length * 3, transcript.length + 180)
    if (text.length > limit) return null
    return text
}

/** Does not collapse a list. Adds one trailing space when the setting asks for it. */
internal fun applyTrailingSpace(text: String, trailing: Boolean): String {
    if (!trailing || text.endsWith(" ") || text.endsWith("\n")) return text
    return "$text "
}
