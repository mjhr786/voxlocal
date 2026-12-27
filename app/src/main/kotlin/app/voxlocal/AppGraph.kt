package app.voxlocal

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import app.voxlocal.data.catalog.RoomDownloadCoordinator
import app.voxlocal.data.catalog.ShippingCatalog
import app.voxlocal.data.catalog.RoomHistoryRepository
import app.voxlocal.data.catalog.RoomModelRepository
import app.voxlocal.data.db.AppDatabase
import app.voxlocal.data.download.DownloadExecutor
import app.voxlocal.data.download.DownloadRuntime
import app.voxlocal.data.download.InteractiveDownload
import app.voxlocal.data.download.OkHttpDownloadClient
import app.voxlocal.data.download.WorkManagerResume
import app.voxlocal.data.download.createProductionClient
import app.voxlocal.data.files.AudioCache
import app.voxlocal.data.files.ManagedModelFiles
import app.voxlocal.data.files.NoBackupModelFileStore
import app.voxlocal.data.settings.DataStoreSettingsRepository
import app.voxlocal.data.settings.settingsDataStore
import app.voxlocal.domain.audio.PcmStore
import app.voxlocal.domain.download.DownloadCoordinator
import app.voxlocal.domain.engine.SpeechRecognitionEngine
import app.voxlocal.domain.model.DownloadJob
import app.voxlocal.domain.history.HistoryRepository
import app.voxlocal.domain.history.NoClipboard
import app.voxlocal.domain.history.TranscriptClipboard
import app.voxlocal.domain.model.ModelCatalog
import app.voxlocal.domain.model.SystemEpochClock
import app.voxlocal.domain.session.DictationCoordinator
import app.voxlocal.domain.settings.SettingsRepository
import app.voxlocal.domain.text.DeterministicPolish
import app.voxlocal.domain.text.OnDeviceLlmPolish
import app.voxlocal.engine.LlamaCppModel
import app.voxlocal.engine.TranscribeCppEngine
import app.voxlocal.engine.UnavailableSpeechEngine
import app.voxlocal.speech.InProcessDictation
import app.voxlocal.speech.NoVoiceIme
import app.voxlocal.speech.RecorderHost
import app.voxlocal.speech.SystemElapsedClock
import app.voxlocal.speech.SystemSpeechBridge
import app.voxlocal.speech.VoiceImeSink
import app.voxlocal.speech.VoicePanels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Constructor wiring. Tests keep the unavailable engine unless they pass one.
 * The production client rejects any request that is not https.
 */
class AppGraph(
    val settingsRepository: SettingsRepository,
    val catalog: ModelCatalog,
    val models: DownloadCoordinator,
    val downloads: DownloadRuntime? = null,
    val engine: SpeechRecognitionEngine = UnavailableSpeechEngine(),
    val history: HistoryRepository? = null,
    val pcm: PcmStore? = null,
    val dictation: DictationCoordinator? = null,
    val recorder: RecorderHost? = null,
    val clipboard: TranscriptClipboard = NoClipboard,
    val microphoneGranted: () -> Boolean = { false },
    val speechBridge: SystemSpeechBridge = SystemSpeechBridge(),
    val modelJobs: Flow<List<DownloadJob>> = emptyFlow(),
    val voiceIme: VoiceImeSink = NoVoiceIme,
) {
    private val engineLabelState = MutableStateFlow<String?>(null)
    val engineLabel: StateFlow<String?> = engineLabelState

    /** Reads the native version. Call it off the main thread. A missing library stays null. */
    fun publishEngineVersion() {
        val version = engine.libraryVersion()
        engineLabelState.value = version
        if (version != null) {
            AppLog.event(LogCode.EngineLibraryLoaded, mapOf("engineVersion" to version))
        } else if (engine !is UnavailableSpeechEngine) {
            AppLog.event(LogCode.EngineLibraryFailed, mapOf("state" to "Unavailable"))
        }
    }

    companion object {
        fun from(context: Context): AppGraph {
            val settings = DataStoreSettingsRepository(context.settingsDataStore)
            val database = AppDatabase.create(context)
            val jobs = RoomModelRepository(database)
            val root = context.noBackupFilesDir
            val files = ManagedModelFiles(root)
            val store = NoBackupModelFileStore(root)
            val engine = TranscribeCppEngine()
            val language = LlamaCppModel()
            val history = RoomHistoryRepository(database, SystemEpochClock)
            val pcm = AudioCache(context.cacheDir)
            val clipboard = AndroidTranscriptClipboard(context)
            val speechBridge = SystemSpeechBridge()
            val dictation = InProcessDictation(
                engine = engine,
                gate = engine,
                polish = OnDeviceLlmPolish(
                    deterministic = DeterministicPolish(settings, SystemElapsedClock),
                    model = language,
                    settings = settings,
                    clock = SystemElapsedClock,
                ),
                history = history,
                settings = settings,
                pcm = pcm,
                elapsed = SystemElapsedClock,
                clipboard = clipboard,
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
                external = speechBridge,
                finishVoicePanel = VoicePanels::finish,
            )
            val residency = SpeechResidency(
                jobs = jobs,
                catalog = ShippingCatalog,
                absoluteFinal = store::absoluteFinal,
                engine = engine,
            )
            val polishResidency = PolishResidency(
                jobs = jobs,
                catalog = ShippingCatalog,
                absoluteFinal = store::absoluteFinal,
                runtime = language,
            )
            val coordinator = ResidentDownloadCoordinator(
                inner = RoomDownloadCoordinator(
                    catalog = ShippingCatalog,
                    jobs = jobs,
                    files = store,
                    settings = settings,
                    gate = engine,
                    clock = SystemEpochClock,
                    resume = WorkManagerResume(context),
                    sweepAudio = { sweepTemporaryAudio(context.cacheDir) },
                ),
                residency = residency,
                polish = polishResidency,
            )
            val runtime = DownloadRuntime(
                coordinator = coordinator,
                executor = DownloadExecutor(
                    catalog = ShippingCatalog,
                    jobs = jobs,
                    files = files,
                    transport = OkHttpDownloadClient(createProductionClient(BuildConfig.VERSION_NAME)),
                    clock = SystemEpochClock,
                    availableBytes = files::availableBytes,
                ),
                interactive = InteractiveDownload(context),
            )
            return AppGraph(
                settingsRepository = settings,
                catalog = ShippingCatalog,
                models = coordinator,
                downloads = runtime,
                engine = engine,
                history = history,
                pcm = pcm,
                dictation = dictation,
                recorder = dictation,
                clipboard = clipboard,
                microphoneGranted = {
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO,
                    ) == PackageManager.PERMISSION_GRANTED
                },
                speechBridge = speechBridge,
                modelJobs = jobs.observe(),
                voiceIme = dictation,
            )
        }
    }
}
