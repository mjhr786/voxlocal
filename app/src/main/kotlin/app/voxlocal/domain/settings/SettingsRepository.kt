package app.voxlocal.domain.settings

import kotlinx.coroutines.flow.Flow

/**
 * Preferences. [Settings.activeModelId] caches the Room active speech row and is not the authority.
 */
interface SettingsRepository {
    val settings: Flow<Settings>

    suspend fun setOnboardingComplete(value: Boolean)

    suspend fun setTrailingSpace(value: Boolean)

    /** Stores [DurationCapPolicy.clamp] of [value]. Callers cannot persist a value outside 1..60. */
    suspend fun setDurationCapSeconds(value: Int)

    /** Pass null to remove the cache. This does not activate a model. */
    suspend fun setActiveSpeechModelId(modelId: String?)
}
