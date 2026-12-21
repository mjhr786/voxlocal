package app.voxlocal

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.voxlocal.domain.session.DictationCoordinator
import app.voxlocal.domain.session.PendingMic
import app.voxlocal.domain.session.SessionOrigin
import app.voxlocal.speech.RecorderService
import app.voxlocal.ui.AppNavHost
import app.voxlocal.ui.theme.VoxLocalTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var stopped = false
    private var startedSession: String? = null
    private var explanation: AlertDialog? = null

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        // Denial does not block the screen. The download service still calls startForeground.
    }

    private val microphonePermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        // A grant does not start recording. The user taps Microphone again.
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermission()
        val graph = (application as VoxLocalApp).appGraph
        observeDictation(graph)
        val factory = VoxLocalViewModelFactory(graph)
        setContent {
            VoxLocalTheme {
                AppNavHost(factory)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val graph = (application as VoxLocalApp).appGraph
        if (stopped) {
            stopped = false
            graph.clipboard.clearIfReturning()
        }
        graph.dictation?.pendingMic?.value?.let { startMic(graph, it) }
        if (intent.getBooleanExtra(EXTRA_EXPLAIN_MICROPHONE, false)) {
            intent.removeExtra(EXTRA_EXPLAIN_MICROPHONE)
            graph.dictation?.let { explainMicrophone(it) }
        }
    }

    override fun onStop() {
        stopped = true
        super.onStop()
    }

    private fun observeDictation(graph: AppGraph) {
        val dictation = graph.dictation ?: return
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                launch {
                    dictation.pendingMic.collect { pending ->
                        if (pending != null) startMic(graph, pending)
                    }
                }
                launch {
                    dictation.permissionPrompt.collect { show ->
                        if (show) explainMicrophone(dictation)
                    }
                }
            }
        }
    }

    private fun startMic(graph: AppGraph, pending: PendingMic) {
        if (pending.origin != SessionOrigin.InApp) return
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        if (startedSession == pending.sessionId) return
        startedSession = pending.sessionId
        val intent = Intent(this, RecorderService::class.java)
            .putExtra(RecorderService.EXTRA_SESSION_ID, pending.sessionId)
            .putExtra(RecorderService.EXTRA_CAP_SECONDS, pending.capSeconds)
        try {
            startForegroundService(intent)
            graph.dictation?.acknowledgeMic(pending.sessionId)
        } catch (security: SecurityException) {
            startedSession = null
            reportStartFailed(graph, pending.sessionId)
        } catch (rejected: IllegalStateException) {
            // The API 31 rejection subclasses IllegalStateException and is absent before that API.
            startedSession = null
            reportStartFailed(graph, pending.sessionId)
        }
    }

    private fun reportStartFailed(graph: AppGraph, sessionId: String) {
        lifecycleScope.launch { graph.recorder?.startFailed(sessionId) }
    }

    private fun explainMicrophone(dictation: DictationCoordinator) {
        if (explanation?.isShowing == true) return
        explanation = AlertDialog.Builder(this)
            .setTitle(R.string.permission_microphone_title)
            .setMessage(R.string.permission_microphone_body)
            .setPositiveButton(R.string.action_continue) { _, _ ->
                dictation.acknowledgePermission()
                microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
            }
            .setNegativeButton(R.string.action_cancel) { _, _ ->
                dictation.acknowledgePermission()
            }
            .setOnCancelListener { dictation.acknowledgePermission() }
            .show()
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    companion object {
        const val EXTRA_EXPLAIN_MICROPHONE = "app.voxlocal.explain_microphone"
    }
}
