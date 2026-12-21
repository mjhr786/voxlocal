package app.voxlocal.ui.history

import androidx.lifecycle.ViewModel
import app.voxlocal.domain.screen.HistoryScreenState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class HistoryViewModel : ViewModel() {
    private val _state = MutableStateFlow(HistoryScreenState.Empty)
    val state: StateFlow<HistoryScreenState> = _state.asStateFlow()

    /** No history rows exist until a transcript is stored. */
    fun onDeleteAll() = Unit
}
