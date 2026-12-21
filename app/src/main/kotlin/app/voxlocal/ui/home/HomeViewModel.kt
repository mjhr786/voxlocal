package app.voxlocal.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.voxlocal.domain.screen.HomeScreenState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class HomeViewModel(
    activeModelName: Flow<String?> = flowOf(null),
) : ViewModel() {
    val state: StateFlow<HomeScreenState> = activeModelName
        .map { name -> HomeScreenState.Unavailable.copy(activeModelName = name) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HomeScreenState.Unavailable,
        )

    /** The recorder milestone starts audio. This shell does not. */
    fun onMicrophoneTapped() = Unit

    fun onCancelTapped() = Unit

    /** Copy writes the clipboard only when a transcript exists. */
    fun onCopyTapped() = Unit
}
