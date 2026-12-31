package com.amkumirab.solostudying.domain.insights

import com.amkumirab.solostudying.data.entity.StudySessionEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

enum class InsightRange(val displayName: String, val dayCount: Int?) {
    Last7Days("7 DAYS", 7),
    Last30Days("30 DAYS", 30),
    AllTime("ALL TIME", null),
}

data class InsightBucket(
    val label: String,
    val studySeconds: Long,
    val targetSeconds: Long,
)

data class StudyActivity(val seconds: Long, val activeDays: Int) {
    val secondsPerActiveDay = if (activeDays > 0) seconds / activeDays else null
}

data class StudyInsights(
    val range: InsightRange,
    val buckets: List<InsightBucket>,
    val activity: StudyActivity,
    val previousActivity: StudyActivity?,
    val sessionCount: Int,
    val totalXp: Int,
    val totalGold: Int,
    val averageSessionSeconds: Long,
    val targetSeconds: Long,
    val targetCompletionPercent: Int,
    val bestDayLabel: String?,
    val bestDaySeconds: Long,
    val topSubject: String?,
    val topSubjectSeconds: Long,
) {
    val totalStudySeconds = activity.seconds
    val comparisonPercent = previousActivity?.seconds?.takeIf { it > 0L }?.let {
        (((totalStudySeconds - it).toDouble() / it) * 100.0).roundToInt()
    }
}

fun calculateStudyInsights(
    sessions: List<StudySessionEntity>,
    range: InsightRange,
    weekdayTargetMinutes: List<Int>,
    nowMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
    locale: Locale = Locale.getDefault(),
): StudyInsights {
    val normalizedTargets = normalizeInsightTargets(weekdayTargetMinutes)
    val todayStart = startOfDay(nowMillis, timeZone)
    val rangeStart = when (val days = range.dayCount) {
        null -> sessions.minOfOrNull { startOfDay(it.timestamp, timeZone) } ?: todayStart
        else -> addDays(todayStart, -(days - 1), timeZone)
    }
    val periodEnd = addDays(todayStart, 1, timeZone)
    val rangeSessions = sessions.filter { it.timestamp in rangeStart until periodEnd }
    val dailyTotals = rangeSessions.groupBy { startOfDay(it.timestamp, timeZone) }
        .mapValues { (_, records) -> records.sumOf { it.durationSeconds } }
    val buckets = if (range == InsightRange.AllTime) {
        buildMonthlyBuckets(
            rangeStart = rangeStart,
            periodEnd = periodEnd,
            weekdayTargetMinutes = normalizedTargets,
            timeZone = timeZone,
            locale = locale,
        ) { start, end ->
            rangeSessions.filter { it.timestamp in start until end }.sumOf { it.durationSeconds }
        }
    } else {
        buildDailyBuckets(
            rangeStart = rangeStart,
            periodEnd = periodEnd,
            dailyTotals = dailyTotals,
            weekdayTargetMinutes = normalizedTargets,
            timeZone = timeZone,
            locale = locale,
            compactLabels = range == InsightRange.Last7Days,
        )
    }

    val targetSeconds = sumDailyTargets(
        startMillis = rangeStart,
        endExclusiveMillis = periodEnd,
        weekdayTargetMinutes = normalizedTargets,
        timeZone = timeZone,
    )
    val subjectTotals = rangeSessions.groupBy { insightSubject(it.bossName, it.isFreeStudy) }
        .mapValues { (_, records) -> records.sumOf { it.durationSeconds } }

    val previousDailyTotals = range.dayCount?.let { days ->
        val previousStart = addDays(rangeStart, -days, timeZone)
        sessions
            .filter { it.timestamp in previousStart until rangeStart }
            .groupBy { startOfDay(it.timestamp, timeZone) }
            .mapValues { (_, records) -> records.sumOf { it.durationSeconds } }
    }

    return summarizeStudyInsights(
        range = range,
        buckets = buckets,
        dailyTotals = dailyTotals,
        previousDailyTotals = previousDailyTotals,
        sessionCount = rangeSessions.size,
        totalXp = rangeSessions.sumOf { it.xpEarned },
        totalGold = rangeSessions.sumOf { it.goldEarned },
        targetSeconds = targetSeconds,
        topSubject = subjectTotals.maxByOrNull { it.value },
        timeZone = timeZone,
        locale = locale,
    )
}

internal fun summarizeStudyInsights(
    range: InsightRange,
    buckets: List<InsightBucket>,
    dailyTotals: Map<Long, Long>,
    previousDailyTotals: Map<Long, Long>?,
    sessionCount: Int,
    totalXp: Int,
    totalGold: Int,
    targetSeconds: Long,
    topSubject: Map.Entry<String, Long>?,
    timeZone: TimeZone,
    locale: Locale,
): StudyInsights {
    val activity = dailyTotals.studyActivity()
    val totalStudySeconds = activity.seconds
    val bestDay = dailyTotals.maxByOrNull { it.value }
    return StudyInsights(
        range = range,
        buckets = buckets,
        activity = activity,
        previousActivity = previousDailyTotals?.studyActivity(),
        sessionCount = sessionCount,
        totalXp = totalXp,
        totalGold = totalGold,
        averageSessionSeconds = if (sessionCount == 0) 0L else totalStudySeconds / sessionCount,
        targetSeconds = targetSeconds,
        targetCompletionPercent = if (targetSeconds <= 0L) 0 else {
            ((totalStudySeconds.toDouble() / targetSeconds) * 100.0).roundToInt()
        },
        bestDayLabel = bestDay?.let {
            SimpleDateFormat("EEE, d MMM", locale).apply { this.timeZone = timeZone }
                .format(it.key)
        },
        bestDaySeconds = bestDay?.value ?: 0L,
        topSubject = topSubject?.key,
        topSubjectSeconds = topSubject?.value ?: 0L,
    )
}

