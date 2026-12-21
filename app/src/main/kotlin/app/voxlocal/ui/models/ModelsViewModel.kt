package app.voxlocal.ui.models

import androidx.lifecycle.ViewModel
import app.voxlocal.domain.screen.ModelsScreenState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ModelsViewModel : ViewModel() {
    private val _state = MutableStateFlow(ModelsScreenState.Empty)
    val state: StateFlow<ModelsScreenState> = _state.asStateFlow()
}
