package app.voxlocal.data.settings

import androidx.datastore.core.CorruptionException
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import app.voxlocal.domain.settings.Settings
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DataStoreSettingsRepositoryTest {
    @Test
    fun corruptionHandlerReplacesTheFileWithDefaults() = runTest {
        var resets = 0
        val handler = settingsCorruptionHandler { resets += 1 }
        val result = handler.handleCorruption(CorruptionException("unreadable", IllegalStateException("test")))
        assertEquals(1, resets)
        assertEquals(emptyPreferences(), result)
    }

    @Test
    fun valuesRoundTripAndTheCapCannotBeStoredOutsideTheRange() = runTest {
        val directory = Files.createTempDirectory("voxlocal-settings")
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val store = createSettingsDataStore(
            file = directory.resolve("settings.preferences_pb").toFile(),
            scope = scope,
            onReset = {},
        )
        try {
            val repository = DataStoreSettingsRepository(store)
            assertEquals(Settings.Default, repository.settings.first())

            repository.setOnboardingComplete(true)
            repository.setTrailingSpace(true)
            repository.setDurationCapSeconds(0)
            assertEquals(
                Settings(onboardingComplete = true, trailingSpace = true, durationCapSeconds = 1),
                repository.settings.first(),
            )

            repository.setDurationCapSeconds(61)
            assertEquals(60, repository.settings.first().durationCapSeconds)

            store.edit { prefs -> prefs[SettingsKeys.durationCapSeconds] = 99 }
            assertEquals(60, repository.settings.first().durationCapSeconds)

            repository.setActiveSpeechModelId("fixture-asr")
            assertEquals("fixture-asr", repository.settings.first().activeModelId)
            repository.setActiveSpeechModelId("")
            assertNull(repository.settings.first().activeModelId)
            repository.setActiveSpeechModelId("fixture-asr")
            repository.setActiveSpeechModelId(null)
            assertNull(repository.settings.first().activeModelId)
        } finally {
            scope.cancel()
        }
    }
}
