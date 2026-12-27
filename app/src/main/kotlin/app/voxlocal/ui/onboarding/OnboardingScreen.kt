package app.voxlocal.ui.onboarding

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.voxlocal.R
import app.voxlocal.ui.openAccessibilitySettings
import app.voxlocal.ui.openOverlaySettings

@Composable
fun OnboardingRoute(
    viewModel: OnboardingViewModel,
) {
    val context = LocalContext.current
    OnboardingScreen(
        onContinue = viewModel::finish,
        onVoiceSettings = { openVoiceInputSettings(context) },
        onKeyboardSettings = { openInputMethodSettings(context) },
        onOverlaySettings = { openOverlaySettings(context) },
        onAccessibilitySettings = { openAccessibilitySettings(context) },
    )
}

@Composable
fun OnboardingScreen(
    onContinue: () -> Unit,
    onVoiceSettings: () -> Unit = {},
    onKeyboardSettings: () -> Unit = {},
    onOverlaySettings: () -> Unit = {},
    onAccessibilitySettings: () -> Unit = {},
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = stringResource(R.string.tagline),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.onboarding_body),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(R.string.onboarding_microphone),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(R.string.onboarding_voice_input),
                style = MaterialTheme.typography.bodyLarge,
            )
            Button(
                onClick = onVoiceSettings,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(R.string.action_voice_input_settings))
            }
            Text(
                text = stringResource(R.string.onboarding_keyboard),
                style = MaterialTheme.typography.bodyLarge,
            )
            Button(
                onClick = onKeyboardSettings,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(R.string.action_keyboard_settings))
            }
            Text(
                text = stringResource(R.string.onboarding_gboard),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(R.string.onboarding_bubble),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(R.string.onboarding_bubble_access),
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
            Button(
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(R.string.action_continue))
            }
        }
    }
}

internal fun openInputMethodSettings(context: Context) {
    val intent = Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)
    if (intent.resolveActivity(context.packageManager) == null) return
    try {
        context.startActivity(intent)
    } catch (missing: ActivityNotFoundException) {
        // This device has no keyboard settings page.
    }
}

internal fun openVoiceInputSettings(context: Context) {
    val intent = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
    if (intent.resolveActivity(context.packageManager) == null) return
    try {
        context.startActivity(intent)
    } catch (missing: ActivityNotFoundException) {
        // This device has no voice-input settings page.
    }
}
