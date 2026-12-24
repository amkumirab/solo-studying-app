package com.amkumirab.solostudying.domain.insights

import java.time.LocalDate
import java.time.YearMonth

internal data class YearlyStudyMonth(
    val month: YearMonth,
    val studySeconds: Long,
    val priorStudySeconds: Long?,
)

internal data class YearlyStudyReport(
    val selected: StudyCalendar,
    val previous: StudyCalendar?,
) {
    val months = (1..selected.period.lastInspectableDay.monthValue).map { number ->
        YearlyStudyMonth(
            month = YearMonth.of(selected.period.year, number),
            studySeconds = selected.monthSeconds(number),
            priorStudySeconds = previous?.monthSeconds(number),
        )
    }

    // Keep February 29 in the displayed totals, but compare only matching dates.
    val excludedDate: LocalDate? = previous?.let { selected.recordedLeapDay() ?: it.recordedLeapDay() }
    private val selectedExtra = excludedDate?.let { selected.day(it)?.studySeconds } ?: 0L
    private val priorExtra = excludedDate?.let { previous?.day(it)?.studySeconds } ?: 0L
    val excludedSeconds = selectedExtra + priorExtra
    val changeSeconds: Long? = previous?.let { prior ->
        val baseline = prior.studySeconds - priorExtra
        if (baseline > 0) selected.studySeconds - selectedExtra - baseline else null
    }

    private fun StudyCalendar.monthSeconds(number: Int): Long {
        val month = YearMonth.of(period.year, number)
        val lastDay = minOf(month.atEndOfMonth(), period.lastInspectableDay)
        return (1..lastDay.dayOfMonth).sumOf { day(month.atDay(it))?.studySeconds ?: 0L }
    }

    private fun StudyCalendar.recordedLeapDay(): LocalDate? =
        YearMonth.of(period.year, 2).atEndOfMonth().takeIf {
            it.dayOfMonth == 29 && (day(it)?.studySeconds ?: 0L) > 0L
        }
}
