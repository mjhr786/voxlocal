package app.voxlocal.ui.models

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.voxlocal.R
import app.voxlocal.domain.model.formatStorageSize
import app.voxlocal.domain.screen.ModelTransferPhase

@Composable
fun ModelTransferActions(
    phase: ModelTransferPhase,
    bytesDownloaded: Long,
    sizeBytes: Long,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    onActivate: () -> Unit,
    onDelete: () -> Unit,
    activeMessage: Int = R.string.model_download_in_use,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when (phase) {
            ModelTransferPhase.Unavailable -> Unit
            ModelTransferPhase.NotDownloaded -> {
                TextButton(onClick = onDownload) {
                    Text(text = stringResource(R.string.action_download))
                }
            }
            ModelTransferPhase.Failed -> {
                Text(
                    text = stringResource(R.string.model_download_failed),
                    style = MaterialTheme.typography.bodyLarge,
                )
                TextButton(onClick = onDownload) {
                    Text(text = stringResource(R.string.action_download))
                }
            }
            ModelTransferPhase.Queued -> {
                Text(
                    text = stringResource(R.string.model_download_starting),
                    style = MaterialTheme.typography.bodyLarge,
                )
                TextButton(onClick = onCancel) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
            ModelTransferPhase.Downloading -> {
                Text(
                    text = stringResource(
                        R.string.model_download_progress,
                        formatStorageSize(bytesDownloaded),
                        formatStorageSize(sizeBytes),
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                )
                TextButton(onClick = onPause) {
                    Text(text = stringResource(R.string.action_pause))
                }
                TextButton(onClick = onCancel) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
            ModelTransferPhase.Paused -> {
                Text(
                    text = stringResource(R.string.model_download_paused),
                    style = MaterialTheme.typography.bodyLarge,
                )
                TextButton(onClick = onDownload) {
                    Text(text = stringResource(R.string.action_resume))
                }
                TextButton(onClick = onCancel) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
            ModelTransferPhase.Verifying -> {
                Text(
                    text = stringResource(R.string.model_download_checking),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            ModelTransferPhase.Downloaded -> {
                Text(
                    text = stringResource(R.string.model_download_ready),
                    style = MaterialTheme.typography.bodyLarge,
                )
                TextButton(onClick = onActivate) {
                    Text(text = stringResource(R.string.action_use_model))
                }
                TextButton(onClick = onDelete) {
                    Text(text = stringResource(R.string.action_delete))
                }
            }
            ModelTransferPhase.Active -> {
                Text(
                    text = stringResource(activeMessage),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}
