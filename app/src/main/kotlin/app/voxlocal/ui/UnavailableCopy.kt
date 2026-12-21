package app.voxlocal.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.voxlocal.R

@Composable
fun UnavailableCopy(
    downloadsAvailable: Boolean,
    transcriptionAvailable: Boolean,
) {
    if (!downloadsAvailable) {
        Text(
            text = stringResource(R.string.downloads_unavailable),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
    if (!transcriptionAvailable) {
        Text(
            text = stringResource(R.string.transcription_unavailable),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
