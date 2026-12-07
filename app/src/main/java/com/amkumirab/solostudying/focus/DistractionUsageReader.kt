package com.amkumirab.solostudying.focus

import android.app.usage.UsageEvents
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class DistractionForeground(val packageName: String?, val leftPrevious: Boolean = false)

internal class DistractionUsageReader(context: Context, private val io: CoroutineDispatcher = Dispatchers.IO) {
    private val manager = context.getSystemService(UsageStatsManager::class.java)

    @Suppress("DEPRECATION")
    suspend fun selectedForegroundApp(
        startMillis: Long,
        endMillis: Long,
        selection: Set<String>,
        previous: String?,
    ): DistractionForeground = withContext(io) {
        if (startMillis >= endMillis) return@withContext DistractionForeground(previous)
        val events = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                manager?.queryEvents(UsageEventsQuery.Builder(startMillis, endMillis)
                    .setEventTypes(UsageEvents.Event.ACTIVITY_RESUMED, UsageEvents.Event.ACTIVITY_PAUSED)
                    .build())
            } else {
                manager?.queryEvents(startMillis, endMillis)
            }
        } catch (_: SecurityException) {
            null
        } ?: return@withContext DistractionForeground(null)

        var foreground = previous?.takeIf { it in selection }
        var leftPrevious = false
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            ensureActive()
            if (!events.getNextEvent(event)) break
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (previous != null && previous != event.packageName) leftPrevious = true
                    foreground = event.packageName.takeIf { it in selection }
                }
                UsageEvents.Event.ACTIVITY_PAUSED -> if (event.packageName == foreground) foreground = null
            }
        }
        DistractionForeground(foreground, leftPrevious)
    }
}
