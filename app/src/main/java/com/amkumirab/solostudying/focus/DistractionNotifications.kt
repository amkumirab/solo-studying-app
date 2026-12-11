package com.amkumirab.solostudying.focus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.provider.Settings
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
    private const val ALERT_CHANNEL = "focus_distraction_alerts"
    private const val MONITOR_CHANNEL = "focus_distraction_monitor"

    fun createChannels(context: Context, feedback: DistractionFeedback) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(MONITOR_CHANNEL, "Focus alert status", NotificationManager.IMPORTANCE_LOW),
        )
        val channelId = channelFor(feedback)
        if (manager.getNotificationChannel(channelId) != null) return
        val title = if (channelId == ALERT_CHANNEL) "Distraction warnings" else "Distraction warnings: ${feedback.label}"
        manager.createNotificationChannel(
            NotificationChannel(
                channelId, title,
                if (feedback == DistractionFeedback.Silent) NotificationManager.IMPORTANCE_LOW
                else NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                setSound(Settings.System.DEFAULT_NOTIFICATION_URI.takeIf { feedback.sound }, AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
                enableVibration(feedback.vibration)
            },
        )
    }

    private fun channelFor(feedback: DistractionFeedback): String = when (feedback) {
        DistractionFeedback.Default, DistractionFeedback.Sound -> ALERT_CHANNEL
        DistractionFeedback.Silent -> "focus_distraction_silent"
        DistractionFeedback.Vibration -> "focus_distraction_vibration"
        DistractionFeedback.SoundAndVibration -> "focus_distraction_sound_vibration"
    }

    fun canWarn(context: Context, feedback: DistractionFeedback): Boolean {
        if (!canPostNotifications(context)) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return listOf(channelFor(feedback), MONITOR_CHANNEL).none {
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

    fun warn(context: Context, feedback: DistractionFeedback): Boolean {
        if (!canWarn(context, feedback)) return false
        createChannels(context, feedback)
        val returnToSession = FocusSessionNotifier.openSessionIntent(context)
        return postNotificationSafely(context, ALERT_ID, NotificationCompat.Builder(context, channelFor(feedback))
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle("Focus check")
            .setContentText("A selected app is open. Your study timer is still running.")
            .setContentIntent(returnToSession)
            .addAction(0, "Return to session", returnToSession)
            .setAutoCancel(true)
            .setTimeoutAfter(25_000L)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setDefaults(if (feedback.vibration) Notification.DEFAULT_VIBRATE else 0)
            .setSound(Settings.System.DEFAULT_NOTIFICATION_URI.takeIf { feedback.sound })
            .build())
    }

    fun clearWarning(context: Context) = NotificationManagerCompat.from(context).cancel(ALERT_ID)
}
