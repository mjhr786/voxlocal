package app.voxlocal.data.settings

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import app.voxlocal.AppLog
import app.voxlocal.LogCode
import java.io.File
import kotlinx.coroutines.CoroutineScope

/**
 * `name` is the file stem. DataStore writes `settings.preferences_pb`.
 */
internal const val SETTINGS_STORE_NAME = "settings"

internal fun settingsCorruptionHandler(
    onReset: () -> Unit = { AppLog.event(LogCode.SettingsReset) },
): ReplaceFileCorruptionHandler<Preferences> = ReplaceFileCorruptionHandler {
    onReset()
    emptyPreferences()
}

internal fun createSettingsDataStore(
    file: File,
    scope: CoroutineScope,
    onReset: () -> Unit = { AppLog.event(LogCode.SettingsReset) },
) = PreferenceDataStoreFactory.create(
    corruptionHandler = settingsCorruptionHandler(onReset),
    scope = scope,
    produceFile = { file },
)
