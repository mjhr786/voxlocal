package app.voxlocal.speech

import app.voxlocal.domain.session.IME_RESHOW_DEADLINE_MS
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Finishes the panel, then waits for a new connection.
 * Hiding the window while the panel opens does not end the wait.
 */
internal class ImeInsertion(
    private val scope: CoroutineScope,
    private val onResolved: suspend (sessionId: String, committed: Boolean, deadline: Boolean) -> Unit,
) {
    private val mutex = Mutex()

    @Volatile
    private var pending: Pending? = null

    private var wait: Job? = null

    fun isArmed(sessionId: String): Boolean {
        val current = pending
        return current != null && current.sessionId == sessionId && current.armed
    }

    /** [finishPanel] runs before the wait is armed. It must return before this method arms. */
    suspend fun deliver(sessionId: String, text: String, finishPanel: () -> Unit) {
        mutex.withLock {
            wait?.cancel()
            pending = Pending(sessionId, text, armed = false)
        }
        finishPanel()
        val armed = mutex.withLock {
            val current = pending
            if (current == null || current.sessionId != sessionId) return
            pending = current.copy(armed = true)
            true
        }
        if (!armed) return
        wait = scope.launch {
            delay(IME_RESHOW_DEADLINE_MS)
            val fire = mutex.withLock {
                val current = pending
                if (current != null && current.sessionId == sessionId && current.armed) {
                    pending = null
                    true
                } else {
                    false
                }
            }
            if (fire) onResolved(sessionId, false, true)
        }
    }

    fun onWindowHidden() = Unit

    suspend fun onConnection(sessionId: String, secretField: Boolean, committer: TextCommitter) {
        val taken = mutex.withLock {
            val current = pending ?: return
            if (!current.armed || current.sessionId != sessionId) return
            pending = null
            current
        }
        wait?.cancel()
        val committed = if (secretField) {
            false
        } else {
            try {
                committer.commit(taken.text) is CommitResult.Ok
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                false
            }
        }
        onResolved(sessionId, committed, false)
    }

    private data class Pending(
        val sessionId: String,
        val text: String,
        val armed: Boolean,
    )
}
