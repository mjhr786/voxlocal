package app.voxlocal.speech

import android.os.Bundle
import kotlinx.coroutines.CancellationException
import android.os.RemoteException
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import app.voxlocal.domain.session.ExternalDelivery
import app.voxlocal.domain.session.FailReason
import app.voxlocal.domain.session.SessionOrigin
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/**
 * Holds the recognizer callback for one in-process session.
 * The activity result target is separate and is not used for the recognizer hand-off.
 */
class SystemSpeechBridge : ExternalDelivery {
    private val ledger = ReplyLedger()
    private val callbacks = ConcurrentHashMap<String, RecognitionService.Callback>()
    private val panels = ConcurrentHashMap<String, PanelTarget>()
    private val bubbleInserter = AtomicReference<((String) -> Boolean)?>(null)

    /** The accessibility service registers this. A null inserter means the text was not placed. */
    fun setBubbleInserter(inserter: ((String) -> Boolean)?) {
        bubbleInserter.set(inserter)
    }

    fun attachCallback(sessionId: String, callback: RecognitionService.Callback) {
        callbacks[sessionId] = callback
        if (ledger.prepareCallback(sessionId)) dispatchReady(callback)
    }

    fun claimPanel(sessionId: String, deliver: (String) -> Boolean, abort: () -> Unit) {
        ledger.open(sessionId)
        panels[sessionId] = PanelTarget(deliver, abort)
    }

    override fun onMicOpen(sessionId: String) {
        if (!ledger.onMic(sessionId)) return
        val callback = callbacks[sessionId] ?: return
        dispatchReady(callback)
    }

    private fun dispatchReady(callback: RecognitionService.Callback) {
        try {
            callback.readyForSpeech(Bundle())
        } catch (dead: RemoteException) {
            // The caller is gone. The later terminal call is the one that counts.
        }
    }

    override fun onTranscript(origin: SessionOrigin, sessionId: String, text: String): Boolean {
        return when (origin) {
            SessionOrigin.RecognitionService -> sendResults(sessionId, text)
            SessionOrigin.RecognizeSpeechActivity -> sendPanel(sessionId, text)
            SessionOrigin.Bubble -> bubbleInserter.get()?.invoke(text) == true
            SessionOrigin.InApp, SessionOrigin.VoiceIme -> false
        }
    }

    override fun onFailed(sessionId: String, reason: FailReason) {
        if (callbacks.containsKey(sessionId)) {
            sendError(sessionId, recognitionError(reason))
        } else {
            abortPanel(sessionId)
        }
    }

    override fun onCancelled(sessionId: String) {
        if (callbacks.containsKey(sessionId)) {
            sendError(sessionId, SpeechRecognizer.ERROR_CLIENT)
        } else {
            abortPanel(sessionId)
        }
    }

    override fun onHistoryLost(sessionId: String) {
        if (callbacks.containsKey(sessionId)) {
            sendError(sessionId, SpeechRecognizer.ERROR_CLIENT)
        } else {
            abortPanel(sessionId)
        }
    }

    override fun suppress(sessionId: String) {
        ledger.suppress(sessionId)
    }

    private fun sendResults(sessionId: String, text: String): Boolean {
        if (!ledger.beginTerminal(sessionId)) return false
        val callback = callbacks.remove(sessionId) ?: return false
        val bundle = Bundle()
        bundle.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text))
        return try {
            callback.results(bundle)
            ledger.markDelivered(sessionId)
            forgetAttribution(sessionId)
            true
        } catch (dead: RemoteException) {
            forgetAttribution(sessionId)
            false
        }
    }

    private fun sendError(sessionId: String, code: Int) {
        if (!ledger.beginTerminal(sessionId)) return
        val callback = callbacks.remove(sessionId) ?: return
        try {
            callback.error(code)
        } catch (dead: RemoteException) {
            // The caller is already gone.
        } finally {
            forgetAttribution(sessionId)
        }
    }

    private fun sendPanel(sessionId: String, text: String): Boolean {
        val panel = panels[sessionId] ?: return false
        if (!ledger.beginTerminal(sessionId)) return false
        panels.remove(sessionId)
        val delivered = try {
            panel.deliver(text)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (rejected: RuntimeException) {
            false
        }
        if (delivered) ledger.markDelivered(sessionId)
        return delivered
    }

    private fun abortPanel(sessionId: String) {
        if (!ledger.beginTerminal(sessionId)) return
        val panel = panels.remove(sessionId) ?: return
        try {
            panel.abort()
        } catch (rejected: RuntimeException) {
            // The panel is already gone.
        }
    }

    private class PanelTarget(
        val deliver: (String) -> Boolean,
        val abort: () -> Unit,
    )
}
