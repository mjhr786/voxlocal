package app.voxlocal.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.voxlocal.domain.settings.Settings
import app.voxlocal.domain.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val repository: SettingsRepository,
    val engineLabel: StateFlow<String?> = MutableStateFlow(null),
) : ViewModel() {
    val state: StateFlow<Settings> = repository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = Settings.Default,
    )

    fun setTrailingSpace(enabled: Boolean) {
        viewModelScope.launch {
            repository.setTrailingSpace(enabled)
        }
    }

    fun setDurationCapSeconds(seconds: Int) {
        viewModelScope.launch {
            repository.setDurationCapSeconds(seconds)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
