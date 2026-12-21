package app.voxlocal.ui.models

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.voxlocal.domain.model.DownloadJob
import app.voxlocal.domain.model.ModelCatalog
import app.voxlocal.domain.screen.ModelDetailScreenState
import app.voxlocal.domain.screen.modelDetailState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

class ModelDetailViewModel(
    catalog: ModelCatalog,
    jobs: Flow<List<DownloadJob>> = flowOf(emptyList()),
    private val commands: ModelCommands = ModelCommands(),
) : ViewModel() {
    private val _state = MutableStateFlow(catalog.modelDetailState())
    val state: StateFlow<ModelDetailScreenState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            jobs.collect { _state.value = catalog.modelDetailState(it) }
        }
    }

    fun onDownload(id: String) {
        viewModelScope.launch { commands.download(id) }
    }

    fun onPause(id: String) = commands.pause(id)

    fun onCancel(id: String) = commands.cancel(id)

    fun onActivate(id: String) {
        viewModelScope.launch { commands.activate(id) }
    }

    fun onDelete(id: String) {
        viewModelScope.launch { commands.delete(id) }
    }
}
