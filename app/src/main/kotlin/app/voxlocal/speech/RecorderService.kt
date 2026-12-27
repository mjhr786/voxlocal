package app.voxlocal.speech

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import app.voxlocal.AppLog
import app.voxlocal.LogCode
import app.voxlocal.VoxLocalApp
import app.voxlocal.domain.audio.CaptureBudget
import app.voxlocal.domain.audio.PcmStore
import app.voxlocal.domain.session.CloseReason
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The only owner of [android.media.AudioRecord].
 * A resumed activity starts it. [onStartCommand] returns [START_NOT_STICKY].
 */
class RecorderService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val closed = AtomicBoolean(false)
    private var capture: AudioCapture? = null
    private var focus: AudioFocus? = null
    private var consumer: Job? = null
    private var startedAtElapsedMs: Long = 0
    private var sessionId: String = ""
    private var reported = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getStringExtra(EXTRA_SESSION_ID).orEmpty()
        sessionId = id
        try {
            val foregroundType = if (Build.VERSION.SDK_INT >= 30) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                RECORDING_NOTIFICATION_ID,
                recordingNotification(this),
                foregroundType,
            )
        } catch (security: SecurityException) {
            failStart(id)
            return START_NOT_STICKY
        } catch (rejected: IllegalStateException) {
            // The API 31 rejection subclasses IllegalStateException and is absent before that API.
            failStart(id)
            return START_NOT_STICKY
        }
        val host = host()
        val pcm = pcm()
        if (host == null || pcm == null || id.isEmpty() || !host.expectsMic(id)) {
            MicForegroundGate.denied(id)
            stopForegroundAndSelf()
            return START_NOT_STICKY
        }
        MicForegroundGate.opened(id)
        val opened = openVoiceCapture(microphoneContext())
        if (opened == null) {
            scope.launch { host.startFailed(id) }
            stopForegroundAndSelf()
            return START_NOT_STICKY
        }
        AppLog.event(LogCode.CaptureOpened, mapOf("rate" to opened.sampleRateHz.toLong()))
        val capSeconds = intent?.getIntExtra(EXTRA_CAP_SECONDS, 60)?.coerceIn(1, 60) ?: 60
        val frames = Channel<ByteArray>(capacity = 64)
        val audio = AudioCapture(opened, frames)
        capture = audio
        val micFocus = AudioFocus(
            context = this,
            onLoss = { scope.launch { host.focusLost(id) } },
            onDuck = { AppLog.event(LogCode.CaptureDuck, mapOf("state" to "Duck")) },
        )
        focus = micFocus
        if (!micFocus.request()) {
            reported = true
            scope.launch { host.startFailed(id) }
            releaseHardware()
            stopForegroundAndSelf()
            return START_NOT_STICKY
        }
        host.registerCapture(object : CaptureControl {
            override fun close(reason: CloseReason) {
                requestFinish { host.captureClosed(id, elapsedMs(), reason) }
            }

            override fun release() {
                reported = true
                requestFinish { }
            }
        })
        scope.launch {
            host.micReady(id, opened.sampleRateHz)
            if (!host.isRecording(id)) {
                requestFinish { }
                return@launch
            }
            try {
                opened.record.startRecording()
            } catch (error: IllegalStateException) {
                host.audioFailed(id)
                requestFinish { }
                return@launch
            }
            if (opened.record.recordingState != android.media.AudioRecord.RECORDSTATE_RECORDING) {
                host.audioFailed(id)
                requestFinish { }
                return@launch
            }
            host.micOpened(id)
            startedAtElapsedMs = SystemClock.elapsedRealtime()
            audio.start(
                onOverrun = { requestFinish { host.audioOverrun(id) } },
                onReadError = { requestFinish { host.audioFailed(id) } },
            )
            consumer = launch { consume(host, pcm, id, opened, capSeconds, frames) }
            launch { watchCap(id, capSeconds) }
        }
        return START_NOT_STICKY
    }

    private suspend fun consume(
        host: RecorderHost,
        pcm: PcmStore,
        id: String,
        opened: OpenedCapture,
        capSeconds: Int,
        frames: Channel<ByteArray>,
    ) {
        val ceiling = CaptureBudget.byteCeiling(opened.sampleRateHz, capSeconds, opened.readSizeBytes)
        var total = 0L
        for (frame in frames) {
            if (closed.get()) break
            val elapsed = elapsedMs()
            if (elapsed >= capSeconds * 1_000L || total + frame.size > ceiling) {
                requestFinish { host.capReached(id, elapsedMs()) }
                break
            }
            pcm.append(id, frame)
            total += frame.size
        }
        AppLog.event(
            LogCode.CaptureClosed,
            mapOf("bytes" to total, "durationMs" to elapsedMs()),
        )
    }

    private suspend fun watchCap(id: String, capSeconds: Int) {
        val host = host() ?: return
        val limit = capSeconds * 1_000L
        while (!closed.get()) {
            if (elapsedMs() >= limit && startedAtElapsedMs != 0L) {
                requestFinish { host.capReached(id, elapsedMs()) }
                return
            }
            delay(100)
        }
    }

    private fun requestFinish(after: suspend () -> Unit) {
        if (!closed.compareAndSet(false, true)) return
        reported = true
        capture?.stop()
        scope.launch {
            capture?.joinReader()
            consumer?.join()
            try {
                after()
            } finally {
                releaseHardware()
                stopForegroundAndSelf()
            }
        }
    }

    private fun failStart(sessionId: String) {
        MicForegroundGate.denied(sessionId)
        val host = host()
        if (host != null && sessionId.isNotEmpty()) {
            scope.launch { host.startFailed(sessionId) }
        }
        stopForegroundAndSelf()
    }

    override fun onDestroy() {
        val host = host()
        val id = sessionId
        val duration = elapsedMs()
        val audio = capture
        if (!reported && id.isNotEmpty() && host != null) {
            reported = true
            closed.set(true)
            audio?.stop()
            scope.launch {
                audio?.joinReader()
                consumer?.join()
                host.abandoned(id, duration)
                releaseHardware()
            }
        } else {
            closed.set(true)
            audio?.stop()
            releaseHardware()
        }
        host?.registerCapture(null)
        super.onDestroy()
    }

    private fun releaseHardware() {
        focus?.abandon()
        focus = null
        capture?.release()
        capture = null
    }

    private fun stopForegroundAndSelf() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun elapsedMs(): Long {
        if (startedAtElapsedMs == 0L) return 0
        return (SystemClock.elapsedRealtime() - startedAtElapsedMs).coerceAtLeast(0)
    }

    private fun host(): RecorderHost? = (application as? VoxLocalApp)?.appGraph?.recorder

    private fun microphoneContext(): android.content.Context = captureContext(this, sessionId)

    private fun pcm(): PcmStore? = (application as? VoxLocalApp)?.appGraph?.pcm

    companion object {
        const val EXTRA_SESSION_ID = "sessionId"
        const val EXTRA_CAP_SECONDS = "capSeconds"
    }
}
