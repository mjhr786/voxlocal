package app.voxlocal.domain.settings

import kotlinx.coroutines.flow.Flow

/**
 * Settings that exist before the catalog. The active model id is a later cache of Room, not a key here.
 */
interface SettingsRepository {
    val settings: Flow<Settings>

    suspend fun setOnboardingComplete(value: Boolean)

    suspend fun setTrailingSpace(value: Boolean)

    /** Stores [DurationCapPolicy.clamp] of [value]. Callers cannot persist a value outside 1..60. */
    suspend fun setDurationCapSeconds(value: Int)
}
