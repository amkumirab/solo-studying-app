package com.amkumirab.solostudying.domain.insights

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MonthlyStudyReportTest {
    private val zone = ZoneId.of("Europe/Rome")

    @Test
    fun `month to date only compares the same dates across a year boundary`() {
        val today = LocalDate.of(2026, 1, 15)
        val period = MonthlyStudyPeriod(null, today, today.minusMonths(2), zone)
        val report = MonthlyStudyReport(period, listOf(
            total(today.withDayOfMonth(1), 600),
            total(today, 900),
            total(today.plusDays(1), 30_000),
            total(today.minusMonths(1), 1_800),
            total(today.minusMonths(1).plusDays(1), 30_000),
        ))

        assertEquals(YearMonth.of(2026, 1), period.month)
        assertEquals(LocalDate.of(2025, 12, 15), period.priorThroughDay)
        assertEquals(today, report.days.last().date)
        assertEquals(1_500L, report.studySeconds)
        assertEquals(1_800L, report.priorStudySeconds)
        assertEquals(-300L, report.changeSeconds)
        assertEquals(2, report.activeDays)
        assertEquals(1, report.priorActiveDays)
    }

    @Test
    fun `extra dates remain in the full total but not in the leap February comparison`() {
        val march = YearMonth.of(2024, 3)
        val period = MonthlyStudyPeriod(march, LocalDate.of(2024, 4, 2), LocalDate.of(2024, 2, 1), zone)
        val report = MonthlyStudyReport(period, listOf(
            total(march.atDay(29), 600),
            total(march.atDay(30), 1_800),
            total(march.atEndOfMonth(), 1_200),
            total(LocalDate.of(2024, 2, 29), 1_200),
        ))

        assertEquals(29, period.comparableDays)
        assertEquals(31, report.days.size)
        assertEquals(3_600L, report.studySeconds)
        assertEquals(600L, report.comparableStudySeconds)
        assertEquals(-600L, report.changeSeconds)
        assertEquals(1, report.comparableActiveDays)
        assertNull(report.days.last().priorStudySeconds)
        assertEquals(23L, period.queryBoundaries.takeLast(2).let { (a, b) -> (b - a) / 3_600_000 })
    }

    @Test
    fun `a shorter selected month never includes the extra dates from the previous month`() {
        val february = YearMonth.of(2025, 2)
        val period = MonthlyStudyPeriod(february, LocalDate.of(2025, 3, 5), LocalDate.of(2025, 1, 1), zone)
        val report = MonthlyStudyReport(period, listOf(
            total(LocalDate.of(2025, 1, 28), 600),
            total(LocalDate.of(2025, 1, 29), 3_600),
            total(february.atEndOfMonth(), 600),
        ))

        assertEquals(28, period.comparableDays)
        assertEquals(1, report.priorActiveDays)
        assertEquals(0L, report.changeSeconds)
    }

    @Test
    fun `month selection clamps to real history and never navigates into the future`() {
        val today = LocalDate.of(2026, 1, 15)
        val oldest = today.minusMonths(3)
        assertEquals(YearMonth.from(oldest), MonthlyStudyPeriod(YearMonth.of(2025, 1), today, oldest, zone).month)
        assertEquals(YearMonth.from(today), MonthlyStudyPeriod(YearMonth.of(2027, 1), today, oldest, zone).month)
        val empty = MonthlyStudyPeriod(YearMonth.of(2025, 1), today, null, zone)
        assertEquals(empty.currentMonth, empty.earliestMonth)
        assertEquals(empty.currentMonth, empty.month)
    }

    private fun total(day: LocalDate, seconds: Long) =
        StudyDayTotal(day.atStartOfDay(zone).toInstant().toEpochMilli(), seconds, 1)
}
