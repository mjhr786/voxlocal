package app.voxlocal.ui.home

import androidx.lifecycle.ViewModel
import app.voxlocal.domain.screen.HomeScreenState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class HomeViewModel : ViewModel() {
    private val _state = MutableStateFlow(HomeScreenState.Unavailable)
    val state: StateFlow<HomeScreenState> = _state.asStateFlow()

    /** The recorder milestone starts audio. This shell does not. */
    fun onMicrophoneTapped() = Unit

    fun onCancelTapped() = Unit

    /** Copy writes the clipboard only when a transcript exists. */
    fun onCopyTapped() = Unit
}
