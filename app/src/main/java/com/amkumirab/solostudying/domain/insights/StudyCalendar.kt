package com.amkumirab.solostudying.domain.insights

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class StudyDayTotal(val dayStart: Long, val studySeconds: Long, val sessionCount: Int)

internal data class StudyCalendarPeriod(val year: Int, val today: LocalDate, val zoneId: ZoneId) {
    val firstDay: LocalDate = LocalDate.of(year, 1, 1)
    private val lastDay = firstDay.plusYears(1).minusDays(1)
    val lastInspectableDay: LocalDate = minOf(lastDay, today)
    private val firstMonday = firstDay.minusDays((firstDay.dayOfWeek.value - 1).toLong())

    val weeks: List<List<LocalDate?>> = generateSequence(firstMonday) { it.plusWeeks(1) }
        .takeWhile { it <= lastDay }
        .map { monday ->
            List(7) { index -> monday.plusDays(index.toLong()).takeIf { it.year == year } }
        }.toList()

    val queryBoundaries: List<Long> = generateSequence(firstDay) { it.plusDays(1) }
        .takeWhile { it <= lastInspectableDay.plusDays(1) }
        .map(::startOfDay)
        .toList()

    fun canInspect(day: LocalDate): Boolean = day.year == year && day <= lastInspectableDay

    fun weekIndex(day: LocalDate): Int = ((day.toEpochDay() - firstMonday.toEpochDay()) / 7).toInt()

    fun dayBounds(day: LocalDate): Pair<Long, Long> {
        require(canInspect(day))
        return startOfDay(day) to startOfDay(day.plusDays(1))
    }

    private fun startOfDay(day: LocalDate): Long = day.atStartOfDay(zoneId).toInstant().toEpochMilli()
}

internal data class StudyCalendar(
    val period: StudyCalendarPeriod,
    val earliestYear: Int,
    private val totals: List<StudyDayTotal>,
) {
    private val totalsByDay = totals.associateBy {
        Instant.ofEpochMilli(it.dayStart).atZone(period.zoneId).toLocalDate()
    }
    val studySeconds: Long = totals.sumOf { it.studySeconds }
    val activeDays: Int = totals.count { it.studySeconds > 0 }

    val firstTrackedDay: LocalDate?
        get() = if (period.year > earliestYear) period.firstDay else totalsByDay.keys.minOrNull()

    fun day(date: LocalDate): StudyDayTotal? = totalsByDay[date]
}

internal fun studyCalendarLevel(seconds: Long): Int = when {
    seconds >= 7_200 -> 4
    seconds >= 3_600 -> 3
    seconds >= 1_800 -> 2
    seconds > 0 -> 1
    else -> 0
}
