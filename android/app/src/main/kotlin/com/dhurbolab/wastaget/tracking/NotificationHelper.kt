package com.dhurbolab.wastaget.tracking

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.dhurbolab.wastaget.MainActivity

object NotificationHelper {

    const val CHANNEL_TRACKING_ID = "wastaget_tracking_service_channel"
    const val CHANNEL_LIMITS_ID = "wastaget_limits_channel"
    const val NOTIFICATION_TRACKING_ID = 1001
    const val NOTIFICATION_LIMIT_BASE_ID = 2000

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Tracking service channel (low importance, no intrusive sound)
            val trackingChannel = NotificationChannel(
                CHANNEL_TRACKING_ID,
                "Screen Time Monitoring",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows active background tracking and timer"
                setShowBadge(false)
            }

            // Wellbeing limits channel (high importance, sound and vibration)
            val limitsChannel = NotificationChannel(
                CHANNEL_LIMITS_ID,
                "Digital Wellbeing & Limits",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when daily screen time or short video limits are reached"
                enableVibration(true)
                setShowBadge(true)
            }

            notificationManager.createNotificationChannel(trackingChannel)
            notificationManager.createNotificationChannel(limitsChannel)
        }
    }

    fun buildForegroundNotification(context: Context, statusText: String): Notification {
        createNotificationChannels(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(context, CHANNEL_TRACKING_ID)
            .setContentTitle("WastageT Active")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    fun showLimitAlertNotification(context: Context, title: String, message: String) {
        createNotificationChannels(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            1,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_LIMITS_ID)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .build()

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val id = NOTIFICATION_LIMIT_BASE_ID + (System.currentTimeMillis() % 1000).toInt()
        notificationManager.notify(id, notification)
    }
}

