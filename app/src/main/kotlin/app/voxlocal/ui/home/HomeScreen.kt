package app.voxlocal.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.voxlocal.R
import app.voxlocal.domain.screen.HomePhase
import app.voxlocal.domain.screen.HomeScreenState
import app.voxlocal.domain.session.CloseReason
import app.voxlocal.domain.session.FailReason
import app.voxlocal.ui.UnavailableCopy

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    onSetup: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeScreen(
        state = state,
        onMicrophone = viewModel::onMicrophoneTapped,
        onCancel = viewModel::onCancelTapped,
        onCopy = viewModel::onCopyTapped,
        onSetup = onSetup,
    )
}

@Composable
fun HomeScreen(
    state: HomeScreenState,
    onMicrophone: () -> Unit,
    onCancel: () -> Unit,
    onCopy: () -> Unit,
    onSetup: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = phaseLabel(state.phase),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = state.activeModelName ?: stringResource(R.string.home_no_model),
            style = MaterialTheme.typography.bodyLarge,
        )
        val failure = state.failure?.let { failureText(it) }
        if (failure != null) {
            Text(
                text = failure,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
            )
        }
        state.remainingSeconds?.let { seconds ->
            Text(
                text = stringResource(R.string.home_remaining, seconds),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Button(
            onClick = onMicrophone,
            enabled = microphoneEnabled(state),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_mic),
                    contentDescription = stringResource(
                        if (state.transcriptionAvailable) {
                            R.string.microphone_content
                        } else {
                            R.string.microphone_unavailable
                        },
                    ),
                )
                Text(
                    text = stringResource(
                        if (state.phase == HomePhase.Recording) {
                            R.string.action_stop
                        } else {
                            R.string.action_microphone
                        },
                    ),
                )
            }
        }
        OutlinedButton(
            onClick = onCancel,
            enabled = cancelEnabled(state.phase),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(R.string.action_cancel))
        }
        keptNote(state.closeReason)?.let { note ->
            Text(text = note, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            text = state.deliveredText.ifEmpty { stringResource(R.string.home_no_text) },
            style = MaterialTheme.typography.bodyLarge,
        )
        TextButton(
            onClick = onCopy,
            enabled = state.deliveredText.isNotEmpty(),
        ) {
            Text(text = stringResource(R.string.action_copy))
        }
        UnavailableCopy(
            downloadsAvailable = state.downloadsAvailable,
            transcriptionAvailable = state.transcriptionAvailable,
        )
        TextButton(onClick = onSetup) {
            Text(text = stringResource(R.string.action_setup))
        }
    }
}

private fun microphoneEnabled(state: HomeScreenState): Boolean {
    if (!state.transcriptionAvailable) return false
    return when (state.phase) {
        HomePhase.Idle,
        HomePhase.Recording,
        HomePhase.Completed,
        HomePhase.Cancelled,
        HomePhase.Failed,
        -> true
        HomePhase.Starting,
        HomePhase.Stopping,
        HomePhase.Transcribing,
        HomePhase.Polishing,
        HomePhase.Persisting,
        HomePhase.Inserting,
        -> false
    }
}

private fun cancelEnabled(phase: HomePhase): Boolean = when (phase) {
    HomePhase.Starting,
    HomePhase.Recording,
    HomePhase.Stopping,
    HomePhase.Transcribing,
    HomePhase.Polishing,
    -> true
    HomePhase.Idle,
    HomePhase.Persisting,
    HomePhase.Inserting,
    HomePhase.Completed,
    HomePhase.Cancelled,
    HomePhase.Failed,
    -> false
}

@Composable
private fun failureText(reason: FailReason): String = when (reason) {
    FailReason.NoPermission -> stringResource(R.string.home_need_permission)
    FailReason.SecretField -> stringResource(R.string.home_secret_field)
    FailReason.Busy -> stringResource(R.string.home_busy)
    FailReason.NotLoaded -> stringResource(R.string.home_no_model_loaded)
    FailReason.NoSpeech, FailReason.Empty -> stringResource(R.string.home_no_speech)
    FailReason.Interrupted -> stringResource(R.string.home_interrupted)
    FailReason.AudioInit -> stringResource(R.string.home_audio_init)
    FailReason.AudioOverrun -> stringResource(R.string.home_overrun)
    FailReason.Engine -> stringResource(R.string.home_engine)
}

@Composable
private fun keptNote(reason: CloseReason?): String? = when (reason) {
    CloseReason.FocusLost, CloseReason.Interrupted -> stringResource(R.string.home_focus_kept)
    CloseReason.UserStop, CloseReason.Cap, null -> null
}

@Composable
private fun phaseLabel(phase: HomePhase): String = when (phase) {
    HomePhase.Idle -> stringResource(R.string.home_phase_idle)
    HomePhase.Starting -> stringResource(R.string.home_phase_starting)
    HomePhase.Recording -> stringResource(R.string.home_phase_recording)
    HomePhase.Stopping -> stringResource(R.string.home_phase_stopping)
    HomePhase.Transcribing -> stringResource(R.string.home_phase_transcribing)
    HomePhase.Polishing -> stringResource(R.string.home_phase_polishing)
    HomePhase.Persisting -> stringResource(R.string.home_phase_saving)
    HomePhase.Inserting -> stringResource(R.string.home_phase_saving)
    HomePhase.Completed -> stringResource(R.string.home_phase_done)
    HomePhase.Cancelled -> stringResource(R.string.home_phase_cancelled)
    HomePhase.Failed -> stringResource(R.string.home_phase_failed)
}
