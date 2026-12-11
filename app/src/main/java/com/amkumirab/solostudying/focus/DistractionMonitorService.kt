package com.amkumirab.solostudying.focus

import android.app.KeyguardManager
import android.app.Service
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.amkumirab.solostudying.MainActivity
import com.amkumirab.solostudying.breaks.BreakSessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

internal class DistractionMonitorService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val settings by lazy { DistractionSettingsStore(this) }
    private val history by lazy { DistractionHistoryStore(this) }
    private val sessions by lazy { FocusSessionStore(this) }
    private val breaks by lazy { BreakSessionStore(this) }
    private val usage by lazy { DistractionUsageReader(this) }
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }
    private val popup = DistractionPopup(this)
    private var monitoring: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISABLE) {
            settings.setEnabled(false)
            endMonitoring()
            return START_NOT_STICKY
        }
        if (monitoring?.isActive == true) return START_NOT_STICKY
        DistractionNotifications.createChannels(this, settings.read().feedback)
        try {
            ServiceCompat.startForeground(
                this, DistractionNotifications.MONITOR_ID, DistractionNotifications.status(this),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
            )
        } catch (_: IllegalStateException) {
            stopSelf()
            return START_NOT_STICKY
        } catch (_: SecurityException) {
            stopSelf()
            return START_NOT_STICKY
        }
        monitoring = scope.launch { monitor() }
        return START_NOT_STICKY
    }

    private suspend fun monitor() {
        var cursor = System.currentTimeMillis()
        var elapsedCursor = SystemClock.elapsedRealtime()
        var foreground: String? = null
        var windowStartedAt: Long? = null
        var previousRecordingWindow: DistractionRecordingWindow? = null
        var popupUntil = 0L
        val policy = DistractionAlertPolicy()
        while (scope.isActive) {
            val now = System.currentTimeMillis()
            val snapshot = sessions.read()
            val before = eligibleSettings(now, snapshot) ?: break
            val recordingWindow = if (before.recordHistory) before.recordingWindow(history.revision()) else null
            // Never attribute any part of an interval before opt-in, an app selection change, or a clear.
            val record = recordingWindow != null && recordingWindow == previousRecordingWindow
            previousRecordingWindow = recordingWindow
            val window = checkNotNull(snapshot).runningWindowStart()
            val elapsed = SystemClock.elapsedRealtime()
            val previous = foreground
            var leftPrevious = false
            if ((windowStartedAt != null && windowStartedAt != window) || !screenAvailable() || now < cursor ||
                now - cursor > MAX_EVENT_WINDOW_MILLIS ||
                abs((now - cursor) - (elapsed - elapsedCursor)) > MAX_CLOCK_DRIFT_MILLIS
            ) {
                foreground = null
            } else {
                val trackingId = if (record) sessions.ensureTrackingId() else null
                val observation = usage.selectedForegroundApp(
                    cursor, now, before.selectedPackages, foreground, record = trackingId != null,
                )
                leftPrevious = observation?.leftPrevious == true
                foreground = observation?.packageName
                if (trackingId != null && recordingWindow != null && observation != null &&
                    now > cursor && screenAvailable()
                ) {
                    val latest = sessions.read()
                    val after = eligibleSettings(System.currentTimeMillis(), latest)
                    if (latest?.runningWindowStart() == window && sessions.trackingId() == trackingId &&
                        after?.recordingWindow(history.revision()) == recordingWindow
                    ) {
                        history.record(trackingId, recordingWindow.historyRevision, observation.totals)
                    }
                }
            }
            windowStartedAt = window
            cursor = now
            elapsedCursor = elapsed
            if (leftPrevious) policy.observe(null, elapsed)
            policy.observe(foreground, elapsed)
            if (popupUntil != 0L && (foreground != previous || leftPrevious || !screenAvailable() ||
                    elapsed >= popupUntil || !settings.read().showPopup || !DistractionPopup.hasAccess(this))
            ) {
                popup.dismiss()
                popupUntil = 0L
            }
            val preferences = settings.read()
            val alert = policy.alertDue(elapsed, preferences.delay)
            val current = sessions.read()
            if (alert != null && screenAvailable() &&
                current?.runningWindowStart() == window &&
                eligibleSettings(System.currentTimeMillis(), current)?.selectedPackages?.contains(alert) == true
            ) {
                val shown = preferences.showPopup && popup.show(
                    onReturn = { openStudySession(alert, window, MainActivity.ACTION_OPEN_FOCUS_SESSION) },
                    onStop = { openStudySession(alert, window, MainActivity.ACTION_FINISH_FOCUS_SESSION) },
                )
                if (shown) popupUntil = elapsed + POPUP_DURATION_MILLIS
                val notified = (!shown || preferences.feedback.notifyAlongsidePopup) &&
                    DistractionNotifications.warn(this, preferences.feedback)
                if (shown || notified) policy.markAlerted(elapsed)
            }
            delay(if (screenAvailable()) POLL_MILLIS else SCREEN_OFF_POLL_MILLIS)
        }
        endMonitoring()
    }

    private fun screenAvailable(): Boolean = power?.isInteractive == true && keyguard?.isKeyguardLocked == false

    private fun openStudySession(packageName: String, window: Long, action: String) {
        val snapshot = sessions.read()
        val now = System.currentTimeMillis()
        if (!screenAvailable() || !settings.read().showPopup || !DistractionPopup.hasAccess(this) ||
            snapshot?.runningWindowStart() != window ||
            eligibleSettings(now, snapshot)?.selectedPackages?.contains(packageName) != true
        ) return
        try {
            startActivity(Intent(this, MainActivity::class.java).setAction(action).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            ))
        } catch (_: ActivityNotFoundException) {
            DistractionNotifications.warn(this, settings.read().feedback)
        } catch (_: SecurityException) {
            DistractionNotifications.warn(this, settings.read().feedback)
        }
    }

    private fun eligibleSettings(now: Long, snapshot: FocusSessionSnapshot?): DistractionSettings? {
        val current = settings.read()
        if (!current.enabled || current.selectedPackages.isEmpty() ||
            !isDistractionMonitorWindow(snapshot, now, breaks.readSession()?.let { it.endTimeMillis > now } == true) ||
            !hasDistractionUsageAccess(this) || !DistractionNotifications.canWarn(this, current.feedback)
        ) return null
        return current
    }

    private fun endMonitoring() {
        popup.dismiss()
        monitoring?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        DistractionNotifications.clearWarning(this)
        stopSelf()
    }

    override fun onDestroy() {
        popup.dismiss()
        scope.cancel()
        DistractionNotifications.clearWarning(this)
        super.onDestroy()
    }

    companion object {
        const val ACTION_DISABLE = "com.amkumirab.solostudying.DISABLE_DISTRACTION_ALERTS"
        private const val POLL_MILLIS = 2_000L
        private const val SCREEN_OFF_POLL_MILLIS = 6_000L
        private const val MAX_EVENT_WINDOW_MILLIS = 8_000L
        private const val MAX_CLOCK_DRIFT_MILLIS = 1_000L
        private const val POPUP_DURATION_MILLIS = 25_000L

        fun startIfEligible(context: Context, snapshot: FocusSessionSnapshot?) {
            val now = System.currentTimeMillis()
            if (!isDistractionMonitorWindow(snapshot, now)) return
            val settings = DistractionSettingsStore(context).read()
            if (!settings.enabled || settings.selectedPackages.isEmpty() ||
                !hasDistractionUsageAccess(context) || !DistractionNotifications.canWarn(context, settings.feedback)) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, DistractionMonitorService::class.java))
            } catch (_: IllegalStateException) {
                // A background timer refresh is not always allowed to start a service.
            } catch (_: SecurityException) {
                // A platform restriction must not interrupt the study timer.
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DistractionMonitorService::class.java))
        }
    }
}

// Tick updates advance both fields together; a pause/resume changes the observation window.
private fun FocusSessionSnapshot.runningWindowStart(): Long = lastTickTimeMillis - timeSpentSeconds * 1_000L
