package app.voxlocal.speech

import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.voxlocal.R
import app.voxlocal.VoxLocalApp
import app.voxlocal.domain.session.DictationState
import app.voxlocal.domain.session.SessionOrigin
import app.voxlocal.domain.session.StartRequest
import app.voxlocal.domain.session.StartResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Voice-only input method. The start tap opens the visible panel.
 * This service does not open the microphone and does not read the field.
 */
class VoiceInputMethodService : InputMethodService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var owners: ImeComposeLifecycle? = null

    @Volatile
    private var voiceSessionId: String? = null

    private var hiddenAfterShow = false

    @Volatile
    private var opening = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private var inputGeneration = 0
    private var requestedGeneration = -1

    override fun onCreate() {
        super.onCreate()
        window?.window?.setBackgroundDrawable(ColorDrawable(getColor(R.color.window_background)))
        val created = ImeComposeLifecycle()
        created.create()
        owners = created
    }

    override fun onCreateInputView(): View {
        val owner = owners ?: ImeComposeLifecycle().also {
            it.create()
            owners = it
        }
        owner.resume()
        val compose = ComposeView(this)
        compose.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        compose.setViewTreeLifecycleOwner(owner)
        compose.setViewTreeViewModelStoreOwner(owner)
        compose.setViewTreeSavedStateRegistryOwner(owner)
        val dictation = (application as? VoxLocalApp)?.appGraph?.dictation
        compose.setContent {
            MaterialTheme {
                val idle = remember { MutableStateFlow(DictationState.Idle) }
                val state by (dictation?.state ?: idle).collectAsStateWithLifecycle()
                VoiceImePanel(
                    state = state,
                    onStart = ::onStartTapped,
                    onStop = { scope.launch { dictation?.stop() } },
                    onCancel = { scope.launch { dictation?.cancel() } },
                    onCopy = { text -> (application as? VoxLocalApp)?.appGraph?.clipboard?.copy(text) },
                )
            }
        }
        return voiceInputStrip(this, compose)
    }

    /** The strip is the whole input method. A reported hardware keyboard must not hide it. */
    override fun onEvaluateInputViewShown(): Boolean = true

    override fun onUnbindInput() {
        inputGeneration += 1
        super.onUnbindInput()
    }

    override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
        val generation = inputGeneration
        val showStrip = shouldShowVoiceStrip(attribute.inputType, isInputViewShown) &&
            requestedGeneration != generation
        if (showStrip) requestedGeneration = generation
        super.onStartInput(attribute, restarting)
        if (showStrip) {
            // After this callback returns. An explicit show from inside startInput can be dropped.
            mainHandler.post {
                if (inputGeneration == generation && !isInputViewShown) requestShowSelf(0)
            }
        }
        val id = voiceSessionId ?: return
        val graph = (application as? VoxLocalApp)?.appGraph ?: return
        val secret = InputSensitivity.isSecret(attribute.inputType)
        val committer = InputConnectionCommitter(currentInputConnection)
        scope.launch {
            if (voiceSessionId != id) return@launch
            graph.voiceIme.onImeConnection(id, secret, committer)
        }
    }

    override fun onWindowHidden() {
        hiddenAfterShow = true
        super.onWindowHidden()
        (application as? VoxLocalApp)?.appGraph?.voiceIme?.onImeWindowHidden()
    }

    override fun onWindowShown() {
        super.onWindowShown()
        if (hiddenAfterShow) {
            (application as? VoxLocalApp)?.appGraph?.clipboard?.clearIfReturning()
            hiddenAfterShow = false
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onDestroy() {
        scope.cancel()
        owners?.destroy()
        owners = null
        super.onDestroy()
    }

    private fun onStartTapped() {
        if (opening) return
        val graph = (application as? VoxLocalApp)?.appGraph ?: return
        val dictation = graph.dictation ?: return
        if (!graph.microphoneGranted()) {
            PermissionNavigator.open(this)
            return
        }
        val editor = currentInputEditorInfo
        val secret = editor != null && InputSensitivity.isSecret(editor.inputType)
        val connected = currentInputConnection != null
        opening = true
        scope.launch {
            try {
                val result = dictation.start(
                    StartRequest(
                        origin = SessionOrigin.VoiceIme,
                        permissionGranted = true,
                        secretField = secret,
                        hasInputConnection = connected,
                    ),
                )
                if (secret || result !is StartResult.Accepted) return@launch
                val pending = dictation.pendingMic.value
                if (pending == null || pending.origin != SessionOrigin.VoiceIme) return@launch
                voiceSessionId = pending.sessionId
                val opened = withContext(Dispatchers.Main) { openPanel(pending.sessionId) }
                if (!opened) {
                    voiceSessionId = null
                    graph.recorder?.startFailed(pending.sessionId)
                }
            } finally {
                opening = false
            }
        }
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
}

/**
 * A text field with no strip yet needs an explicit show. [EditorInfo.TYPE_NULL] is not an editor.
 * A strip that is already visible must not be asked to show again, or the request loops.
 */
internal fun shouldShowVoiceStrip(inputType: Int, inputViewAlreadyShown: Boolean): Boolean {
    if (inputViewAlreadyShown) return false
    return inputType != EditorInfo.TYPE_NULL
}

/**
 * The input-method window measures this view with an unbounded height.
 * The floor keeps the first layout pass visible before Compose reports a size.
 */
internal fun voiceInputStrip(context: Context, content: View): FrameLayout {
    val strip = FrameLayout(context)
    strip.minimumHeight = (VoiceImeStripMinHeight.value * context.resources.displayMetrics.density).toInt()
    strip.setBackgroundColor(context.getColor(R.color.window_background))
    strip.addView(
        content,
        FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
        ),
    )
    return strip
}
