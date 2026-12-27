package app.voxlocal.speech

import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import app.voxlocal.R
import app.voxlocal.VoxLocalApp
import app.voxlocal.domain.session.FailReason
import app.voxlocal.domain.session.SessionOrigin
import app.voxlocal.domain.session.StartRequest
import app.voxlocal.domain.session.StartResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A short-lived resumed activity. It exists so the microphone foreground service
 * can start while this app is visible, then it finishes so the other app and its
 * keyboard come back. It has its own task and does not join the notes app or the home screen.
 */
class BubbleMicActivity : ComponentActivity() {
    private var attempted = false

    override fun onResume() {
        super.onResume()
        if (attempted) return
        attempted = true
        val graph = (application as? VoxLocalApp)?.appGraph
        val dictation = graph?.dictation
        if (graph == null || dictation == null) {
            finishQuietly()
            return
        }
        if (!graph.microphoneGranted()) {
            PermissionNavigator.open(this)
            finishQuietly()
            return
        }
        lifecycleScope.launch {
            val armed = try {
                begin()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failed: Exception) {
                null
            }
            withContext(Dispatchers.Main.immediate) {
                when (armed) {
                    null -> Unit
                    else -> {
                        if (armed.foreground) {
                            dictation.acknowledgeMic(armed.sessionId)
                        } else {
                            graph.recorder?.startFailed(armed.sessionId)
                        }
                    }
                }
                finishQuietly()
            }
        }
    }

    private suspend fun begin(): Armed? {
        val graph = (application as? VoxLocalApp)?.appGraph ?: return null
        val dictation = graph.dictation ?: return null
        val result = dictation.start(
            StartRequest(
                origin = SessionOrigin.Bubble,
                permissionGranted = true,
                secretField = false,
                hasInputConnection = true,
            ),
        )
        val pending = dictation.pendingMic.value
        if (result !is StartResult.Accepted || pending == null || pending.origin != SessionOrigin.Bubble) {
            if (result is StartResult.Rejected && result.reason == FailReason.NotLoaded) {
                withContext(Dispatchers.Main.immediate) {
                    Toast.makeText(this@BubbleMicActivity, R.string.home_no_model_loaded, Toast.LENGTH_SHORT).show()
                }
            }
            return null
        }
        MicForegroundGate.arm(pending.sessionId)
        try {
            withContext(Dispatchers.Main.immediate) {
                val intent = Intent(this@BubbleMicActivity, RecorderService::class.java)
                    .putExtra(RecorderService.EXTRA_SESSION_ID, pending.sessionId)
                    .putExtra(RecorderService.EXTRA_CAP_SECONDS, pending.capSeconds)
                try {
                    startForegroundService(intent)
                } catch (security: SecurityException) {
                    MicForegroundGate.denied(pending.sessionId)
                } catch (rejected: IllegalStateException) {
                    MicForegroundGate.denied(pending.sessionId)
                }
            }
            return Armed(pending.sessionId, MicForegroundGate.await(pending.sessionId))
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) { graph.recorder?.startFailed(pending.sessionId) }
            throw cancelled
        }
    }

    private fun finishQuietly() {
        if (isFinishing) return
        finish()
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private class Armed(val sessionId: String, val foreground: Boolean)
}
