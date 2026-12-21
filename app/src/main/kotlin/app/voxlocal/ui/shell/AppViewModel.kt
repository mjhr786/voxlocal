package app.voxlocal.ui.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.voxlocal.domain.settings.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed interface StartGate {
    data object Loading : StartGate

    data object Onboarding : StartGate

    data object Ready : StartGate
}

class AppViewModel(
    repository: SettingsRepository,
) : ViewModel() {
    val gate: StateFlow<StartGate> = repository.settings
        .map { settings ->
            if (settings.onboardingComplete) StartGate.Ready else StartGate.Onboarding
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = StartGate.Loading,
        )

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
