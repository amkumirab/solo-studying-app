package com.amkumirab.solostudying.domain.insights

import com.amkumirab.solostudying.domain.session.DistractionTally
import java.time.LocalDate

internal data class DistractionPeriodTotal(val tally: DistractionTally, val observedDays: Int)

internal data class MatchedDistractionChange(
    val observedDays: Int,
    val visitChange: Int,
    val estimatedMillisChange: Long,
)

internal data class WeeklyDistractionReport(
    val selected: DistractionPeriodTotal? = null,
    val previous: DistractionPeriodTotal? = null,
    val change: MatchedDistractionChange? = null,
)

internal fun weeklyDistractionReport(
    period: WeeklyStudyPeriod,
    readDay: (LocalDate) -> DistractionTally?,
): WeeklyDistractionReport {
    val selected = period.days.map(readDay)
    val previous = period.days.map { readDay(it.minusWeeks(1)) }
    val matched = selected.zip(previous).mapNotNull { (current, prior) ->
        if (current != null && prior != null) current to prior else null
    }

    return WeeklyDistractionReport(
        selected = distractionPeriodTotal(selected),
        previous = distractionPeriodTotal(previous),
        change = matched.takeIf { it.isNotEmpty() }?.let { pairs ->
            MatchedDistractionChange(
                observedDays = pairs.size,
                visitChange = pairs.sumOf { (current, prior) -> current.visits - prior.visits },
                estimatedMillisChange = pairs.sumOf { (current, prior) -> current.estimatedMillis - prior.estimatedMillis },
            )
        },
    )
}

private fun distractionPeriodTotal(days: List<DistractionTally?>): DistractionPeriodTotal? {
    val observed = days.filterNotNull()
    return if (observed.isEmpty()) null else DistractionPeriodTotal(
        observed.fold(DistractionTally(), DistractionTally::plus),
        observed.size,
    )
}
