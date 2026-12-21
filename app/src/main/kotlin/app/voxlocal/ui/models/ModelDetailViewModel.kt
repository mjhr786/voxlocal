package app.voxlocal.ui.models

import androidx.lifecycle.ViewModel
import app.voxlocal.domain.screen.ModelDetailScreenState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ModelDetailViewModel : ViewModel() {
    private val _state = MutableStateFlow(ModelDetailScreenState.Empty)
    val state: StateFlow<ModelDetailScreenState> = _state.asStateFlow()
}
