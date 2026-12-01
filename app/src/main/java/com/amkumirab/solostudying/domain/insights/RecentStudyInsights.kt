package com.amkumirab.solostudying.domain.insights

import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone

data class InsightSessionGroup(
    val dayStart: Long,
    val bossName: String?,
    val isFreeStudy: Boolean,
    val studySeconds: Long,
    val sessionCount: Int,
    val xp: Long,
    val gold: Long,
)

internal class RecentInsightPeriod(
    val range: InsightRange,
    today: LocalDate,
    val zoneId: ZoneId,
) {
    private val days = requireNotNull(range.dayCount)
    private val firstDay = today.minusDays(2L * days - 1L)
    private val dates = List(2 * days + 1) { firstDay.plusDays(it.toLong()) }
    val starts = dates.map { it.atStartOfDay(zoneId).toInstant().toEpochMilli() }
    val currentStart = starts[days]
    val currentDays = dates.zip(starts).subList(days, 2 * days)
}

internal fun calculateRecentStudyInsights(
    period: RecentInsightPeriod,
    groups: List<InsightSessionGroup>,
    weekdayTargetMinutes: List<Int>,
    locale: Locale = Locale.getDefault(),
): StudyInsights {
    val targets = normalizeInsightTargets(weekdayTargetMinutes)
    val timeZone = TimeZone.getTimeZone(period.zoneId.id)
    val labelFormat = SimpleDateFormat(
        if (period.range == InsightRange.Last7Days) "EEE" else "d MMM",
        locale,
    ).apply { this.timeZone = timeZone }

    // The query orders groups by their newest session, including the ID tie-breaker.
    // Insertion order makes equal totals choose the same highlight as full history.
    val dailyTotals = linkedMapOf<Long, Long>()
    val subjectTotals = linkedMapOf<String, Long>()
    var sessionCount = 0
    var xp = 0L
    var gold = 0L
    var previousSeconds = 0L
    for (group in groups) {
        if (group.dayStart < period.currentStart) {
            previousSeconds += group.studySeconds
            continue
        }
        val subject = insightSubject(group.bossName, group.isFreeStudy)
        dailyTotals[group.dayStart] = (dailyTotals[group.dayStart] ?: 0L) + group.studySeconds
        subjectTotals[subject] = (subjectTotals[subject] ?: 0L) + group.studySeconds
        sessionCount += group.sessionCount
        xp += group.xp
        gold += group.gold
    }

    val buckets = period.currentDays.map { (day, start) ->
        InsightBucket(
            label = labelFormat.format(start),
            studySeconds = dailyTotals[start] ?: 0L,
            targetSeconds = targets[day.dayOfWeek.value - 1] * 60L,
        )
    }
    return summarizeStudyInsights(
        range = period.range,
        buckets = buckets,
        totalStudySeconds = dailyTotals.values.sum(),
        sessionCount = sessionCount,
        totalXp = xp.toInt(),
        totalGold = gold.toInt(),
        targetSeconds = buckets.sumOf { it.targetSeconds },
        bestDay = dailyTotals.maxByOrNull { it.value },
        topSubject = subjectTotals.maxByOrNull { it.value },
        previousSeconds = previousSeconds,
        timeZone = timeZone,
        locale = locale,
    )
}
