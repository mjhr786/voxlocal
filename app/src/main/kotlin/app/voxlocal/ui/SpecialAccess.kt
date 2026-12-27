package app.voxlocal.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/** Opens the system page for drawing over other apps, when this device has one. */
internal fun openOverlaySettings(context: Context) {
    val packaged = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}"),
    )
    if (startIfAvailable(context, packaged)) return
    startIfAvailable(context, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
}

/** Opens the system accessibility list. The service cannot switch itself on. */
internal fun openAccessibilitySettings(context: Context) {
    startIfAvailable(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
}

private fun startIfAvailable(context: Context, intent: Intent): Boolean {
    return try {
        context.startActivity(intent)
        true
    } catch (missing: ActivityNotFoundException) {
        false
    } catch (rejected: SecurityException) {
        false
    }
}
