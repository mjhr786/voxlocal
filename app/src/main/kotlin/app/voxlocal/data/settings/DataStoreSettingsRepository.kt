package app.voxlocal.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import app.voxlocal.domain.audio.DurationCapPolicy
import app.voxlocal.domain.settings.Settings
import app.voxlocal.domain.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal object SettingsKeys {
    val onboardingComplete = booleanPreferencesKey("onboarding_complete")
    val trailingSpace = booleanPreferencesKey("trailing_space")
    val durationCapSeconds = intPreferencesKey("duration_cap_seconds")
}

class DataStoreSettingsRepository(
    private val store: DataStore<Preferences>,
) : SettingsRepository {
    override val settings: Flow<Settings> = store.data.map { prefs ->
        Settings(
            onboardingComplete = prefs[SettingsKeys.onboardingComplete] ?: false,
            trailingSpace = prefs[SettingsKeys.trailingSpace] ?: false,
            durationCapSeconds = DurationCapPolicy.clamp(
                prefs[SettingsKeys.durationCapSeconds] ?: DurationCapPolicy.DEFAULT_SECONDS,
            ),
        )
    }

    override suspend fun setOnboardingComplete(value: Boolean) {
        store.edit { prefs -> prefs[SettingsKeys.onboardingComplete] = value }
    }

    override suspend fun setTrailingSpace(value: Boolean) {
        store.edit { prefs -> prefs[SettingsKeys.trailingSpace] = value }
    }

    override suspend fun setDurationCapSeconds(value: Int) {
        val clamped = DurationCapPolicy.clamp(value)
        store.edit { prefs -> prefs[SettingsKeys.durationCapSeconds] = clamped }
    }
}
