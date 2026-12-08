package com.compass.app.location

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.compass.app.MainActivity
import com.compass.app.R

/**
 * Builds the low-importance ongoing notification channel and notification for [BacktrackService].
 */
internal object BacktrackNotificationHelper {

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.applicationContext.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                BacktrackService.CHANNEL_ID,
                context.getString(R.string.backtrack_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.backtrack_notification_channel_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun buildRecordingNotification(context: Context): Notification {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            OPEN_REQUEST_CODE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(context, BacktrackService::class.java).apply {
            action = BacktrackService.ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            context,
            STOP_REQUEST_CODE,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(context, BacktrackService.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_compass)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.backtrack_notification_text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPendingIntent)
            .addAction(
                0,
                context.getString(R.string.backtrack_stop_button),
                stopPendingIntent,
            )
            .addAction(
                0,
                context.getString(R.string.backtrack_open_button),
                openPendingIntent,
            )
            .build()
    }

    private const val OPEN_REQUEST_CODE = 0
    private const val STOP_REQUEST_CODE = 1
}
