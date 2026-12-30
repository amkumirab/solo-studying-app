package com.amkumirab.solostudying.domain.insights

import com.amkumirab.solostudying.domain.session.DistractionTally
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MonthlyDistractionReportTest {
    private val zone = ZoneId.of("Europe/Rome")

    @Test fun `extra March dates count once without borrowing the last day of February`() {
        val march = YearMonth.of(2025, 3)
        val february = march.minusMonths(1)
        val period = MonthlyStudyPeriod(march, march.atEndOfMonth(), february.atDay(1), zone)
        val saved = mapOf(
            february.atDay(28) to DistractionTally(4, 10_000),
            march.atDay(28) to DistractionTally(1, 15_000),
            march.atDay(30) to DistractionTally(2, 500),
        )
        val report = monthlyDistractionReport(period, saved::get)

        assertEquals(DistractionPeriodTotal(DistractionTally(3, 15_500), 2), report.selected)
        assertEquals(DistractionPeriodTotal(DistractionTally(4, 10_000), 1), report.previous)
        assertEquals(MatchedDistractionChange(1, -3, 5_000), report.change)
        assertEquals(listOf(march.atDay(28), march.atDay(30)), report.days.map { it.date })
        assertNull(report.days.last().previousDate)
    }

    @Test fun `leap day is paired and missing observations stay distinct from recorded zeros`() {
        val march = YearMonth.of(2024, 3)
        val leapDay = LocalDate.of(2024, 2, 29)
        val period = MonthlyStudyPeriod(null, march.atDay(29), leapDay, zone)
        val saved = mapOf(
            leapDay.minusDays(1) to DistractionTally(2, 800),
            leapDay to DistractionTally(1, 400),
            march.atDay(29) to DistractionTally(),
            march.atDay(30) to DistractionTally(9, 3_000),
        )
        val report = monthlyDistractionReport(period, saved::get)

        assertEquals(DistractionPeriodTotal(DistractionTally(), 1), report.selected)
        assertEquals(DistractionPeriodTotal(DistractionTally(3, 1_200), 2), report.previous)
        assertEquals(MatchedDistractionChange(1, -1, -400), report.change)
        assertNull(report.days.first().selected)
        assertEquals(leapDay, report.days.last().previousDate)
    }

    @Test fun `partial January excludes later December dates and does not compare unpaired days`() {
        val today = LocalDate.of(2026, 1, 2)
        val december = today.minusMonths(1)
        val period = MonthlyStudyPeriod(null, today, december, zone)
        val report = monthlyDistractionReport(period) { date ->
            when (date) {
                today.minusDays(1), december -> DistractionTally()
                today.plusDays(1), december.plusDays(1) -> DistractionTally(8, 60_000)
                else -> null
            }
        }

        assertNull(report.change)
        assertEquals(2, report.days.size)
        assertEquals(december, report.days.last().previousDate)
        assertEquals(DistractionPeriodTotal(DistractionTally(), 1), report.selected)
        assertEquals(DistractionPeriodTotal(DistractionTally(), 1), report.previous)
    }
}
