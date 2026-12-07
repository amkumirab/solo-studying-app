package com.amkumirab.solostudying.focus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.amkumirab.solostudying.R
import com.amkumirab.solostudying.notification.FocusSessionNotifier
import com.amkumirab.solostudying.notification.canPostNotifications
import com.amkumirab.solostudying.notification.postNotificationSafely

internal object DistractionNotifications {
    const val MONITOR_ID = 3201
    private const val ALERT_ID = 3202
    private const val DISABLE_REQUEST = 3203
    const val ALERT_CHANNEL = "focus_distraction_alerts"
    private const val MONITOR_CHANNEL = "focus_distraction_monitor"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannels(listOf(
            NotificationChannel(MONITOR_CHANNEL, "Focus alert status", NotificationManager.IMPORTANCE_LOW),
            NotificationChannel(ALERT_CHANNEL, "Distraction warnings", NotificationManager.IMPORTANCE_DEFAULT),
        ))
    }

    fun canWarn(context: Context): Boolean {
        if (!canPostNotifications(context)) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return listOf(ALERT_CHANNEL, MONITOR_CHANNEL).none {
            manager.getNotificationChannel(it)?.importance == NotificationManager.IMPORTANCE_NONE
        }
    }

    fun status(context: Context): Notification = NotificationCompat.Builder(context, MONITOR_CHANNEL)
        .setSmallIcon(R.drawable.ic_stat_focus)
        .setContentTitle("Distraction alerts active")
        .setContentText("Only selected apps can trigger a warning during this study session.")
        .setContentIntent(FocusSessionNotifier.openSessionIntent(context))
        .setOngoing(true)
        .setSilent(true)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .addAction(0, "Turn off alerts", PendingIntent.getService(
            context, DISABLE_REQUEST,
            Intent(context, DistractionMonitorService::class.java).setAction(DistractionMonitorService.ACTION_DISABLE),
            PendingIntent.FLAG_IMMUTABLE,
        ))
        .build()

    fun warn(context: Context): Boolean {
        val returnToSession = FocusSessionNotifier.openSessionIntent(context)
        return postNotificationSafely(context, ALERT_ID, NotificationCompat.Builder(context, ALERT_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle("Focus check")
            .setContentText("A selected app is open. Your study timer is still running.")
            .setContentIntent(returnToSession)
            .addAction(0, "Return to session", returnToSession)
            .setAutoCancel(true)
            .setTimeoutAfter(25_000L)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setDefaults(Notification.DEFAULT_SOUND)
            .build())
    }

    fun clearWarning(context: Context) = NotificationManagerCompat.from(context).cancel(ALERT_ID)
}
