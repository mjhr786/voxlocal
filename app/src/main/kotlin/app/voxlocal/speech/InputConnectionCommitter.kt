package app.voxlocal.speech

import android.os.Handler
import android.os.Looper
import android.view.inputmethod.InputConnection
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Commits on the main thread. It does not read the field. */
internal class InputConnectionCommitter(
    private val connection: InputConnection?,
) : TextCommitter {
    override fun commit(text: String): CommitResult {
        if (Looper.myLooper() == Looper.getMainLooper()) return commitOnMain(text)
        val result = AtomicReference<CommitResult>()
        val done = CountDownLatch(1)
        main.post {
            try {
                result.set(commitOnMain(text))
            } finally {
                done.countDown()
            }
        }
        val posted = done.await(1, TimeUnit.SECONDS)
        return if (posted) result.get() ?: CommitResult.NoConnection else CommitResult.NoConnection
    }

    private fun commitOnMain(text: String): CommitResult {
        val target = connection ?: return CommitResult.NoConnection
        return if (target.commitText(text, 1)) CommitResult.Ok else CommitResult.NoConnection
    }

    private companion object {
        val main = Handler(Looper.getMainLooper())
    }
}
