package app.voxlocal

import android.content.Context
import app.voxlocal.data.catalog.FixtureCatalog
import app.voxlocal.data.catalog.RoomDownloadCoordinator
import app.voxlocal.data.catalog.RoomModelRepository
import app.voxlocal.data.db.AppDatabase
import app.voxlocal.data.download.DownloadExecutor
import app.voxlocal.data.download.DownloadRuntime
import app.voxlocal.data.download.InteractiveDownload
import app.voxlocal.data.download.OkHttpDownloadClient
import app.voxlocal.data.download.WorkManagerResume
import app.voxlocal.data.download.createProductionClient
import app.voxlocal.data.files.ManagedModelFiles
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
 * The production client rejects any request that is not https.
 */
class AppGraph(
    val settingsRepository: SettingsRepository,
    val catalog: ModelCatalog,
    val models: DownloadCoordinator,
    val downloads: DownloadRuntime? = null,
) {
    companion object {
        fun from(context: Context): AppGraph {
            val settings = DataStoreSettingsRepository(context.settingsDataStore)
            val database = AppDatabase.create(context)
            val root = context.noBackupFilesDir
            val files = ManagedModelFiles(root)
            val coordinator = RoomDownloadCoordinator(
                catalog = FixtureCatalog,
                jobs = RoomModelRepository(database),
                files = NoBackupModelFileStore(root),
                settings = settings,
                gate = IdleInference,
                clock = SystemEpochClock,
                resume = WorkManagerResume(context),
                sweepAudio = { sweepTemporaryAudio(context.cacheDir) },
            )
            val runtime = DownloadRuntime(
                coordinator = coordinator,
                executor = DownloadExecutor(
                    catalog = FixtureCatalog,
                    jobs = RoomModelRepository(database),
                    files = files,
                    transport = OkHttpDownloadClient(createProductionClient(BuildConfig.VERSION_NAME)),
                    clock = SystemEpochClock,
                    availableBytes = files::availableBytes,
                ),
                interactive = InteractiveDownload(context),
            )
            return AppGraph(
                settingsRepository = settings,
                catalog = FixtureCatalog,
                models = coordinator,
                downloads = runtime,
            )
        }
    }
}
