package com.amkumirab.solostudying.domain.insights

import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone
import java.util.TreeMap

// Each interval binds two values. Keep the batch below older SQLite bind limits.
internal const val MAX_INSIGHT_BATCH_DAYS = 120

internal class LifetimeInsightPeriod(todayMillis: Long, private val zoneId: ZoneId, earliest: Long?) {
    private val timeZone = TimeZone.getTimeZone(zoneId.id)
    private val todayStart = startOfDay(todayMillis, timeZone)
    val rangeStart = earliest?.let { startOfDay(it, timeZone) } ?: todayStart
    val endExclusive = addDays(todayStart, 1, timeZone)
    val hasSessions = earliest != null && earliest < endExclusive

    fun dayBatchesNewestFirst(): Sequence<List<Long>> = sequence {
        val monthStarts = insightMonthStarts(rangeStart, endExclusive, timeZone)
            .filter { it > rangeStart }.toList().asReversed().iterator()
        var monthStart = if (monthStarts.hasNext()) monthStarts.next() else rangeStart
        var cursor = endExclusive
        while (cursor > rangeStart) {
            val starts = mutableListOf(cursor)
            while (cursor > rangeStart && starts.size <= MAX_INSIGHT_BATCH_DAYS) {
                if (cursor == monthStart) {
                    monthStart = if (monthStarts.hasNext()) monthStarts.next() else rangeStart
                }
                val date = Instant.ofEpochMilli(cursor - 1).atZone(zoneId).toLocalDate()
                val dayStart = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
                // A legacy chart month boundary can fall partway through a local day.
                cursor = maxOf(dayStart, monthStart, rangeStart)
                starts += cursor
            }
            yield(starts.asReversed())
        }
    }
}

internal data class LifetimeInsightHistory(
    val rangeStart: Long,
    val endExclusive: Long,
    val zoneId: ZoneId,
    val groups: List<InsightSessionGroup>,
)

internal fun calculateLifetimeStudyInsights(
    history: LifetimeInsightHistory,
    weekdayTargetMinutes: List<Int>,
    locale: Locale = Locale.getDefault(),
): StudyInsights {
    val timeZone = TimeZone.getTimeZone(history.zoneId.id)
    val targets = normalizeInsightTargets(weekdayTargetMinutes)
    val dailyTotals = linkedMapOf<Long, Long>()
    val subjectTotals = linkedMapOf<String, Long>()
    val intervalTotals = TreeMap<Long, Long>()
    var sessionCount = 0
    var xp = 0L
    var gold = 0L
    // Both the batches and their groups are newest first, preserving highlight ties.
    for (group in history.groups) {
        val dayStart = startOfDay(group.dayStart, timeZone)
        val subject = insightSubject(group.bossName, group.isFreeStudy)
        dailyTotals[dayStart] = (dailyTotals[dayStart] ?: 0L) + group.studySeconds
        subjectTotals[subject] = (subjectTotals[subject] ?: 0L) + group.studySeconds
        intervalTotals[group.dayStart] = (intervalTotals[group.dayStart] ?: 0L) + group.studySeconds
        sessionCount += group.sessionCount
        xp += group.xp
        gold += group.gold
    }
    val buckets = buildMonthlyBuckets(history.rangeStart, history.endExclusive, targets, timeZone, locale) { start, end ->
        intervalTotals.subMap(start, true, end, false).values.sum()
    }
    return summarizeStudyInsights(
        range = InsightRange.AllTime,
        buckets = buckets,
        totalStudySeconds = dailyTotals.values.sum(),
        sessionCount = sessionCount,
        totalXp = xp.toInt(),
        totalGold = gold.toInt(),
        targetSeconds = sumDailyTargets(history.rangeStart, history.endExclusive, targets, timeZone),
        bestDay = dailyTotals.maxByOrNull { it.value },
        topSubject = subjectTotals.maxByOrNull { it.value },
        previousSeconds = null,
        timeZone = timeZone,
        locale = locale,
    )
}
