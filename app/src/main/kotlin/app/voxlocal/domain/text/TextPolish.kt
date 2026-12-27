package app.voxlocal.domain.text

import app.voxlocal.domain.audio.ElapsedClock
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.settings.SettingsRepository
import kotlinx.coroutines.flow.first

interface TextPolish {
    suspend fun polish(transcript: String, speechElapsedMs: Long = 0L): PolishResult
}

data class PolishResult(
    val deliveredText: String,
    val mode: PolishMode,
    val durationMs: Long,
    val modelId: ModelId? = null,
)

enum class PolishMode {
    Deterministic,
    OnDeviceLlm,
}

/**
 * Trim, collapsed whitespace, and the trailing-space setting.
 * This is the polish binding until a measured on-device model exists.
 */
class DeterministicPolish(
    private val settings: SettingsRepository,
    private val clock: ElapsedClock,
) : TextPolish {
    override suspend fun polish(transcript: String, speechElapsedMs: Long): PolishResult {
        val started = clock.elapsedRealtime()
        val trailing = settings.settings.first().trailingSpace
        val delivered = cleanup(transcript, trailing)
        val duration = (clock.elapsedRealtime() - started).coerceAtLeast(0)
        return PolishResult(delivered, PolishMode.Deterministic, duration)
    }
}
