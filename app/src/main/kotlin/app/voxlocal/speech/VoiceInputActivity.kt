package app.voxlocal.speech

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.voxlocal.R
import app.voxlocal.VoxLocalApp
import app.voxlocal.domain.screen.HomePhase
import app.voxlocal.domain.session.CloseReason
import app.voxlocal.domain.session.DictationState
import app.voxlocal.domain.session.FailReason
import app.voxlocal.domain.session.PendingMic
import app.voxlocal.domain.session.SessionOrigin
import app.voxlocal.domain.session.StartRequest
import app.voxlocal.domain.session.StartResult
import kotlinx.coroutines.launch

/**
 * Visible recognize-speech panel. This resumed activity is what starts the microphone
 * for a keyboard and for [RecognizerIntent.ACTION_RECOGNIZE_SPEECH].
 */
class VoiceInputActivity : ComponentActivity() {
    private var stopped = false
    private var launching = false
    private var startedSession: String? = null
    private var startedOrigin: SessionOrigin? = null
    private var terminalWatch: kotlinx.coroutines.Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = (application as? VoxLocalApp)?.appGraph
        val dictation = graph?.dictation
        if (graph == null || dictation == null) {
            finish()
            return
        }
        VoicePanels.attach(this)
        setContent {
            MaterialTheme {
                val state by dictation.state.collectAsStateWithLifecycle()
                Panel(
                    prompt = intent.getStringExtra(RecognizerIntent.EXTRA_PROMPT).orEmpty(),
                    state = state,
                    onStop = { lifecycleScope.launch { dictation.stop() } },
                    onCancel = { lifecycleScope.launch { dictation.cancel() } },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        val graph = (application as? VoxLocalApp)?.appGraph ?: return
        if (stopped) {
            stopped = false
            graph.clipboard.clearIfReturning()
        }
        maybeStart()
        watchTerminal()
    }

    override fun onStop() {
        stopped = true
        super.onStop()
    }

    override fun onDestroy() {
        VoicePanels.detach(this)
        super.onDestroy()
    }

    internal fun finishVoiceSession(sessionId: String) {
        if (startedSession == sessionId && startedOrigin == SessionOrigin.VoiceIme && !isFinishing) {
            finish()
        }
    }

    private fun maybeStart() {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val graph = (application as? VoxLocalApp)?.appGraph ?: return
        val dictation = graph.dictation ?: return
        if (!graph.microphoneGranted()) {
            val requested = intent.getStringExtra(EXTRA_SESSION_ID)
            if (requested != null) {
                lifecycleScope.launch { graph.recorder?.startFailed(requested) }
            } else {
                setResult(RESULT_CANCELED)
            }
            PermissionNavigator.open(this)
            finish()
            return
        }
        val requested = intent.getStringExtra(EXTRA_SESSION_ID)
        if (requested != null) {
            adopt(requested)
        } else {
            beginPublic()
        }
    }

    private fun adopt(requested: String) {
        val graph = (application as? VoxLocalApp)?.appGraph ?: return
        val dictation = graph.dictation ?: return
        val pending = dictation.pendingMic.value
        if (pending == null || pending.sessionId != requested || pending.origin == SessionOrigin.InApp) {
            if (startedSession == requested) return
            if (isIdlePhase(dictation.state.value.phase)) {
                setResult(RESULT_CANCELED)
                finish()
            }
            return
        }
        startMic(pending)
    }

    private fun beginPublic() {
        if (launching || startedSession != null) return
        val graph = (application as? VoxLocalApp)?.appGraph ?: return
        val dictation = graph.dictation ?: return
        if (!isIdlePhase(dictation.state.value.phase)) return
        launching = true
        lifecycleScope.launch {
            val result = dictation.start(
                StartRequest(
                    origin = SessionOrigin.RecognizeSpeechActivity,
                    permissionGranted = true,
                    secretField = false,
                    hasInputConnection = true,
                ),
            )
            val pending = dictation.pendingMic.value
            if (result !is StartResult.Accepted || pending == null || pending.origin != SessionOrigin.RecognizeSpeechActivity) {
                launching = false
                setResult(RESULT_CANCELED)
                finish()
                return@launch
            }
            graph.speechBridge.claimPanel(
                sessionId = pending.sessionId,
                deliver = ::publishResult,
                abort = ::abortCaller,
            )
            startMic(pending)
        }
    }

    private fun startMic(pending: PendingMic) {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        if (startedSession == pending.sessionId) return
        startedSession = pending.sessionId
        startedOrigin = pending.origin
        val graph = (application as? VoxLocalApp)?.appGraph ?: return
        val intent = Intent(this, RecorderService::class.java)
            .putExtra(RecorderService.EXTRA_SESSION_ID, pending.sessionId)
            .putExtra(RecorderService.EXTRA_CAP_SECONDS, pending.capSeconds)
        try {
            startForegroundService(intent)
            graph.dictation?.acknowledgeMic(pending.sessionId)
        } catch (security: SecurityException) {
            startedSession = null
            launching = false
            lifecycleScope.launch { graph.recorder?.startFailed(pending.sessionId) }
        } catch (rejected: IllegalStateException) {
            startedSession = null
            launching = false
            lifecycleScope.launch { graph.recorder?.startFailed(pending.sessionId) }
        }
    }

    private fun watchTerminal() {
        if (intent.getStringExtra(EXTRA_SESSION_ID) == null) return
        if (terminalWatch?.isActive == true) return
        val dictation = (application as? VoxLocalApp)?.appGraph?.dictation ?: return
        terminalWatch = lifecycleScope.launch {
            var armed = false
            dictation.state.collect { state ->
                if (!isIdlePhase(state.phase)) armed = true
                if (armed && state.phase != HomePhase.Idle && isIdlePhase(state.phase)) finish()
            }
        }
    }

    private fun publishResult(text: String): Boolean {
        if (isFinishing || isDestroyed) return false
        val publish = Runnable {
            val list = arrayListOf(text)
            val data = Intent()
                .putStringArrayListExtra(SpeechRecognizer.RESULTS_RECOGNITION, list)
                .putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, list)
            setResult(RESULT_OK, data)
            sendPending(data)
            finish()
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            publish.run()
        } else {
            runOnUiThread(publish)
        }
        return true
    }

    private fun abortCaller() {
        if (isFinishing || isDestroyed) return
        val abort = Runnable {
            setResult(RESULT_CANCELED)
            finish()
        }
        if (Looper.myLooper() == Looper.getMainLooper()) abort.run() else runOnUiThread(abort)
    }

    private fun sendPending(data: Intent) {
        val pending = pendingResults() ?: return
        try {
            pending.send(this, 0, data)
        } catch (canceled: PendingIntent.CanceledException) {
            // The activity result still stands.
        }
    }

    private fun pendingResults(): PendingIntent? {
        val extras = intent.extras ?: return null
        return if (Build.VERSION.SDK_INT >= 33) {
            extras.getParcelable(RecognizerIntent.EXTRA_RESULTS_PENDINGINTENT, PendingIntent::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelable(RecognizerIntent.EXTRA_RESULTS_PENDINGINTENT)
        }
    }

    companion object {
        const val EXTRA_SESSION_ID = "app.voxlocal.session_id"
    }
}

private fun isIdlePhase(phase: HomePhase): Boolean = when (phase) {
    HomePhase.Idle, HomePhase.Completed, HomePhase.Cancelled, HomePhase.Failed -> true
    else -> false
}

@Composable
private fun Panel(
    prompt: String,
    state: DictationState,
    onStop: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        modifier = Modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = prompt.ifBlank { stringResource(R.string.app_name) },
            style = MaterialTheme.typography.titleMedium,
        )
        Text(text = phaseLabel(state.phase), style = MaterialTheme.typography.bodyLarge)
        val remaining = state.remainingSeconds
        if (state.phase == HomePhase.Recording && remaining != null) {
            Text(text = stringResource(R.string.home_remaining, remaining))
        }
        val failure = state.failure
        if (failure != null) Text(text = failureText(failure))
        val kept = keptNote(state.closeReason)
        if (kept != null) Text(text = kept)
        if (state.deliveredText.isNotEmpty()) Text(text = state.deliveredText)
        Button(
            onClick = onStop,
            enabled = state.phase == HomePhase.Recording,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(R.string.action_stop))
        }
        Button(
            onClick = onCancel,
            enabled = cancelEnabled(state.phase),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(R.string.action_cancel))
        }
    }
}

