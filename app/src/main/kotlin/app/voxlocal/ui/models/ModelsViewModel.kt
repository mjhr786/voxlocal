package app.voxlocal.ui.models

import androidx.lifecycle.ViewModel
import app.voxlocal.domain.model.ModelCatalog
import app.voxlocal.domain.screen.ModelsScreenState
import app.voxlocal.domain.screen.modelsScreenState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ModelsViewModel(
    catalog: ModelCatalog,
) : ViewModel() {
    private val _state = MutableStateFlow(catalog.modelsScreenState())
    val state: StateFlow<ModelsScreenState> = _state.asStateFlow()
}
