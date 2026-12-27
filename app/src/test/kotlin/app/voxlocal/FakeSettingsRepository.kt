package app.voxlocal

import app.voxlocal.domain.audio.DurationCapPolicy
import app.voxlocal.domain.settings.Settings
import app.voxlocal.domain.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class FakeSettingsRepository(
    initial: Settings = Settings.Default,
) : SettingsRepository {
    private val state = MutableStateFlow(initial)

    override val settings: Flow<Settings> = state.asStateFlow()

    fun current(): Settings = state.value

    override suspend fun setOnboardingComplete(value: Boolean) {
        state.update { it.copy(onboardingComplete = value) }
    }

    override suspend fun setTrailingSpace(value: Boolean) {
        state.update { it.copy(trailingSpace = value) }
    }

    var failActiveWrite: Boolean = false

    override suspend fun setDurationCapSeconds(value: Int) {
        state.update { it.copy(durationCapSeconds = DurationCapPolicy.clamp(value)) }
    }

    override suspend fun setActiveSpeechModelId(modelId: String?) {
        if (failActiveWrite) throw IllegalStateException("cache")
        state.update { it.copy(activeModelId = modelId?.takeIf { id -> id.isNotEmpty() }) }
    }

    override suspend fun setActivePolishModelId(modelId: String?) {
        if (failActiveWrite) throw IllegalStateException("cache")
        state.update { it.copy(activePolishModelId = modelId?.takeIf { id -> id.isNotEmpty() }) }
    }
}
