package com.amkumirab.solostudying.domain.insights

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StudyConsistencyTest {
    private val zone = ZoneId.of("Europe/Rome")
    private val monday = LocalDate.of(2024, 12, 30)
    private val targets = listOf(30, 0, 40, 45, 50, 0, 0)

    @Test fun `a long Monday and extra study on a rest day cannot make up a short Wednesday`() {
        val period = WeeklyStudyPeriod(null, monday.plusDays(2), monday.minusWeeks(2), zone)
        val report = WeeklyStudyReport(period, listOf(
            total(monday, 7_200),
            total(monday.plusDays(1), 1),
            total(monday.plusDays(2), 2_399),
            total(monday.plusDays(3), 9_000),
            total(monday.minusWeeks(1), 1_800),
            total(monday.minusWeeks(1).plusDays(2), 2_400),
            total(monday.minusWeeks(1).plusDays(3), 4_500),
        ))

        val trend = report.consistency(targets)
        assertEquals(ConsistencyTotals(3, 3, 2, 1), trend.selected)
        assertEquals(50, trend.selected.goalPercent)
        assertEquals(trend.selected, trend.matched)
        assertEquals(ConsistencyTotals(3, 2, 2, 2), trend.previous)
        assertEquals(67, trend.previous.activePercent)
        assertEquals(100, trend.previous.goalPercent)
    }

    @Test fun `a new user starts on their first session and rest days have no goal rate`() {
        val tuesday = monday.plusDays(1)
        val report = WeeklyStudyReport(
            WeeklyStudyPeriod(null, tuesday, tuesday, zone), listOf(total(tuesday, 5)),
        )
        val trend = report.consistency(targets)
        assertEquals(ConsistencyTotals(1, 1, 0, 0), trend.selected)
        assertNull(trend.selected.goalPercent)
        assertNull(trend.previous.activePercent)
        assertNull(trend.matched.goalPercent)
    }

    @Test fun `March counts every day but compares only dates covered in February`() {
        val march = YearMonth.of(2025, 3)
        val firstSession = LocalDate.of(2025, 2, 27)
        val report = MonthlyStudyReport(
            MonthlyStudyPeriod(null, march.atEndOfMonth(), firstSession, zone),
            listOf(total(firstSession, 60), total(march.atDay(27), 59), total(march.atEndOfMonth(), 60)),
        )

        val trend = report.consistency(List(7) { 1 })
        assertEquals(ConsistencyTotals(31, 2, 31, 1), trend.selected)
        assertEquals(ConsistencyTotals(2, 1, 2, 0), trend.matched)
        assertEquals(ConsistencyTotals(2, 1, 2, 1), trend.previous)
    }

    @Test fun `matching calendar dates can have different weekday targets`() {
        val today = LocalDate.of(2025, 4, 1) // Tuesday follows a month starting on Saturday.
        val firstSession = today.minusMonths(1)
        val report = MonthlyStudyReport(
            MonthlyStudyPeriod(null, today, firstSession, zone),
            listOf(total(firstSession, 60), total(today, 60)),
        )
        val trend = report.consistency(listOf(0, 1, 0, 0, 0, 0, 0))
        assertEquals(100, trend.matched.goalPercent)
        assertNull(trend.previous.goalPercent)
    }

    @Test fun `leap day counts in the year but never stands in for February 28`() {
        val leap = LocalDate.of(2024, 2, 29)
        val selected = StudyCalendar(StudyCalendarPeriod(2024, leap, zone), 2022, listOf(total(leap, 60)))
        val prior = StudyCalendar(StudyCalendarPeriod(2023, leap.minusYears(1), zone), 2022,
            listOf(total(leap.minusYears(1), 60)))
        val trend = YearlyStudyReport(selected, prior).consistency(List(7) { 1 })
        assertEquals(ConsistencyTotals(60, 1, 60, 1), trend.selected)
        assertEquals(ConsistencyTotals(59, 0, 59, 0), trend.matched)
        assertEquals(ConsistencyTotals(59, 1, 59, 1), trend.previous)
    }

    @Test fun `a scheduled week without session history does not count as missed goals`() {
        val period = WeeklyStudyPeriod(monday, monday.plusWeeks(1), null, zone, monday)
        val trend = WeeklyStudyReport(period, emptyList()).consistency(targets)
        assertNull(trend.selected.activePercent)
        assertNull(trend.selected.goalPercent)
    }

    private fun total(date: LocalDate, seconds: Long) =
        StudyDayTotal(date.atStartOfDay(zone).toInstant().toEpochMilli(), seconds, 1)
}
