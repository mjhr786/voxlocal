package app.voxlocal.ui.models

import androidx.lifecycle.ViewModel
import app.voxlocal.domain.model.ModelCatalog
import app.voxlocal.domain.screen.ModelDetailScreenState
import app.voxlocal.domain.screen.modelDetailState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ModelDetailViewModel(
    catalog: ModelCatalog,
) : ViewModel() {
    private val _state = MutableStateFlow(catalog.modelDetailState())
    val state: StateFlow<ModelDetailScreenState> = _state.asStateFlow()
}
