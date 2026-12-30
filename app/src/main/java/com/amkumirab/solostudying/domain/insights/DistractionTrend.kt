package com.amkumirab.solostudying.domain.insights

import com.amkumirab.solostudying.domain.session.DistractionTally
import java.time.LocalDate

internal data class DistractionPeriodTotal(val tally: DistractionTally, val observedDays: Int)

internal data class MatchedDistractionChange(
    val observedDays: Int,
    val visitChange: Int,
    val estimatedMillisChange: Long,
)

internal data class DistractionDay(
    val date: LocalDate,
    val previousDate: LocalDate?,
    val selected: DistractionTally?,
    val previous: DistractionTally?,
)

internal data class DistractionTrend(val days: List<DistractionDay> = emptyList()) {
    val selected = distractionPeriodTotal(days.mapNotNull { it.selected })
    val previous = distractionPeriodTotal(days.mapNotNull { it.previous })
    val change = days.mapNotNull { day ->
        if (day.selected != null && day.previous != null) day.selected to day.previous else null
    }.takeIf { it.isNotEmpty() }?.let { pairs ->
        MatchedDistractionChange(
            observedDays = pairs.size,
            visitChange = pairs.sumOf { (current, prior) -> current.visits - prior.visits },
            estimatedMillisChange = pairs.sumOf { (current, prior) -> current.estimatedMillis - prior.estimatedMillis },
        )
    }
}

internal fun weeklyDistractionReport(
    period: WeeklyStudyPeriod,
    readDay: (LocalDate) -> DistractionTally?,
) = DistractionTrend(period.days.mapNotNull { date ->
    observedDay(date, date.minusWeeks(1), readDay)
})

internal fun monthlyDistractionReport(
    period: MonthlyStudyPeriod,
    readDay: (LocalDate) -> DistractionTally?,
) = DistractionTrend((1..period.throughDay.dayOfMonth).mapNotNull { number ->
    val previous = if (number <= period.comparableDays) period.priorMonth.atDay(number) else null
    observedDay(period.month.atDay(number), previous, readDay)
})

private fun observedDay(
    date: LocalDate,
    previousDate: LocalDate?,
    readDay: (LocalDate) -> DistractionTally?,
): DistractionDay? {
    val selected = readDay(date)
    val previous = previousDate?.let(readDay)
    if (selected == null && previous == null) return null
    return DistractionDay(date, previousDate, selected, previous)
}

private fun distractionPeriodTotal(days: List<DistractionTally>): DistractionPeriodTotal? =
    if (days.isEmpty()) null else DistractionPeriodTotal(days.reduce(DistractionTally::plus), days.size)
