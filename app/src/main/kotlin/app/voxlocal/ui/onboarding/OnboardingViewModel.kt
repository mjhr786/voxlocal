package app.voxlocal.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.voxlocal.domain.settings.SettingsRepository
import kotlinx.coroutines.launch

class OnboardingViewModel(
    private val repository: SettingsRepository,
) : ViewModel() {
    fun finish() {
        viewModelScope.launch {
            repository.setOnboardingComplete(true)
        }
    }
}