@Composable
private fun phaseLabel(phase: HomePhase): String = when (phase) {
    HomePhase.Idle -> stringResource(R.string.home_phase_idle)
    HomePhase.Starting -> stringResource(R.string.home_phase_starting)
    HomePhase.Recording -> stringResource(R.string.home_phase_recording)
    HomePhase.Stopping -> stringResource(R.string.home_phase_stopping)
    HomePhase.Transcribing -> stringResource(R.string.home_phase_transcribing)
    HomePhase.Polishing -> stringResource(R.string.home_phase_polishing)
    HomePhase.Persisting -> stringResource(R.string.home_phase_saving)
    HomePhase.Inserting -> stringResource(R.string.home_phase_saving)
    HomePhase.Completed -> stringResource(R.string.home_phase_done)
    HomePhase.Cancelled -> stringResource(R.string.home_phase_cancelled)
    HomePhase.Failed -> stringResource(R.string.home_phase_failed)
}

@Composable
private fun failureText(reason: FailReason): String = when (reason) {
    FailReason.NoPermission -> stringResource(R.string.home_need_permission)
    FailReason.SecretField -> stringResource(R.string.home_secret_field)
    FailReason.Busy -> stringResource(R.string.home_busy)
    FailReason.NotLoaded -> stringResource(R.string.home_no_model_loaded)
    FailReason.NoSpeech, FailReason.Empty -> stringResource(R.string.home_no_speech)
    FailReason.Interrupted -> stringResource(R.string.home_interrupted)
    FailReason.AudioInit -> stringResource(R.string.home_audio_init)
    FailReason.AudioOverrun -> stringResource(R.string.home_overrun)
    FailReason.Engine -> stringResource(R.string.home_engine)
}

@Composable
private fun keptNote(reason: CloseReason?): String? = when (reason) {
    CloseReason.FocusLost, CloseReason.Interrupted -> stringResource(R.string.home_focus_kept)
    CloseReason.UserStop, CloseReason.Cap, null -> null
}

private fun cancelEnabled(phase: HomePhase): Boolean = when (phase) {
    HomePhase.Starting,
    HomePhase.Recording,
    HomePhase.Stopping,
    HomePhase.Transcribing,
    HomePhase.Polishing,
    -> true
    else -> false
}
