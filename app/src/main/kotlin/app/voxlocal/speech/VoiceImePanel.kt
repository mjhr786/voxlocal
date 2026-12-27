package app.voxlocal.speech

import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.voxlocal.R
import app.voxlocal.domain.screen.HomePhase
import app.voxlocal.domain.session.DictationState
import app.voxlocal.domain.session.FailReason

/**
 * A keyboard window measures its strip with no maximum height.
 * [verticalScroll] refuses that, and the strip then draws nothing.
 * Both bounds stay finite so the Microphone control stays on screen.
 */
internal val VoiceImeStripMinHeight = 240.dp
internal val VoiceImeStripMaxHeight = 360.dp

@Composable
internal fun VoiceImePanel(
    state: DictationState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onCancel: () -> Unit,
    onCopy: (String) -> Unit,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = VoiceImeStripMinHeight, max = VoiceImeStripMaxHeight)
            .background(colorResource(R.color.window_background))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
        Text(text = voicePhaseLabel(state.phase), style = MaterialTheme.typography.bodyLarge)
        val remaining = state.remainingSeconds
        if (state.phase == HomePhase.Recording && remaining != null) {
            Text(text = stringResource(R.string.home_remaining, remaining))
        }
        val failure = state.failure
        if (failure != null) Text(text = voiceFailure(failure))
        if (state.deliveredText.isNotEmpty()) Text(text = state.deliveredText)
        if (state.phase == HomePhase.Recording) {
            Button(onClick = onStop, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(R.string.action_stop))
            }
        } else {
            Button(
                onClick = onStart,
                enabled = voiceCanStart(state.phase),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(R.string.action_microphone))
            }
        }
        Button(
            onClick = onCancel,
            enabled = voiceCanCancel(state.phase),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(R.string.action_cancel))
        }
        if (state.phase == HomePhase.Completed && state.deliveredText.isNotEmpty()) {
            Button(onClick = { onCopy(state.deliveredText) }, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(R.string.action_copy))
            }
        }
        Button(
            onClick = {
                context.getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(R.string.action_switch_input))
        }
    }
}

@Composable
private fun voicePhaseLabel(phase: HomePhase): String = when (phase) {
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

@Composable
private fun voiceFailure(reason: FailReason): String = when (reason) {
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

private fun voiceCanStart(phase: HomePhase): Boolean = when (phase) {
    HomePhase.Idle, HomePhase.Completed, HomePhase.Cancelled, HomePhase.Failed -> true
    else -> false
}

private fun voiceCanCancel(phase: HomePhase): Boolean = when (phase) {
    HomePhase.Starting,
    HomePhase.Recording,
    HomePhase.Stopping,
    HomePhase.Transcribing,
    HomePhase.Polishing,
    -> true
    else -> false
}
