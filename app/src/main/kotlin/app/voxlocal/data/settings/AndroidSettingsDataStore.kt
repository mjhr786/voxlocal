package app.voxlocal.data.settings

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore

val Context.settingsDataStore by preferencesDataStore(
    name = SETTINGS_STORE_NAME,
    corruptionHandler = settingsCorruptionHandler(),
)
