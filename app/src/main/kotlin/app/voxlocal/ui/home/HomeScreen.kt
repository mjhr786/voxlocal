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
        Button(
            onClick = onMicrophone,
            enabled = state.transcriptionAvailable,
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
                    contentDescription = stringResource(R.string.microphone_unavailable),
                )
                Text(text = stringResource(R.string.action_microphone))
            }
        }
        OutlinedButton(
            onClick = onCancel,
            enabled = state.phase != HomePhase.Idle,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(R.string.action_cancel))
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

@Composable
private fun phaseLabel(phase: HomePhase): String = when (phase) {
    HomePhase.Idle -> stringResource(R.string.home_phase_idle)
}
