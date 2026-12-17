package com.amkumirab.solostudying.domain.insights

import com.amkumirab.solostudying.domain.planner.StudyBlock
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeeklyStudyReportTest {
    private val zone = ZoneId.of("Europe/Rome")
    private val today = LocalDate.of(2025, 1, 1)

    @Test
    fun `a partial week only compares the same weekdays across a year boundary`() {
        val period = WeeklyStudyPeriod(null, today, today.minusWeeks(3), zone)
        val start = LocalDate.of(2024, 12, 30)
        val report = WeeklyStudyReport(period, listOf(
            total(start, 1_200),
            total(today, 900),
            total(start.minusWeeks(1), 600),
            total(today.minusWeeks(1), 1_800),
            total(today.minusWeeks(1).plusDays(1), 9_000),
            total(today.plusDays(1), 8_000),
        ))

        assertEquals(start, period.weekStart)
        assertEquals(today, period.throughDay)
        assertEquals(today.minusWeeks(1), period.priorThroughDay)
        assertEquals(listOf(1_200L, 0L, 900L), report.days.map { it.studySeconds })
        assertEquals(listOf(600L, 0L, 1_800L), report.days.map { it.priorStudySeconds })
        assertEquals(2_100L, report.studySeconds)
        assertEquals(2_400L, report.priorStudySeconds)
        assertEquals(-300L, report.changeSeconds)
        assertEquals(2, report.activeDays)
        assertEquals(2, report.priorActiveDays)
    }

    @Test
    fun `completed weeks use all seven local days including a short DST Sunday`() {
        val sunday = LocalDate.of(2025, 3, 30)
        val period = WeeklyStudyPeriod(sunday, sunday.plusDays(4), sunday.minusWeeks(2), zone)

        assertEquals(sunday.minusDays(6), period.weekStart)
        assertEquals(sunday, period.throughDay)
        assertEquals(sunday.minusWeeks(1), period.priorThroughDay)
        assertEquals(15, period.queryBoundaries.size)
        val intervals = period.queryBoundaries.zipWithNext { start, end -> (end - start) / 3_600_000 }
        assertEquals(List(13) { 24L } + 23L, intervals)
    }

    @Test
    fun `navigation is limited to calendar weeks from first recorded activity to this week`() {
        val oldestRecord = today.minusWeeks(3)
        val oldest = WeeklyStudyPeriod(today.minusYears(1), today, oldestRecord, zone)
        val newest = WeeklyStudyPeriod(today.plusWeeks(1), today, oldestRecord, zone)
        val empty = WeeklyStudyPeriod(today.minusWeeks(1), today, null, zone)

        assertEquals(oldest.earliestWeek, oldest.weekStart)
        assertEquals(newest.currentWeek, newest.weekStart)
        assertEquals(empty.currentWeek, empty.weekStart)
        assertEquals(empty.earliestWeek, empty.currentWeek)
        assertEquals(9L, ChronoUnit.DAYS.between(empty.priorWeekStart, empty.throughDay))
    }

    @Test
    fun `planned and recorded focus use the same local dates and ignore future blocks`() {
        val monday = today.minusDays(2)
        val schedule = WeeklyStudySchedule.from(listOf(
            StudyBlock(1, 1, monday, 30),
            StudyBlock(2, 2, monday, 20),
            StudyBlock(3, 1, today, 25),
            StudyBlock(4, 1, today.plusDays(2), 60),
            StudyBlock(5, 2, monday.minusWeeks(1), 90),
        ))
        val report = WeeklyStudyReport(
            WeeklyStudyPeriod(null, today, schedule.firstScheduledDate, zone),
            listOf(total(monday.plusDays(1), 2_400), total(today, 900)),
            schedule,
        )

        assertTrue(report.hasPlanForWeek)
        assertEquals(listOf(3_000L, 0L, 1_500L), report.days.map { it.plannedSeconds })
        assertEquals(listOf(0L, 2_400L, 900L), report.days.map { it.studySeconds })
        assertEquals(4_500L, report.plannedSeconds)
        assertEquals(-1_200L, report.planDifferenceSeconds)
    }

    @Test
    fun `later blocks distinguish a plan with no focus due yet from a week without a plan`() {
        val period = WeeklyStudyPeriod(null, today, null, zone)
        val recorded = listOf(total(today, 600))
        val laterThisWeek = WeeklyStudySchedule.from(listOf(StudyBlock(1, 1, today.plusDays(1), 30)))
        val anotherWeek = WeeklyStudySchedule.from(listOf(StudyBlock(1, 1, today.plusWeeks(1), 30)))
        val unreadable = WeeklyStudySchedule(readFailed = true)

        assertTrue(WeeklyStudyReport(period, recorded, laterThisWeek).hasPlanForWeek)
        assertEquals(0L, WeeklyStudyReport(period, recorded, laterThisWeek).plannedSeconds)
        assertFalse(WeeklyStudyReport(period, recorded, anotherWeek).hasPlanForWeek)
        assertFalse(WeeklyStudyReport(period, recorded).hasPlanForWeek)
        assertTrue(WeeklyStudyReport(period, recorded, unreadable).planReadFailed)
        assertEquals(600L, WeeklyStudyReport(period, recorded, unreadable).studySeconds)
    }

    private fun total(day: LocalDate, seconds: Long) =
        StudyDayTotal(day.atStartOfDay(zone).toInstant().toEpochMilli(), seconds, 1)
}
