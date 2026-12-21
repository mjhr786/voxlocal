package app.voxlocal.data.download

import android.content.Context
import android.content.Intent
import androidx.work.WorkManager
import app.voxlocal.AppLog
import app.voxlocal.LogCode
import app.voxlocal.domain.download.TransferSignal
import app.voxlocal.domain.model.ModelId
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * The user is watching this transfer.
 * Unique work is cancelled first, and the service starts only after that cancel finishes.
 */
class InteractiveDownload(
    private val context: Context,
) {
    suspend fun watch(modelId: ModelId) {
        DownloadLocks.beginHandoff(modelId.value)
        try {
            val operation = WorkManager.getInstance(context).cancelUniqueWork(workName(modelId))
            suspendCancellableCoroutine { continuation ->
                operation.result.addListener(
                    { if (continuation.isActive) continuation.resume(Unit) },
                    context.mainExecutor,
                )
            }
            context.startForegroundService(transferIntent(context, modelId))
        } catch (thrown: Throwable) {
            DownloadLocks.endHandoff(modelId.value)
            if (thrown is SecurityException || thrown is IllegalStateException) {
                logRejected(modelId)
            }
            throw thrown
        }
    }

    fun signal(modelId: ModelId, which: TransferSignal) {
        val action = when (which) {
            TransferSignal.Pause -> ACTION_PAUSE
            TransferSignal.Cancel -> ACTION_CANCEL
        }
        try {
            context.startForegroundService(transferIntent(context, modelId).setAction(action))
        } catch (_: SecurityException) {
            logRejected(modelId)
        } catch (_: IllegalStateException) {
            logRejected(modelId)
        }
    }
}

private fun logRejected(modelId: ModelId) {
    AppLog.event(
        LogCode.DownloadStopped,
        mapOf("modelId" to modelId.value, "state" to "Rejected"),
    )
}

internal fun transferIntent(context: Context, modelId: ModelId): Intent =
    Intent(context, ModelDownloadService::class.java)
        .setAction(ACTION_TRANSFER)
        .putExtra(EXTRA_MODEL_ID, modelId.value)
