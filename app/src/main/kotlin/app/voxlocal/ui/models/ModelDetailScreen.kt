package app.voxlocal.ui.models

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.voxlocal.R
import app.voxlocal.domain.screen.ModelDetailScreenState
import app.voxlocal.ui.UnavailableCopy

@Composable
fun ModelDetailRoute(
    viewModel: ModelDetailViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ModelDetailScreen(
        state = state,
        onDownload = viewModel::onDownload,
        onPause = viewModel::onPause,
        onCancel = viewModel::onCancel,
        onActivate = viewModel::onActivate,
        onDelete = viewModel::onDelete,
    )
}

@Composable
fun ModelDetailScreen(
    state: ModelDetailScreenState,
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
        if (!state.hasModel) {
            Text(
                text = stringResource(R.string.model_detail_empty),
                style = MaterialTheme.typography.bodyLarge,
            )
        } else {
            Text(
                text = state.displayName.orEmpty(),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (state.fixture) {
                Text(
                    text = stringResource(R.string.models_fixture),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            val modelId = state.modelId
            if (modelId != null) {
                ModelTransferActions(
                    phase = state.phase,
                    bytesDownloaded = state.bytesDownloaded,
                    sizeBytes = state.sizeBytes ?: 0L,
                    onDownload = { onDownload(modelId) },
                    onPause = { onPause(modelId) },
                    onCancel = { onCancel(modelId) },
                    onActivate = { onActivate(modelId) },
                    onDelete = { onDelete(modelId) },
                )
            }
        }
        UnavailableCopy(
            downloadsAvailable = state.downloadsAvailable,
            transcriptionAvailable = state.transcriptionAvailable,
        )
        DetailRow(stringResource(R.string.model_detail_size), sizeValue(state))
        DetailRow(stringResource(R.string.model_detail_license), state.licenseName)
        DetailRow(stringResource(R.string.model_detail_language), state.language)
        DetailRow(stringResource(R.string.model_detail_memory), memoryValue(state))
    }
}

@Composable
private fun sizeValue(state: ModelDetailScreenState): String? {
    val size = state.sizeBytes ?: return null
    if (!state.hasModel) return null
    return stringResource(R.string.model_detail_bytes, size.toString())
}

@Composable
private fun memoryValue(state: ModelDetailScreenState): String? {
    if (!state.hasModel) return null
    val ram = state.minimumRamBytes
    if (state.fixture) return stringResource(R.string.model_detail_not_real)
    if (ram == null || ram == 0L) return stringResource(R.string.model_detail_not_measured)
    return stringResource(R.string.model_detail_bytes, ram.toString())
}

@Composable
private fun DetailRow(label: String, value: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, style = MaterialTheme.typography.titleMedium)
        Text(
            text = value ?: stringResource(R.string.model_detail_unavailable),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
