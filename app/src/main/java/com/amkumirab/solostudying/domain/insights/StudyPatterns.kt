package com.amkumirab.solostudying.domain.insights

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

data class StudyTimeGroup(val timestamp: Long, val studySeconds: Long, val sessionCount: Int)

internal data class StudyPatterns(
    val weekdaySeconds: Map<DayOfWeek, Long>,
    val hourlySaves: List<Int>,
) {
    val sessionCount = hourlySaves.sum()
    val maxSeconds = weekdaySeconds.values.maxOrNull() ?: 0L
    val maxSaves = hourlySaves.maxOrNull() ?: 0
    val topWeekdays = DayOfWeek.entries.filter { maxSeconds > 0 && weekdaySeconds[it] == maxSeconds }
    val topHours = hourlySaves.indices.filter { maxSaves > 0 && hourlySaves[it] == maxSaves }
}

internal class StudyPatternTotals(private val zoneId: ZoneId) {
    private val weekdaySeconds = LongArray(7)
    private val hourlySaves = IntArray(24)

    fun add(group: StudyTimeGroup) {
        val savedAt = Instant.ofEpochMilli(group.timestamp).atZone(zoneId)
        weekdaySeconds[savedAt.dayOfWeek.value - 1] += group.studySeconds
        // The timestamp records a save, not the hours spent studying during a session.
        hourlySaves[savedAt.hour] += group.sessionCount
    }

    fun snapshot() = StudyPatterns(
        weekdaySeconds = DayOfWeek.entries.associateWith { weekdaySeconds[it.value - 1] },
        hourlySaves = hourlySaves.toList(),
    )
}
