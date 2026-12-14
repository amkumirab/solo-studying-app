package com.amkumirab.solostudying.domain.insights

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal data class WeeklyStudyPeriod(
    private val requestedDate: LocalDate?,
    private val today: LocalDate,
    private val earliestDate: LocalDate?,
    val zoneId: ZoneId,
) {
    val currentWeek = today.monday()
    val earliestWeek = minOf(earliestDate ?: today, today).monday()
    val weekStart = (requestedDate ?: today).monday().coerceIn(earliestWeek, currentWeek)
    val throughDay = minOf(weekStart.plusDays(6), today)
    val priorWeekStart = weekStart.minusWeeks(1)
    val priorThroughDay = throughDay.minusWeeks(1)

    val days = generateSequence(weekStart) { it.plusDays(1) }.takeWhile { it <= throughDay }.toList()
    val queryBoundaries = generateSequence(priorWeekStart) { it.plusDays(1) }
        .takeWhile { it <= throughDay.plusDays(1) }
        .map { it.atStartOfDay(zoneId).toInstant().toEpochMilli() }
        .toList()

    private fun LocalDate.monday() = minusDays((dayOfWeek.value - 1).toLong())
}

internal data class WeeklyStudyDay(
    val date: LocalDate,
    val studySeconds: Long,
    val priorStudySeconds: Long,
)

internal data class WeeklyStudyReport(
    val period: WeeklyStudyPeriod,
    private val totals: List<StudyDayTotal>,
) {
    val days: List<WeeklyStudyDay> = totals.associateBy {
        Instant.ofEpochMilli(it.dayStart).atZone(period.zoneId).toLocalDate()
    }.let { byDate ->
        period.days.map { date ->
            WeeklyStudyDay(
                date,
                byDate[date]?.studySeconds ?: 0L,
                byDate[date.minusWeeks(1)]?.studySeconds ?: 0L,
            )
        }
    }

    val studySeconds: Long = days.sumOf { it.studySeconds }
    val priorStudySeconds: Long = days.sumOf { it.priorStudySeconds }
    val changeSeconds: Long = studySeconds - priorStudySeconds
    val activeDays: Int = days.count { it.studySeconds > 0 }
    val priorActiveDays: Int = days.count { it.priorStudySeconds > 0 }
}
