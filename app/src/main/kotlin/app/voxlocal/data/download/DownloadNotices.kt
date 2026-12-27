package app.voxlocal.data.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import app.voxlocal.R
import app.voxlocal.domain.model.formatStorageSize

internal const val DOWNLOAD_NOTIFICATION_ID = 1002
internal const val DOWNLOAD_CHANNEL_ID = "downloads"
internal const val EXTRA_MODEL_ID = "modelId"
internal const val ACTION_TRANSFER = "app.voxlocal.download.TRANSFER"
internal const val ACTION_PAUSE = "app.voxlocal.download.PAUSE"
internal const val ACTION_CANCEL = "app.voxlocal.download.CANCEL"

internal fun ensureDownloadChannel(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    if (manager.getNotificationChannel(DOWNLOAD_CHANNEL_ID) != null) return
    val channel = NotificationChannel(
        DOWNLOAD_CHANNEL_ID,
        context.getString(R.string.download_channel_name),
        NotificationManager.IMPORTANCE_LOW,
    )
    manager.createNotificationChannel(channel)
}

/** Progress only. The model URL is not shown. */
internal fun downloadNotification(
    context: Context,
    modelId: String,
    bytes: Long,
    total: Long?,
): Notification {
    ensureDownloadChannel(context)
    val text = if (total != null && total > 0) {
        context.getString(
            R.string.download_notification_progress,
            formatStorageSize(bytes),
            formatStorageSize(total),
        )
    } else {
        context.getString(R.string.download_notification_working)
    }
    val cancel = Intent(context, ModelDownloadService::class.java)
        .setAction(ACTION_CANCEL)
        .putExtra(EXTRA_MODEL_ID, modelId)
    val pending = PendingIntent.getService(
        context,
        DOWNLOAD_NOTIFICATION_ID,
        cancel,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val builder = Notification.Builder(context, DOWNLOAD_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_nav_models)
        .setContentTitle(context.getString(R.string.download_notification_title))
        .setContentText(text)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setCategory(Notification.CATEGORY_PROGRESS)
        .addAction(
            Notification.Action.Builder(
                null,
                context.getString(R.string.action_cancel),
                pending,
            ).build(),
        )
    if (total != null && total in 1..Int.MAX_VALUE.toLong()) {
        builder.setProgress(total.toInt(), bytes.coerceIn(0, total).toInt(), false)
    } else {
        builder.setProgress(0, 0, true)
    }
    return builder.build()
}
