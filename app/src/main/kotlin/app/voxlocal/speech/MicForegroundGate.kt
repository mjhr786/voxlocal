package app.voxlocal.speech

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The trampoline activity stays resumed until [RecorderService] has called startForeground,
 * or until this wait ends. Completing the gate does not start the microphone.
 */
internal object MicForegroundGate {
    private val waiting = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    fun arm(sessionId: String) {
        waiting[sessionId] = CompletableDeferred()
    }

    fun opened(sessionId: String) {
        waiting[sessionId]?.complete(true)
    }

    fun denied(sessionId: String) {
        waiting[sessionId]?.complete(false)
    }

    suspend fun await(sessionId: String): Boolean {
        val gate = waiting[sessionId] ?: return false
        val opened = withTimeoutOrNull(WAIT_MS) { gate.await() } == true
        waiting.remove(sessionId, gate)
        return opened
    }

    private const val WAIT_MS = 3_000L
}
