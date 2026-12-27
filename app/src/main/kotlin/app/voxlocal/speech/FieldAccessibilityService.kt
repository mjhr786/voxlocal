package app.voxlocal.speech

import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import app.voxlocal.R
import app.voxlocal.VoxLocalApp
import app.voxlocal.domain.screen.FocusedField
import app.voxlocal.domain.screen.HomePhase
import app.voxlocal.domain.screen.bubbleMayInsert
import app.voxlocal.domain.screen.bubbleMayShow
import app.voxlocal.domain.screen.chromeFor
import app.voxlocal.domain.text.spliceAtSelection
import app.voxlocal.domain.text.textWithoutHint
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Shows the floating button and places finished text into the focused field.
 * It does not open the microphone, read keystrokes, perform gestures, or keep the field text.
 * Password fields are refused. The button does not take focus, so the keyboard stays.
 */
class FieldAccessibilityService : AccessibilityService() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null
    private var bubble: BubbleOverlay? = null
    private var phase: HomePhase = HomePhase.Idle
    private var lastField: FocusedField? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        val graph = (application as? VoxLocalApp)?.appGraph ?: return
        graph.speechBridge.setBubbleInserter(::deliverText)
        bubble = BubbleOverlay(
            context = this,
            onStart = ::onStartClicked,
            onStop = ::onStopClicked,
            onCancel = ::onCancelClicked,
        )
        val dictation = graph.dictation ?: return
        stateJob = scope.launch {
            dictation.state.collect { next ->
                phase = next.phase
                render()
            }
        }
        refreshField()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        when (event?.eventType) {
            AccessibilityEvent.TYPE_VIEW_FOCUSED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED,
            AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED,
            -> refreshField()
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        (application as? VoxLocalApp)?.appGraph?.speechBridge?.setBubbleInserter(null)
        bubble?.hide()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        stateJob?.cancel()
        scope.cancel()
        (application as? VoxLocalApp)?.appGraph?.speechBridge?.setBubbleInserter(null)
        bubble?.hide()
        bubble = null
        super.onDestroy()
    }

    private fun onStartClicked() {
        refreshField()
        if (!bubbleMayInsert(lastField)) return
        if (chromeFor(phase).recording) return
        val intent = Intent(this, BubbleMicActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS,
            )
        try {
            startActivity(intent)
        } catch (missing: ActivityNotFoundException) {
            // The trampoline is declared in this package.
        }
    }

    private fun onStopClicked() {
        val dictation = (application as? VoxLocalApp)?.appGraph?.dictation ?: return
        scope.launch { dictation.stop() }
    }

    private fun onCancelClicked() {
        val dictation = (application as? VoxLocalApp)?.appGraph?.dictation ?: return
        scope.launch { dictation.cancel() }
    }

    private fun refreshField() {
        val node = findEditableFocus()
        lastField = if (node == null) {
            null
        } else {
            try {
                FocusedField(
                    editable = node.isEditable,
                    password = node.isPassword,
                    ownApp = node.packageName?.toString() == packageName,
                )
            } finally {
                node.recycle()
            }
        }
        render()
    }

    private fun render() {
        val overlay = bubble ?: return
        val allowed = Settings.canDrawOverlays(this) &&
            bubbleMayShow(lastField, chromeFor(phase).recording, keyguardLocked())
        if (!allowed) {
            overlay.hide()
            return
        }
        overlay.render(chromeFor(phase))
    }

    private fun keyguardLocked(): Boolean {
        val manager = getSystemService(android.app.KeyguardManager::class.java) ?: return false
        return manager.isKeyguardLocked
    }

    /**
     * Called off the main thread by dictation. The node work hops to the main looper.
     * A false return leaves the transcript for copy. The field text is not stored.
     */
    private fun deliverText(text: String): Boolean {
        if (text.isEmpty()) return false
        return try {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                placeOnMain(text)
            } else {
                placeOffMain(text)
            }
        } catch (rejected: RuntimeException) {
            false
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
    }

    private fun placeOffMain(text: String): Boolean {
        val placed = AtomicBoolean(false)
        val accepted = AtomicBoolean(true)
        val done = CountDownLatch(1)
        mainHandler.post {
            try {
                if (accepted.get()) placed.set(placeOnMain(text))
            } catch (rejected: RuntimeException) {
                placed.set(false)
            } finally {
                done.countDown()
            }
        }
        val finished = done.await(PLACE_WAIT_MS, TimeUnit.MILLISECONDS)
        if (!finished) accepted.set(false)
        return finished && placed.get()
    }

    private fun placeOnMain(text: String): Boolean {
        val node = findEditableFocus() ?: return offerPaste()
        val wrote = try {
            val field = FocusedField(
                editable = node.isEditable,
                password = node.isPassword,
                ownApp = node.packageName?.toString() == packageName,
            )
            if (!bubbleMayInsert(field)) {
                false
            } else {
                val current = textWithoutHint(
                    reported = node.text?.toString().orEmpty(),
                    hint = node.hintText?.toString(),
                    showingHint = node.isShowingHintText,
                )
                val next = spliceAtSelection(
                    current,
                    node.textSelectionStart,
                    node.textSelectionEnd,
                    text,
                )
                val args = Bundle()
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, next)
                node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            }
        } finally {
            node.recycle()
        }
        if (!wrote) offerPaste()
        return wrote
    }

    private fun offerPaste(): Boolean {
        Toast.makeText(this, R.string.bubble_paste_ready, Toast.LENGTH_SHORT).show()
        return false
    }

    private fun findEditableFocus(): AccessibilityNodeInfo? {
        val listed = windows
        if (listed != null) {
            val found = editableIn(listed)
            if (found != null) return found
        }
        val root = rootInActiveWindow ?: return null
        return takeEditable(root)
    }

    private fun editableIn(listed: List<AccessibilityWindowInfo>): AccessibilityNodeInfo? {
        for (window in listed) {
            if (window.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) continue
            val root = window.root ?: continue
            val found = takeEditable(root)
            if (found != null) return found
        }
        return null
    }

    private fun takeEditable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null && focused.isEditable) {
            if (focused !== root) root.recycle()
            return focused
        }
        if (focused != null && focused !== root) focused.recycle()
        root.recycle()
        return null
    }

    private companion object {
        const val PLACE_WAIT_MS = 1_500L
    }
}
