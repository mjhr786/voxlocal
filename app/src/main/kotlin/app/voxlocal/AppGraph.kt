package app.voxlocal

import android.content.Context
import app.voxlocal.data.catalog.FixtureCatalog
import app.voxlocal.data.catalog.NoNetworkResume
import app.voxlocal.data.catalog.RoomDownloadCoordinator
import app.voxlocal.data.catalog.RoomModelRepository
import app.voxlocal.data.db.AppDatabase
import app.voxlocal.data.files.NoBackupModelFileStore
import app.voxlocal.data.settings.DataStoreSettingsRepository
import app.voxlocal.data.settings.settingsDataStore
import app.voxlocal.domain.download.DownloadCoordinator
import app.voxlocal.domain.model.IdleInference
import app.voxlocal.domain.model.ModelCatalog
import app.voxlocal.domain.model.SystemEpochClock
import app.voxlocal.domain.settings.SettingsRepository

/**
 * Constructor wiring only. The speech engine is not bound until the spike.
 * The download socket is not bound until the downloader milestone.
 */
class AppGraph(
    val settingsRepository: SettingsRepository,
    val catalog: ModelCatalog,
    val models: DownloadCoordinator,
) {
    companion object {
        fun from(context: Context): AppGraph {
            val settings = DataStoreSettingsRepository(context.settingsDataStore)
            val database = AppDatabase.create(context)
            val models = RoomDownloadCoordinator(
                catalog = FixtureCatalog,
                jobs = RoomModelRepository(database),
                files = NoBackupModelFileStore(context.noBackupFilesDir),
                settings = settings,
                gate = IdleInference,
                clock = SystemEpochClock,
                resume = NoNetworkResume,
                sweepAudio = { sweepTemporaryAudio(context.cacheDir) },
            )
            return AppGraph(
                settingsRepository = settings,
                catalog = FixtureCatalog,
                models = models,
            )
        }
    }
}
