package app.voxlocal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import app.voxlocal.domain.history.TranscriptClipboard
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Writes when the user taps copy, and when the floating button cannot place the text.
 * Clears after the user leaves and comes back, or when the next recording starts.
 * It does not read the clipboard.
 */
class AndroidTranscriptClipboard(
    private val context: Context,
) : TranscriptClipboard {
    private val armed = AtomicBoolean(false)

    override fun copy(text: String) {
        if (text.isEmpty()) return
        val manager = context.getSystemService(ClipboardManager::class.java) ?: return
        try {
            manager.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.app_name), text))
            armed.set(true)
        } catch (error: SecurityException) {
            armed.set(false)
        }
    }

    override fun clearIfReturning() {
        clearIfArmed()
    }

    override fun clearForNextTake() {
        clearIfArmed()
    }

    private fun clearIfArmed() {
        if (!armed.compareAndSet(true, false)) return
        val manager = context.getSystemService(ClipboardManager::class.java)
        if (manager == null) {
            armed.set(true)
            return
        }
        try {
            manager.clearPrimaryClip()
        } catch (error: SecurityException) {
            armed.set(true)
        }
    }
}
