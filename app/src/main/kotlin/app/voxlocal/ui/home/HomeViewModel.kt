package app.voxlocal.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.voxlocal.domain.history.TranscriptClipboard
import app.voxlocal.domain.screen.HomePhase
import app.voxlocal.domain.screen.HomeScreenState
import app.voxlocal.domain.session.DictationCoordinator
import app.voxlocal.domain.session.DictationState
import app.voxlocal.domain.session.SessionOrigin
import app.voxlocal.domain.session.StartRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(
    activeModelName: Flow<String?> = flowOf(null),
    private val dictation: DictationCoordinator? = null,
    private val microphoneGranted: () -> Boolean = { false },
    private val clipboard: TranscriptClipboard? = null,
) : ViewModel() {
    val state: StateFlow<HomeScreenState> = if (dictation == null) {
        activeModelName
            .map { name -> HomeScreenState.Unavailable.copy(activeModelName = name) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = HomeScreenState.Unavailable,
            )
    } else {
        combine(activeModelName, dictation.state) { name, session ->
            session.toScreen(name)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DictationState.Idle.toScreen(null),
        )
    }

    fun onMicrophoneTapped() {
        val session = dictation ?: return
        viewModelScope.launch {
            when (session.state.value.phase) {
                HomePhase.Recording -> session.stop()
                HomePhase.Idle,
                HomePhase.Completed,
                HomePhase.Cancelled,
                HomePhase.Failed,
                -> session.start(
                    StartRequest(
                        origin = SessionOrigin.InApp,
                        permissionGranted = microphoneGranted(),
                        secretField = false,
                        hasInputConnection = true,
                    ),
                )
                HomePhase.Starting,
                HomePhase.Stopping,
                HomePhase.Transcribing,
                HomePhase.Polishing,
                HomePhase.Persisting,
                HomePhase.Inserting,
                -> Unit
            }
        }
    }

    fun onCancelTapped() {
        val session = dictation ?: return
        viewModelScope.launch { session.cancel() }
    }

    fun onCopyTapped() {
        val text = state.value.deliveredText
        if (text.isEmpty()) return
        clipboard?.copy(text)
    }
}

private fun DictationState.toScreen(activeModelName: String?) = HomeScreenState(
    phase = phase,
    activeModelName = activeModelName,
    deliveredText = deliveredText,
    downloadsAvailable = false,
    transcriptionAvailable = true,
    remainingSeconds = remainingSeconds,
    failure = failure,
    closeReason = closeReason,
)
