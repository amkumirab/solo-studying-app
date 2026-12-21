package com.amkumirab.solostudying.domain.insights

import com.amkumirab.solostudying.domain.session.DistractionTally
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeeklyDistractionReportTest {
    private val monday = LocalDate.of(2024, 12, 30)
    private val wednesday = monday.plusDays(2)
    private val period = WeeklyStudyPeriod(null, wednesday, monday.minusWeeks(2), ZoneOffset.UTC)

    @Test
    fun `partial weeks include only elapsed weekdays and compare matching observed days`() {
        val totals = mapOf(
            monday to DistractionTally(1, 120_000),
            wednesday to DistractionTally(2, 60_000),
            monday.plusDays(3) to DistractionTally(20, 7_000),
            monday.minusWeeks(1) to DistractionTally(3, 300_000),
            monday.plusDays(1).minusWeeks(1) to DistractionTally(5, 90_000),
            monday.plusDays(3).minusWeeks(1) to DistractionTally(40, 35_000),
        )
        val report = weeklyDistractionReport(period, totals::get)

        assertEquals(DistractionPeriodTotal(DistractionTally(3, 180_000), 2), report.selected)
        assertEquals(DistractionPeriodTotal(DistractionTally(8, 390_000), 2), report.previous)
        assertEquals(MatchedDistractionChange(1, -2, -180_000), report.change)
    }

    @Test
    fun `weeks with observations on different weekdays have totals but no change`() {
        val totals = mapOf(monday to DistractionTally(3, 5_000), wednesday.minusWeeks(1) to DistractionTally(1, 400))
        val report = weeklyDistractionReport(period, totals::get)

        assertEquals(1, report.selected?.observedDays)
        assertEquals(1, report.previous?.observedDays)
        assertNull(report.change)
    }

    @Test
    fun `observed zero is distinguishable from missing history`() {
        val report = weeklyDistractionReport(period, mapOf(monday to DistractionTally())::get)

        assertEquals(DistractionPeriodTotal(DistractionTally(), 1), report.selected)
        assertNull(report.previous)
        assertNull(report.change)
    }
}
