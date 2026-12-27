package app.voxlocal.ui

import androidx.lifecycle.ViewModel
import app.voxlocal.AppGraph
import app.voxlocal.FakeSettingsRepository
import app.voxlocal.IdleDownloadCoordinator
import app.voxlocal.VoxLocalViewModelFactory
import app.voxlocal.data.catalog.FixtureCatalog
import app.voxlocal.domain.history.HistoryEntry
import app.voxlocal.domain.history.HistoryId
import app.voxlocal.domain.history.HistoryRepository
import app.voxlocal.domain.history.NewHistoryEntry
import app.voxlocal.domain.history.TranscriptClipboard
import app.voxlocal.domain.model.FixtureSpec
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.screen.HistoryScreenState
import app.voxlocal.domain.screen.HomePhase
import app.voxlocal.domain.screen.HomeScreenState
import app.voxlocal.domain.session.CloseReason
import app.voxlocal.domain.session.DictationCoordinator
import app.voxlocal.domain.session.DictationState
import app.voxlocal.domain.session.InsertionOutcome
import app.voxlocal.domain.session.PendingMic
import app.voxlocal.domain.session.SessionOrigin
import app.voxlocal.domain.session.StartRequest
import app.voxlocal.domain.session.StartResult
import app.voxlocal.domain.text.PolishMode
import app.voxlocal.ui.history.HistoryViewModel
import app.voxlocal.ui.home.HomeViewModel
import app.voxlocal.ui.models.ModelDetailViewModel
import app.voxlocal.ui.models.ModelsViewModel
import app.voxlocal.ui.onboarding.OnboardingViewModel
import app.voxlocal.ui.settings.SettingsViewModel
import app.voxlocal.ui.shell.AppViewModel
import app.voxlocal.ui.shell.StartGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description

class ViewModelStateTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @Test
    fun homeStaysIdleWhenTheMicrophoneIsTapped() {
        val viewModel = HomeViewModel()
        viewModel.onMicrophoneTapped()
        viewModel.onCancelTapped()
        viewModel.onCopyTapped()
        assertEquals(HomeScreenState.Unavailable, viewModel.state.value)
        assertEquals(HomePhase.Idle, viewModel.state.value.phase)
        assertNull(viewModel.state.value.activeModelName)
        assertEquals("", viewModel.state.value.deliveredText)
        assertFalse(viewModel.state.value.downloadsAvailable)
        assertFalse(viewModel.state.value.transcriptionAvailable)
    }

    @Test
    fun modelsShowTheSpeechFixtureAndHistoryStaysEmpty() {
        val models = ModelsViewModel(FixtureCatalog).state.value
        assertEquals(FixtureSpec.SPEECH_ID.value, models.speech.single().id)
        assertEquals(FixtureSpec.DISPLAY_NAME, models.speech.single().displayName)
        assertTrue(models.speech.single().fixture)
        assertFalse(models.polishAvailable)
        assertFalse(models.downloadsAvailable)
        assertFalse(models.transcriptionAvailable)

        val detail = ModelDetailViewModel(FixtureCatalog).state.value
        assertTrue(detail.hasModel)
        assertTrue(detail.fixture)
        assertEquals(FixtureSpec.DISPLAY_NAME, detail.displayName)
        assertEquals(FixtureSpec.SIZE_BYTES, detail.sizeBytes)
        assertEquals(FixtureSpec.LICENSE_NAME, detail.licenseName)
        assertEquals("en", detail.language)
        assertEquals(FixtureSpec.MINIMUM_RAM_BYTES, detail.minimumRamBytes)
        assertFalse(detail.downloadsAvailable)
        assertFalse(detail.transcriptionAvailable)

        val history = HistoryViewModel()
        assertEquals(HistoryScreenState.Empty, history.state.value)
        history.onDeleteAll()
        assertFalse(history.state.value.canDeleteAll)
    }

    @Test
    fun homeShowsAPublishedNameWhileTranscriptionStaysOff() = runTest {
        val names = MutableStateFlow<String?>(null)
        val viewModel = HomeViewModel(names)
        backgroundScope.launch { viewModel.state.collect {} }
        names.value = "Example speech"
        advanceUntilIdle()
        assertEquals("Example speech", viewModel.state.value.activeModelName)
        assertEquals(HomePhase.Idle, viewModel.state.value.phase)
        assertFalse(viewModel.state.value.downloadsAvailable)
        assertFalse(viewModel.state.value.transcriptionAvailable)
    }

    @Test
    fun onboardingAndSettingsWriteThroughTheRepository() = runTest {
        val repository = FakeSettingsRepository()
        val onboarding = OnboardingViewModel(repository)
        val settings = SettingsViewModel(repository)
        backgroundScope.launch { settings.state.collect {} }

        onboarding.finish()
        settings.setTrailingSpace(true)
        settings.setDurationCapSeconds(0)
        settings.setDurationCapSeconds(90)
        advanceUntilIdle()

        assertTrue(repository.current().onboardingComplete)
        assertTrue(repository.current().trailingSpace)
        assertEquals(60, repository.current().durationCapSeconds)
        assertTrue(settings.state.value.trailingSpace)
        assertEquals(60, settings.state.value.durationCapSeconds)
        assertNull(settings.engineLabel.value)
    }

    @Test
    fun gateFollowsOnboarding() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = AppViewModel(repository)
        backgroundScope.launch { viewModel.gate.collect {} }
        advanceUntilIdle()
        assertEquals(StartGate.Onboarding, viewModel.gate.value)

        repository.setOnboardingComplete(true)
        advanceUntilIdle()
        assertEquals(StartGate.Ready, viewModel.gate.value)
    }

    @Test
    fun factoryBuildsTheScreenModelsAndRejectsAnUnknownType() {
        val factory = VoxLocalViewModelFactory(
            AppGraph(FakeSettingsRepository(), FixtureCatalog, IdleDownloadCoordinator),
        )
        assertTrue(factory.create(AppViewModel::class.java) is AppViewModel)
        assertTrue(factory.create(OnboardingViewModel::class.java) is OnboardingViewModel)
        assertTrue(factory.create(HomeViewModel::class.java) is HomeViewModel)
        assertTrue(factory.create(ModelsViewModel::class.java) is ModelsViewModel)
        assertTrue(factory.create(ModelDetailViewModel::class.java) is ModelDetailViewModel)
        assertTrue(factory.create(HistoryViewModel::class.java) is HistoryViewModel)
        assertTrue(factory.create(SettingsViewModel::class.java) is SettingsViewModel)
        assertThrows(IllegalArgumentException::class.java) {
            factory.create(ViewModel::class.java)
        }
    }

    @Test
    fun wiredHomeStartsStopsAndCopiesThroughTheCoordinator() = runTest {
        val dictation = ScriptedDictation()
        val copied = mutableListOf<String>()
        val names = MutableStateFlow<String?>("Example speech")
        val granted = true
        val viewModel = HomeViewModel(
            activeModelName = names,
            dictation = dictation,
            microphoneGranted = { granted },
            clipboard = copyingClipboard(copied),
        )
        backgroundScope.launch { viewModel.state.collect {} }
        advanceUntilIdle()
        assertTrue(viewModel.state.value.transcriptionAvailable)
        assertEquals(HomePhase.Idle, viewModel.state.value.phase)
        assertEquals("Example speech", viewModel.state.value.activeModelName)
        assertFalse(viewModel.state.value.downloadsAvailable)

        viewModel.onMicrophoneTapped()
        advanceUntilIdle()
        val request = dictation.starts.single()
        assertEquals(SessionOrigin.InApp, request.origin)
        assertTrue(request.permissionGranted)
        assertFalse(request.secretField)
        assertTrue(request.hasInputConnection)

        dictation.publish(dictation.state.value.copy(phase = HomePhase.Starting))
        advanceUntilIdle()
        viewModel.onMicrophoneTapped()
        advanceUntilIdle()
        assertEquals(1, dictation.starts.size)

        dictation.publish(
            DictationState(
                phase = HomePhase.Recording,
                deliveredText = "",
                failure = null,
                remainingSeconds = 59,
                closeReason = null,
            ),
        )
        advanceUntilIdle()
        assertEquals(59, viewModel.state.value.remainingSeconds)
        viewModel.onMicrophoneTapped()
        advanceUntilIdle()
        assertEquals(1, dictation.stops)

        dictation.publish(
            DictationState(
                phase = HomePhase.Completed,
                deliveredText = "hello ",
                failure = null,
                remainingSeconds = null,
                closeReason = CloseReason.UserStop,
            ),
        )
        advanceUntilIdle()
        viewModel.onCopyTapped()
        assertEquals(listOf("hello "), copied)
        viewModel.onCancelTapped()
        advanceUntilIdle()
        assertEquals(1, dictation.cancels)
    }

    @Test
    fun historyListsARowAndDeletesIt() = runTest {
        val history = ListingHistory()
        val copied = mutableListOf<String>()
        val viewModel = HistoryViewModel(history, copyingClipboard(copied))
        backgroundScope.launch { viewModel.state.collect {} }
        val id = history.append(
            NewHistoryEntry(
                transcript = "hello",
                deliveredText = "hello ",
                polishMode = PolishMode.Deterministic,
                modelId = ModelId("speech-1"),
                polishModelId = null,
                durationMs = 1_000,
                asrDurationMs = 10,
                polishDurationMs = 1,
                language = "en",
                insertionOutcome = InsertionOutcome.NotRequested,
                origin = SessionOrigin.InApp,
            ),
        )
        advanceUntilIdle()
        assertEquals(1, viewModel.state.value.entryCount)
        assertTrue(viewModel.state.value.canDeleteAll)
        assertEquals("hello ", viewModel.state.value.entries.single().deliveredText)
        viewModel.onCopy("hello ")
        assertEquals(listOf("hello "), copied)
        viewModel.onDelete(id.value)
        advanceUntilIdle()
        assertEquals(0, viewModel.state.value.entryCount)
        assertFalse(viewModel.state.value.canDeleteAll)
    }

    @Test
    fun historyDeleteAllClearsEveryRow() = runTest {
        val history = ListingHistory()
        val viewModel = HistoryViewModel(history, copyingClipboard(mutableListOf()))
        backgroundScope.launch { viewModel.state.collect {} }
        history.append(stored("one"))
        history.append(stored("two"))
        advanceUntilIdle()
        assertEquals(listOf("one", "two"), viewModel.state.value.entries.map { it.deliveredText })
        assertTrue(viewModel.state.value.canDeleteAll)
        viewModel.onDeleteAll()
        advanceUntilIdle()
        assertEquals(0, viewModel.state.value.entryCount)
        assertFalse(viewModel.state.value.canDeleteAll)
    }
}

