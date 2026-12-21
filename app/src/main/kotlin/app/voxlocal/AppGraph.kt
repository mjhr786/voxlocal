package app.voxlocal

import android.content.Context
import app.voxlocal.data.settings.DataStoreSettingsRepository
import app.voxlocal.data.settings.settingsDataStore
import app.voxlocal.domain.settings.SettingsRepository

/**
 * Constructor wiring only. The speech engine is not bound until the spike.
 */
class AppGraph(
    val settingsRepository: SettingsRepository,
) {
    constructor(context: Context) : this(
        settingsRepository = DataStoreSettingsRepository(context.settingsDataStore),
    )
}