private fun Map<Long, Long>.studyActivity() = StudyActivity(values.sum(), values.count { it > 0 })

private fun buildDailyBuckets(
    rangeStart: Long,
    periodEnd: Long,
    dailyTotals: Map<Long, Long>,
    weekdayTargetMinutes: List<Int>,
    timeZone: TimeZone,
    locale: Locale,
    compactLabels: Boolean,
): List<InsightBucket> {
    val labelFormat = SimpleDateFormat(if (compactLabels) "EEE" else "d MMM", locale).apply {
        this.timeZone = timeZone
    }
    val buckets = mutableListOf<InsightBucket>()
    var dayStart = rangeStart
    while (dayStart < periodEnd) {
        val calendar = Calendar.getInstance(timeZone).apply { timeInMillis = dayStart }
        buckets += InsightBucket(
            label = labelFormat.format(dayStart),
            studySeconds = dailyTotals[dayStart] ?: 0L,
            targetSeconds = targetMinutesForDay(calendar.get(Calendar.DAY_OF_WEEK), weekdayTargetMinutes) * 60L,
        )
        dayStart = addDays(dayStart, 1, timeZone)
    }
    return buckets
}

internal fun buildMonthlyBuckets(
    rangeStart: Long,
    periodEnd: Long,
    weekdayTargetMinutes: List<Int>,
    timeZone: TimeZone,
    locale: Locale,
    studySecondsBetween: (Long, Long) -> Long,
): List<InsightBucket> {
    val labelFormat = SimpleDateFormat("MMM yy", locale).apply { this.timeZone = timeZone }
    return insightMonthStarts(rangeStart, periodEnd, timeZone).map { monthStart ->
        val bucketEnd = minOf(addMonths(monthStart, 1, timeZone), periodEnd)
        InsightBucket(
            label = labelFormat.format(monthStart),
            studySeconds = studySecondsBetween(monthStart, bucketEnd),
            targetSeconds = sumDailyTargets(
                startMillis = maxOf(monthStart, rangeStart),
                endExclusiveMillis = bucketEnd,
                weekdayTargetMinutes = weekdayTargetMinutes,
                timeZone = timeZone,
            ),
        )
    }.toList()
}

internal fun insightMonthStarts(rangeStart: Long, periodEnd: Long, timeZone: TimeZone): Sequence<Long> =
    generateSequence(startOfMonth(rangeStart, timeZone)) { addMonths(it, 1, timeZone) }
        .takeWhile { it < periodEnd }

internal fun sumDailyTargets(
    startMillis: Long,
    endExclusiveMillis: Long,
    weekdayTargetMinutes: List<Int>,
    timeZone: TimeZone,
): Long {
    var totalMinutes = 0L
    var dayStart = startMillis
    while (dayStart < endExclusiveMillis) {
        val dayOfWeek = Calendar.getInstance(timeZone).apply { timeInMillis = dayStart }
            .get(Calendar.DAY_OF_WEEK)
        totalMinutes += targetMinutesForDay(dayOfWeek, weekdayTargetMinutes)
        dayStart = addDays(dayStart, 1, timeZone)
    }
    return totalMinutes * 60L
}

private fun targetMinutesForDay(dayOfWeek: Int, targets: List<Int>): Int = when (dayOfWeek) {
    Calendar.MONDAY -> targets[0]
    Calendar.TUESDAY -> targets[1]
    Calendar.WEDNESDAY -> targets[2]
    Calendar.THURSDAY -> targets[3]
    Calendar.FRIDAY -> targets[4]
    Calendar.SATURDAY -> targets[5]
    Calendar.SUNDAY -> targets[6]
    else -> targets[0]
}

internal fun normalizeInsightTargets(minutes: List<Int>): List<Int> =
    minutes.takeIf { it.size == 7 }?.map { it.coerceAtLeast(0) } ?: List(7) { 45 }

internal fun insightSubject(bossName: String?, isFreeStudy: Boolean): String {
    val rawName = bossName?.takeIf { it.isNotBlank() }
        ?: if (isFreeStudy) "Free Study" else "Study Session"
    return rawName.substringBefore(" (")
}

internal fun startOfDay(millis: Long, timeZone: TimeZone): Long = Calendar.getInstance(timeZone).apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun startOfMonth(millis: Long, timeZone: TimeZone): Long = Calendar.getInstance(timeZone).apply {
    timeInMillis = millis
    set(Calendar.DAY_OF_MONTH, 1)
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

internal fun addDays(millis: Long, days: Int, timeZone: TimeZone): Long =
    Calendar.getInstance(timeZone).apply {
        timeInMillis = millis
        add(Calendar.DAY_OF_YEAR, days)
    }.timeInMillis

private fun addMonths(millis: Long, months: Int, timeZone: TimeZone): Long =
    Calendar.getInstance(timeZone).apply {
        timeInMillis = millis
        add(Calendar.MONTH, months)
    }.timeInMillis
