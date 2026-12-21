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
    ModelDetailScreen(state = state)
}

@Composable
fun ModelDetailScreen(
    state: ModelDetailScreenState,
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
        }
        UnavailableCopy(
            downloadsAvailable = state.downloadsAvailable,
            transcriptionAvailable = state.transcriptionAvailable,
        )
        DetailRow(stringResource(R.string.model_detail_size))
        DetailRow(stringResource(R.string.model_detail_license))
        DetailRow(stringResource(R.string.model_detail_language))
        DetailRow(stringResource(R.string.model_detail_memory))
    }
}

@Composable
private fun DetailRow(label: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(R.string.model_detail_unavailable),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
