package app.voxlocal.speech

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import app.voxlocal.R

internal const val RECORDING_NOTIFICATION_ID = 1001
internal const val RECORDING_CHANNEL_ID = "recording"

internal fun ensureRecordingChannel(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    if (manager.getNotificationChannel(RECORDING_CHANNEL_ID) != null) return
    val channel = NotificationChannel(
        RECORDING_CHANNEL_ID,
        context.getString(R.string.recording_channel_name),
        NotificationManager.IMPORTANCE_LOW,
    )
    manager.createNotificationChannel(channel)
}

/** Ongoing microphone notice. It does not contain a transcript. */
internal fun recordingNotification(context: Context): Notification {
    ensureRecordingChannel(context)
    return Notification.Builder(context, RECORDING_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_mic)
        .setContentTitle(context.getString(R.string.recording_notification_title))
        .setContentText(context.getString(R.string.recording_notification_text))
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setCategory(Notification.CATEGORY_SERVICE)
        .build()
}
