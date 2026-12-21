package app.voxlocal.data.download

import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.ServiceCompat
import app.voxlocal.VoxLocalApp
import app.voxlocal.domain.model.ModelId
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch

/**
 * Interactive transfer. The socket is not opened before [startForeground].
 * [onStartCommand] returns [START_NOT_STICKY]. Process death is recovered by startup repair.
 */
class ModelDownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pauses = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var transfer: Job? = null
    private val timedOut = AtomicBoolean(false)

    @Volatile private var activeModel: String? = null
    @Volatile private var incomplete = false
    @Volatile private var resumeOnDestroy = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val raw = intent?.getStringExtra(EXTRA_MODEL_ID)
        try {
            ServiceCompat.startForeground(
                this,
                DOWNLOAD_NOTIFICATION_ID,
                downloadNotification(this, raw.orEmpty(), 0L, null),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } catch (security: SecurityException) {
            stopSelf()
            return START_NOT_STICKY
        } catch (rejected: IllegalStateException) {
            stopSelf()
            return START_NOT_STICKY
        }
        val runtime = (application as? VoxLocalApp)?.appGraph?.downloads
        val modelId = raw?.let(::parseId)
        if (runtime == null || modelId == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_CANCEL -> {
                resumeOnDestroy = false
                val running = transfer
                scope.launch {
                    running?.cancelAndJoin()
                    runtime.coordinator.cancel(modelId)
                    incomplete = false
                    stopSelf()
                }
            }
            ACTION_PAUSE -> {
                resumeOnDestroy = false
                val running = transfer
                scope.launch {
                    running?.cancelAndJoin()
                    runtime.executor.pauseKeepingPartial(modelId)
                    incomplete = false
                    stopSelf()
                }
            }
            else -> startTransfer(runtime, modelId)
        }
        return START_NOT_STICKY
    }

    private fun startTransfer(runtime: DownloadRuntime, modelId: ModelId) {
        activeModel = modelId.value
        incomplete = true
        resumeOnDestroy = true
        transfer = scope.launch {
            try {
                val ready = runtime.executor.run(modelId, pauseOnCancel = false) { bytes, total ->
                    val manager = getSystemService(NotificationManager::class.java)
                    manager?.notify(
                        DOWNLOAD_NOTIFICATION_ID,
                        downloadNotification(this@ModelDownloadService, modelId.value, bytes, total),
                    )
                }
                if (ready) runtime.coordinator.activate(modelId)
            } finally {
                incomplete = false
                if (!timedOut.get()) stopSelf()
            }
        }
    }

    override fun onTimeout(startId: Int) {
        pauseForTimeout()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        pauseForTimeout()
    }

    private fun pauseForTimeout() {
        if (!timedOut.compareAndSet(false, true)) return
        resumeOnDestroy = false
        incomplete = false
        val raw = activeModel
        transfer?.cancel()
        val runtime = (application as? VoxLocalApp)?.appGraph?.downloads
        val modelId = raw?.let(::parseId)
        if (runtime == null || modelId == null) {
            stopSelf()
            return
        }
        pauses.launch {
            runtime.executor.pauseKeepingPartial(modelId)
            stopSelf()
        }
    }

    override fun onDestroy() {
        val raw = activeModel
        val stillRunning = incomplete && resumeOnDestroy
        transfer?.cancel()
        scope.cancel()
        if (stillRunning && raw != null) {
            parseId(raw)?.let { WorkManagerResume(this).schedule(it) }
        }
        super.onDestroy()
    }

    private fun parseId(raw: String): ModelId? =
        try {
            ModelId(raw)
        } catch (_: IllegalArgumentException) {
            null
        }
}
