package app.voxlocal.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.voxlocal.domain.history.HistoryId
import app.voxlocal.domain.history.HistoryRepository
import app.voxlocal.domain.history.TranscriptClipboard
import app.voxlocal.domain.screen.HistoryListItem
import app.voxlocal.domain.screen.HistoryScreenState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class HistoryViewModel(
    private val history: HistoryRepository? = null,
    private val clipboard: TranscriptClipboard? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(HistoryScreenState.Empty)
    val state: StateFlow<HistoryScreenState> = _state.asStateFlow()

    init {
        val repository = history
        if (repository != null) {
            viewModelScope.launch {
                repository.observeAll().collect { entries ->
                    _state.value = HistoryScreenState(
                        entryCount = entries.size,
                        entries = entries.map { entry ->
                            HistoryListItem(id = entry.id.value, deliveredText = entry.deliveredText)
                        },
                    )
                }
            }
        }
    }

    fun onDeleteAll() {
        val repository = history ?: return
        viewModelScope.launch { repository.deleteAll() }
    }

    fun onDelete(id: String) {
        val repository = history ?: return
        viewModelScope.launch { repository.delete(HistoryId(id)) }
    }

    fun onCopy(text: String) {
        if (text.isEmpty()) return
        clipboard?.copy(text)
    }
}
