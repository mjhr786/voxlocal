package app.voxlocal.speech

/**
 * One ready callback and one terminal callback per session.
 * A suppressed session, which the caller already abandoned, sends neither.
 */
internal class ReplyLedger {
    private val lock = Any()
    private val slots = HashMap<String, Slot>()
    private val earlyMic = HashSet<String>()

    fun open(sessionId: String) {
        synchronized(lock) {
            slots.getOrPut(sessionId) { Slot() }
        }
    }

    /** Sticks even when the callback slot does not exist yet. */
    fun suppress(sessionId: String) {
        synchronized(lock) {
            slots.getOrPut(sessionId) { Slot() }.suppressed = true
            earlyMic.remove(sessionId)
        }
    }

    /**
     * The microphone is open. True means readyForSpeech should be sent now.
     * A slot that is not open yet is remembered until [prepareCallback].
     */
    fun onMic(sessionId: String): Boolean = synchronized(lock) {
        val slot = slots[sessionId]
        if (slot == null) {
            earlyMic.add(sessionId)
            return false
        }
        markReady(slot)
    }

    /**
     * Opens the recognizer slot. True means the microphone was already open
     * and readyForSpeech has not been sent.
     */
    fun prepareCallback(sessionId: String): Boolean = synchronized(lock) {
        val slot = slots.getOrPut(sessionId) { Slot() }
        if (!earlyMic.remove(sessionId)) return false
        markReady(slot)
    }

    fun ready(sessionId: String): Boolean = synchronized(lock) {
        val slot = slots[sessionId] ?: return false
        markReady(slot)
    }

    private fun markReady(slot: Slot): Boolean {
        if (slot.suppressed || slot.terminal || slot.ready) return false
        slot.ready = true
        return true
    }

    /** Marks the terminal attempt. Delivery is recorded only after the caller accepts it. */
    fun beginTerminal(sessionId: String): Boolean = synchronized(lock) {
        val slot = slots[sessionId] ?: return false
        if (slot.suppressed || slot.terminal) return false
        slot.terminal = true
        true
    }

    fun markDelivered(sessionId: String) {
        synchronized(lock) {
            slots[sessionId]?.delivered = true
        }
    }

    fun delivered(sessionId: String): Boolean = synchronized(lock) {
        slots[sessionId]?.delivered == true
    }

    private class Slot {
        var suppressed: Boolean = false
        var ready: Boolean = false
        var terminal: Boolean = false
        var delivered: Boolean = false
    }
}
