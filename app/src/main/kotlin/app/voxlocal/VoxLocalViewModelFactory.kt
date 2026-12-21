package app.voxlocal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import app.voxlocal.ui.history.HistoryViewModel
import app.voxlocal.ui.home.HomeViewModel
import app.voxlocal.ui.models.ModelDetailViewModel
import app.voxlocal.ui.models.ModelsViewModel
import app.voxlocal.ui.onboarding.OnboardingViewModel
import app.voxlocal.ui.settings.SettingsViewModel
import app.voxlocal.ui.shell.AppViewModel

class VoxLocalViewModelFactory(
    private val graph: AppGraph,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val model = when (modelClass) {
            AppViewModel::class.java -> AppViewModel(graph.settingsRepository)
            OnboardingViewModel::class.java -> OnboardingViewModel(graph.settingsRepository)
            HomeViewModel::class.java -> HomeViewModel(
                activeModelName = graph.models.activeDisplayName,
                dictation = graph.dictation,
                microphoneGranted = graph.microphoneGranted,
                clipboard = graph.clipboard,
            )
            ModelsViewModel::class.java -> ModelsViewModel(graph.catalog)
            ModelDetailViewModel::class.java -> ModelDetailViewModel(graph.catalog)
            HistoryViewModel::class.java -> HistoryViewModel(graph.history, graph.clipboard)
            SettingsViewModel::class.java -> SettingsViewModel(
                graph.settingsRepository,
                graph.engineLabel,
            )
            else -> throw IllegalArgumentException("No view model for ${modelClass.name}")
        }
        return model as T
    }
}
