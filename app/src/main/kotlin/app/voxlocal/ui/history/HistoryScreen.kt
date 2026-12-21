package app.voxlocal.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.voxlocal.R
import app.voxlocal.domain.screen.HistoryScreenState

@Composable
fun HistoryRoute(
    viewModel: HistoryViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HistoryScreen(
        state = state,
        onDeleteAll = viewModel::onDeleteAll,
        onDelete = viewModel::onDelete,
        onCopy = viewModel::onCopy,
    )
}

@Composable
fun HistoryScreen(
    state: HistoryScreenState,
    onDeleteAll: () -> Unit,
    onDelete: (String) -> Unit = {},
    onCopy: (String) -> Unit = {},
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.entryCount == 0) {
            Text(
                text = stringResource(R.string.history_empty),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        state.entries.forEach { entry ->
            Text(
                text = entry.deliveredText,
                style = MaterialTheme.typography.bodyLarge,
            )
            TextButton(onClick = { onCopy(entry.deliveredText) }) {
                Text(text = stringResource(R.string.action_copy))
            }
            TextButton(onClick = { onDelete(entry.id) }) {
                Text(text = stringResource(R.string.action_delete))
            }
        }
        TextButton(
            onClick = { confirming = true },
            enabled = state.canDeleteAll,
        ) {
            Text(text = stringResource(R.string.action_delete_all))
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(text = stringResource(R.string.history_delete_title)) },
            text = { Text(text = stringResource(R.string.history_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        onDeleteAll()
                    },
                ) {
                    Text(text = stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) {
                    Text(text = stringResource(R.string.action_keep))
                }
            },
        )
    }
}
