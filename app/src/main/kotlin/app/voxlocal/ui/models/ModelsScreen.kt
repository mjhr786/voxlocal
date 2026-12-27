package app.voxlocal.ui.models

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.voxlocal.R
import app.voxlocal.domain.screen.ModelsScreenState
import app.voxlocal.ui.UnavailableCopy

@Composable
fun ModelsRoute(
    viewModel: ModelsViewModel,
    onOpenDetail: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ModelsScreen(
        state = state,
        onOpenDetail = onOpenDetail,
        onDownload = viewModel::onDownload,
        onPause = viewModel::onPause,
        onCancel = viewModel::onCancel,
        onActivate = viewModel::onActivate,
        onDelete = viewModel::onDelete,
    )
}

@Composable
fun ModelsScreen(
    state: ModelsScreenState,
    onOpenDetail: () -> Unit,
    onDownload: (String) -> Unit = {},
    onPause: (String) -> Unit = {},
    onCancel: (String) -> Unit = {},
    onActivate: (String) -> Unit = {},
    onDelete: (String) -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.models_speech),
            style = MaterialTheme.typography.titleLarge,
        )
        if (state.speech.isEmpty()) {
            Text(
                text = stringResource(R.string.models_speech_empty),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        state.speech.forEach { row ->
            Text(
                text = row.displayName,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (row.fixture) {
                Text(
                    text = stringResource(R.string.models_fixture),
                    style = MaterialTheme.typography.bodyLarge,
                )
            } else {
                ModelTransferActions(
                    phase = row.phase,
                    bytesDownloaded = row.bytesDownloaded,
                    sizeBytes = row.sizeBytes,
                    onDownload = { onDownload(row.id) },
                    onPause = { onPause(row.id) },
                    onCancel = { onCancel(row.id) },
                    onActivate = { onActivate(row.id) },
                    onDelete = { onDelete(row.id) },
                )
            }
        }
        UnavailableCopy(
            downloadsAvailable = state.downloadsAvailable,
            transcriptionAvailable = state.transcriptionAvailable,
        )
        Text(
            text = stringResource(R.string.models_polish),
            style = MaterialTheme.typography.titleLarge,
        )
        if (state.polish.isEmpty()) {
            Text(
                text = stringResource(R.string.models_polish_unavailable),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        state.polish.forEach { row ->
            Text(
                text = row.displayName,
                style = MaterialTheme.typography.bodyLarge,
            )
            ModelTransferActions(
                phase = row.phase,
                bytesDownloaded = row.bytesDownloaded,
                sizeBytes = row.sizeBytes,
                onDownload = { onDownload(row.id) },
                onPause = { onPause(row.id) },
                onCancel = { onCancel(row.id) },
                onActivate = { onActivate(row.id) },
                onDelete = { onDelete(row.id) },
                activeMessage = R.string.model_polish_in_use,
            )
        }
        TextButton(onClick = onOpenDetail) {
            Text(text = stringResource(R.string.action_model_detail))
        }
    }
}
