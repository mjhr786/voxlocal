package app.voxlocal.speech

import android.content.AttributionSource
import android.content.Intent
import android.os.Build
import android.os.RemoteException
import android.speech.ModelDownloadListener
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import app.voxlocal.VoxLocalApp
import app.voxlocal.domain.session.FailReason
import app.voxlocal.domain.session.SessionOrigin
import app.voxlocal.domain.session.StartRequest
import app.voxlocal.domain.session.StartResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Bound by the platform. It stores the callback and starts the visible panel.
 * It does not open the microphone and it does not start a download.
 */
class AppRecognitionService : RecognitionService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onStartListening(recognizerIntent: Intent, listener: Callback) {
        val graph = (application as? VoxLocalApp)?.appGraph
        val dictation = graph?.dictation
        if (graph == null || dictation == null) {
            reject(listener, SpeechRecognizer.ERROR_CLIENT)
            return
        }
        if (!graph.microphoneGranted()) {
            reject(listener, SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
            PermissionNavigator.open(this)
            return
        }
        scope.launch {
            val result = dictation.start(
                StartRequest(
                    origin = SessionOrigin.RecognitionService,
                    permissionGranted = true,
                    secretField = false,
                    hasInputConnection = true,
                ),
            )
            if (result is StartResult.Rejected) {
                reject(listener, recognitionError(result.reason))
                if (result.reason == FailReason.NoPermission) PermissionNavigator.open(this@AppRecognitionService)
                return@launch
            }
            val pending = dictation.pendingMic.value
            if (pending == null || pending.origin != SessionOrigin.RecognitionService) {
                reject(listener, SpeechRecognizer.ERROR_CLIENT)
                return@launch
            }
            val opened = withContext(Dispatchers.Main) {
                openPanel(pending.sessionId)
            }
            if (!opened) {
                reject(listener, SpeechRecognizer.ERROR_CLIENT)
                graph.recorder?.startFailed(pending.sessionId)
                return@launch
            }
            graph.speechBridge.attachCallback(pending.sessionId, listener)
            rememberAttribution(pending.sessionId, listener)
        }
    }

    override fun onCancel(listener: Callback) {
        val dictation = (application as? VoxLocalApp)?.appGraph?.dictation ?: return
        scope.launch { dictation.callerAbandoned() }
    }

    override fun onStopListening(listener: Callback) {
        val dictation = (application as? VoxLocalApp)?.appGraph?.dictation ?: return
        scope.launch { dictation.stop() }
    }

    override fun onTriggerModelDownload(recognizerIntent: Intent) = Unit

    override fun onTriggerModelDownload(recognizerIntent: Intent, attributionSource: AttributionSource) = Unit

    override fun onTriggerModelDownload(
        recognizerIntent: Intent,
        attributionSource: AttributionSource,
        listener: ModelDownloadListener,
    ) {
        if (Build.VERSION.SDK_INT < 34) return
        listener.onError(SpeechRecognizer.ERROR_CLIENT)
    }

    private fun openPanel(sessionId: String): Boolean {
        val panel = Intent(this, VoiceInputActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(VoiceInputActivity.EXTRA_SESSION_ID, sessionId)
        return try {
            startActivity(panel)
            true
        } catch (security: SecurityException) {
            false
        } catch (rejected: RuntimeException) {
            false
        }
    }

    private fun reject(listener: Callback, code: Int) {
        try {
            listener.error(code)
        } catch (dead: RemoteException) {
            // The caller is already gone.
        }
    }
}
