package app.voxlocal.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.voxlocal.R
import app.voxlocal.ui.openAccessibilitySettings
import app.voxlocal.ui.openOverlaySettings
import app.voxlocal.domain.audio.DurationCapPolicy
import app.voxlocal.domain.settings.Settings
import kotlin.math.roundToInt

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val engineVersion by viewModel.engineLabel.collectAsStateWithLifecycle()
    SettingsScreen(
        state = state,
        engineVersion = engineVersion,
        onTrailingSpace = viewModel::setTrailingSpace,
        onDurationCap = viewModel::setDurationCapSeconds,
        onOverlaySettings = { openOverlaySettings(context) },
        onAccessibilitySettings = { openAccessibilitySettings(context) },
    )
}

@Composable
fun SettingsScreen(
    state: Settings,
    engineVersion: String?,
    onTrailingSpace: (Boolean) -> Unit,
    onDurationCap: (Int) -> Unit,
    onOverlaySettings: () -> Unit = {},
    onAccessibilitySettings: () -> Unit = {},
) {
    var capDraft by rememberSaveable(state.durationCapSeconds) {
        mutableStateOf(state.durationCapSeconds)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_voice_input),
            style = MaterialTheme.typography.bodyLarge,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = state.trailingSpace,
                    role = Role.Switch,
                    onValueChange = onTrailingSpace,
                )
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_trailing_space),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.settings_trailing_space_support),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Switch(
                checked = state.trailingSpace,
                onCheckedChange = null,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.settings_duration),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.settings_duration_value, capDraft),
                style = MaterialTheme.typography.bodyLarge,
            )
            Slider(
                value = capDraft.toFloat(),
                onValueChange = { capDraft = it.roundToInt() },
                onValueChangeFinished = { onDurationCap(capDraft) },
                valueRange = DurationCapPolicy.MIN_SECONDS.toFloat()..DurationCapPolicy.ABSOLUTE_MAX_SECONDS.toFloat(),
                steps = DurationCapPolicy.ABSOLUTE_MAX_SECONDS - DurationCapPolicy.MIN_SECONDS - 1,
            )
            Text(
                text = stringResource(R.string.settings_duration_support),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(
            text = stringResource(R.string.settings_about),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.tagline),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = if (engineVersion.isNullOrEmpty()) {
                stringResource(R.string.settings_engine_unloaded)
            } else {
                stringResource(R.string.settings_engine_loaded, engineVersion)
            },
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = stringResource(R.string.settings_licenses),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = stringResource(R.string.settings_licenses_body),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = stringResource(R.string.settings_bubble),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = stringResource(R.string.settings_bubble_body),
            style = MaterialTheme.typography.bodyLarge,
        )
        Button(
            onClick = onOverlaySettings,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(R.string.action_overlay_settings))
        }
        Button(
            onClick = onAccessibilitySettings,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(R.string.action_accessibility_settings))
        }
        Text(
            text = stringResource(R.string.settings_privacy),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = stringResource(R.string.settings_privacy_body),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
