package app.voxlocal.ui

import androidx.lifecycle.ViewModel
import app.voxlocal.AppGraph
import app.voxlocal.FakeSettingsRepository
import app.voxlocal.VoxLocalViewModelFactory
import app.voxlocal.domain.screen.HistoryScreenState
import app.voxlocal.domain.screen.HomePhase
import app.voxlocal.domain.screen.HomeScreenState
import app.voxlocal.domain.screen.ModelDetailScreenState
import app.voxlocal.domain.screen.ModelsScreenState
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
    fun modelsAndDetailAndHistoryAreEmpty() {
        assertEquals(ModelsScreenState.Empty, ModelsViewModel().state.value)
        assertFalse(ModelsViewModel().state.value.polishAvailable)
        assertEquals(ModelDetailScreenState.Empty, ModelDetailViewModel().state.value)
        val history = HistoryViewModel()
        assertEquals(HistoryScreenState.Empty, history.state.value)
        history.onDeleteAll()
        assertFalse(history.state.value.canDeleteAll)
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
        val factory = VoxLocalViewModelFactory(AppGraph(FakeSettingsRepository()))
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
