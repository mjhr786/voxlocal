package app.voxlocal.data.download

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import app.voxlocal.AppLog
import app.voxlocal.LogCode
import app.voxlocal.VoxLocalApp
import app.voxlocal.domain.model.ModelId
import kotlin.coroutines.cancellation.CancellationException

/**
 * Unattended resume. This is not the transfer the user is watching.
 * A stop leaves the partial in place and does not start the data-sync service.
 */
class DownloadResumeWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val raw = inputData.getString(EXTRA_MODEL_ID) ?: return Result.failure()
        val modelId = try {
            ModelId(raw)
        } catch (_: IllegalArgumentException) {
            return Result.failure()
        }
        val runtime = (applicationContext as? VoxLocalApp)?.appGraph?.downloads ?: return Result.failure()
        showForeground(modelId.value, 0L, null)
        return try {
            runtime.executor.run(modelId, pauseOnCancel = true) { bytes, total ->
                showForeground(modelId.value, bytes, total)
            }
            Result.success()
        } catch (cancelled: CancellationException) {
            if (!DownloadLocks.isHandoff(modelId.value)) {
                runtime.executor.pauseKeepingPartial(modelId)
            }
            throw cancelled
        }
    }

    override fun onStopped() {
        super.onStopped()
        val reason = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) stopReason else -1
        val fields = mutableMapOf<String, Any>("reason" to reason.toLong())
        inputData.getString(EXTRA_MODEL_ID)?.let { fields["modelId"] = it }
        AppLog.event(LogCode.DownloadStopped, fields)
    }

    private suspend fun showForeground(modelId: String, bytes: Long, total: Long?) {
        try {
            setForeground(
                ForegroundInfo(
                    DOWNLOAD_NOTIFICATION_ID,
                    downloadNotification(applicationContext, modelId, bytes, total),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                ),
            )
        } catch (security: SecurityException) {
            AppLog.event(LogCode.DownloadStopped, mapOf("modelId" to modelId, "reason" to -1L))
        } catch (rejected: IllegalStateException) {
            AppLog.event(LogCode.DownloadStopped, mapOf("modelId" to modelId, "reason" to -1L))
        }
    }
}
