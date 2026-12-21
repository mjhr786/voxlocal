package app.voxlocal.speech

import android.content.Context
import android.content.Intent
import app.voxlocal.MainActivity

/** Opens the resumed activity that is allowed to explain and request the microphone. */
internal object PermissionNavigator {
    fun open(context: Context) {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(MainActivity.EXTRA_EXPLAIN_MICROPHONE, true)
        context.startActivity(intent)
    }
}
