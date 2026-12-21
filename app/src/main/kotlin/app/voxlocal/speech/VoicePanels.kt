package app.voxlocal.speech

import android.os.Looper
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** The visible panel the voice input method finishes before it waits for a new connection. */
internal object VoicePanels {
    private val current = AtomicReference<VoiceInputActivity?>(null)

    fun attach(activity: VoiceInputActivity) {
        current.set(activity)
    }

    fun detach(activity: VoiceInputActivity) {
        current.compareAndSet(activity, null)
    }

    fun finish(sessionId: String) {
        val activity = current.get() ?: return
        val run = Runnable { activity.finishVoiceSession(sessionId) }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            run.run()
            return
        }
        val done = CountDownLatch(1)
        activity.runOnUiThread {
            try {
                run.run()
            } finally {
                done.countDown()
            }
        }
        done.await(1, TimeUnit.SECONDS)
    }
}
