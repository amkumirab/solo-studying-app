package com.amkumirab.solostudying.domain.insights

import java.time.LocalDate
import kotlin.math.roundToInt

internal data class ConsistencyTotals(
    val days: Int,
    val activeDays: Int,
    val goalDays: Int,
    val goalsMet: Int,
) {
    val activePercent = percentage(activeDays, days)
    val goalPercent = percentage(goalsMet, goalDays)

    private fun percentage(count: Int, total: Int): Int? =
        if (total == 0) null else (100.0 * count / total).roundToInt()
}

internal data class StudyConsistency(
    val selected: ConsistencyTotals,
    val matched: ConsistencyTotals,
    val previous: ConsistencyTotals,
    val partialStart: LocalDate?,
)

internal fun WeeklyStudyReport.consistency(targets: List<Int>): StudyConsistency =
    consistencyFor(period.firstSessionDate, targets, days.map {
        ComparisonDay(it.date, it.studySeconds, it.date.minusWeeks(1), it.priorStudySeconds)
    })

internal fun MonthlyStudyReport.consistency(targets: List<Int>): StudyConsistency =
    consistencyFor(period.firstSessionDate, targets, days.map { day ->
        val priorDate = day.priorStudySeconds?.let { period.priorMonth.atDay(day.date.dayOfMonth) }
        ComparisonDay(day.date, day.studySeconds, priorDate, day.priorStudySeconds ?: 0L)
    })

internal fun YearlyStudyReport.consistency(targets: List<Int>): StudyConsistency {
    val period = selected.period
    val days = (0 until period.lastInspectableDay.dayOfYear).map { index ->
        val date = period.firstDay.plusDays(index.toLong())
        // minusYears maps a leap day to February 28. That day already has its own match.
        val priorDate = date.minusYears(1).takeIf { previous != null && it.dayOfMonth == date.dayOfMonth }
        val priorSeconds = priorDate?.let { previous?.day(it)?.studySeconds } ?: 0L
        ComparisonDay(date, selected.day(date)?.studySeconds ?: 0L, priorDate, priorSeconds)
    }
    return consistencyFor(previous?.firstTrackedDay ?: selected.firstTrackedDay, targets, days)
}

private data class ComparisonDay(
    val date: LocalDate,
    val seconds: Long,
    val priorDate: LocalDate?,
    val priorSeconds: Long,
)

private fun consistencyFor(
    firstSession: LocalDate?,
    targets: List<Int>,
    days: List<ComparisonDay>,
): StudyConsistency {
    val minutes = normalizeInsightTargets(targets)
    val selected = DayCounter(minutes)
    val matched = DayCounter(minutes)
    val previous = DayCounter(minutes)
    // A saved plan can predate the first session. Don't count those days as missed goals.
    if (firstSession != null) {
        for (day in days) {
            if (day.date < firstSession) continue
            selected.record(day.date, day.seconds)
            if (day.priorDate == null || day.priorDate < firstSession) continue
            matched.record(day.date, day.seconds)
            previous.record(day.priorDate, day.priorSeconds)
        }
    }
    val partialStart = firstSession?.takeIf { it > days.first().date && it <= days.last().date }
    return StudyConsistency(selected.totals(), matched.totals(), previous.totals(), partialStart)
}

private class DayCounter(private val weekdayMinutes: List<Int>) {
    private var days = 0
    private var active = 0
    private var goals = 0
    private var met = 0

    fun record(date: LocalDate, seconds: Long) {
        days++
        if (seconds > 0) active++
        val target = weekdayMinutes[date.dayOfWeek.value - 1] * 60L
        if (target > 0) {
            goals++
            if (seconds >= target) met++
        }
    }

    fun totals() = ConsistencyTotals(days, active, goals, met)
}
