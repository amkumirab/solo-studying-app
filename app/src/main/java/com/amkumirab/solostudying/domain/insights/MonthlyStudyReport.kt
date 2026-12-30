package com.amkumirab.solostudying.domain.insights

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

internal data class MonthlyStudyPeriod(
    private val requestedMonth: YearMonth?,
    private val today: LocalDate,
    val firstSessionDate: LocalDate?,
    val zoneId: ZoneId,
) {
    val currentMonth: YearMonth = YearMonth.from(today)
    val earliestMonth: YearMonth = YearMonth.from(minOf(firstSessionDate ?: today, today))
    val month = (requestedMonth ?: currentMonth).coerceIn(earliestMonth, currentMonth)
    val throughDay: LocalDate = minOf(month.atEndOfMonth(), today)
    val priorMonth: YearMonth = month.minusMonths(1)
    val comparableDays = minOf(throughDay.dayOfMonth, priorMonth.lengthOfMonth())
    val priorThroughDay: LocalDate = priorMonth.atDay(comparableDays)

    val queryBoundaries = generateSequence(priorMonth.atDay(1)) { it.plusDays(1) }
        .takeWhile { it <= throughDay.plusDays(1) }
        .map { it.atStartOfDay(zoneId).toInstant().toEpochMilli() }
        .toList()
}

internal data class MonthlyStudyDay(
    val date: LocalDate,
    val studySeconds: Long,
    val priorStudySeconds: Long?,
)

internal data class MonthlyStudyReport(
    val period: MonthlyStudyPeriod,
    private val totals: List<StudyDayTotal>,
    val distractions: DistractionTrend = DistractionTrend(),
) {
    val days: List<MonthlyStudyDay> = totals.associateBy {
        Instant.ofEpochMilli(it.dayStart).atZone(period.zoneId).toLocalDate()
    }.let { byDate ->
        (1..period.throughDay.dayOfMonth).map { day ->
            val date = period.month.atDay(day)
            MonthlyStudyDay(
                date,
                byDate[date]?.studySeconds ?: 0L,
                if (day <= period.comparableDays) byDate[period.priorMonth.atDay(day)]?.studySeconds ?: 0L else null,
            )
        }
    }

    private val comparable = days.take(period.comparableDays)
    val studySeconds = days.sumOf { it.studySeconds }
    val comparableStudySeconds = comparable.sumOf { it.studySeconds }
    val priorStudySeconds = comparable.sumOf { it.priorStudySeconds ?: 0L }
    val changeSeconds = comparableStudySeconds - priorStudySeconds
    val activeDays = days.count { it.studySeconds > 0L }
    val comparableActiveDays = comparable.count { it.studySeconds > 0L }
    val priorActiveDays = comparable.count { (it.priorStudySeconds ?: 0L) > 0L }
}