private fun stored(text: String) = NewHistoryEntry(
    transcript = text,
    deliveredText = text,
    polishMode = PolishMode.Deterministic,
    modelId = ModelId("speech-1"),
    polishModelId = null,
    durationMs = 1_000,
    asrDurationMs = 10,
    polishDurationMs = 1,
    language = "en",
    insertionOutcome = InsertionOutcome.NotRequested,
    origin = SessionOrigin.InApp,
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule : TestWatcher() {
    private val dispatcher = UnconfinedTestDispatcher()

    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}

private fun copyingClipboard(copied: MutableList<String>) = object : TranscriptClipboard {
    override fun copy(text: String) {
        copied += text
    }

    override fun clearIfReturning() = Unit

    override fun clearForNextTake() = Unit
}

private class ScriptedDictation : DictationCoordinator {
    private val snapshot = MutableStateFlow(DictationState.Idle)
    override val state: StateFlow<DictationState> = snapshot
    override val pendingMic: StateFlow<PendingMic?> = MutableStateFlow(null)
    override val permissionPrompt: StateFlow<Boolean> = MutableStateFlow(false)
    val starts = mutableListOf<StartRequest>()
    var stops: Int = 0
    var cancels: Int = 0

    fun publish(value: DictationState) {
        snapshot.value = value
    }

    override suspend fun start(request: StartRequest): StartResult {
        starts += request
        return StartResult.Accepted
    }

    override suspend fun stop() {
        stops += 1
    }

    override suspend fun cancel() {
        cancels += 1
    }

    override fun acknowledgeMic(sessionId: String) = Unit

    override fun acknowledgePermission() = Unit
}

private class ListingHistory : HistoryRepository {
    private val rows = mutableListOf<HistoryEntry>()
    private val updates = MutableStateFlow<List<HistoryEntry>>(emptyList())

    override fun observeAll(): Flow<List<HistoryEntry>> = updates

    override suspend fun get(id: HistoryId): HistoryEntry? = rows.find { it.id == id }

    override suspend fun append(entry: NewHistoryEntry): HistoryId {
        val id = HistoryId("row-${rows.size + 1}")
        rows += HistoryEntry(
            id = id,
            createdAtEpochMs = 0,
            transcript = entry.transcript,
            deliveredText = entry.deliveredText,
            polishMode = entry.polishMode,
            modelId = entry.modelId,
            polishModelId = entry.polishModelId,
            durationMs = entry.durationMs,
            asrDurationMs = entry.asrDurationMs,
            polishDurationMs = entry.polishDurationMs,
            language = entry.language,
            insertionOutcome = entry.insertionOutcome,
            origin = entry.origin,
        )
        updates.value = rows.toList()
        return id
    }

    override suspend fun updateOutcome(id: HistoryId, outcome: InsertionOutcome) = Unit

    override suspend fun delete(id: HistoryId) {
        rows.removeAll { it.id == id }
        updates.value = rows.toList()
    }

    override suspend fun deleteAll() {
        rows.clear()
        updates.value = emptyList()
    }
}
