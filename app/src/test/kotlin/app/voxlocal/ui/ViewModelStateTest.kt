package app.voxlocal.ui

import androidx.lifecycle.ViewModel
import app.voxlocal.AppGraph
import app.voxlocal.FakeSettingsRepository
import app.voxlocal.IdleDownloadCoordinator
import app.voxlocal.VoxLocalViewModelFactory
import app.voxlocal.data.catalog.FixtureCatalog
import app.voxlocal.domain.model.FixtureSpec
import app.voxlocal.domain.screen.HistoryScreenState
import app.voxlocal.domain.screen.HomePhase
import app.voxlocal.domain.screen.HomeScreenState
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
import kotlinx.coroutines.flow.MutableStateFlow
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
}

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
