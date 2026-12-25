package com.amkumirab.solostudying.domain.insights

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyPatternsTest {
    private val totals = StudyPatternTotals(ZoneId.of("Europe/Rome"))

    @Test
    fun `weekdays rank by seconds while hours rank by sessions saved`() {
        record("2025-01-05T23:10:00Z", 3_600)
        record("2025-01-13T17:20:00Z", 120)
        record("2025-01-14T17:20:00Z", 900, count = 2)

        val report = totals.snapshot()
        assertEquals(3_720L, report.weekdaySeconds.getValue(DayOfWeek.MONDAY))
        assertEquals(listOf(DayOfWeek.MONDAY), report.topWeekdays)
        assertEquals(1, report.hourlySaves[0])
        assertEquals(3, report.hourlySaves[18])
        assertEquals(listOf(18), report.topHours)
        assertEquals(4, report.sessionCount)
    }

    @Test
    fun `both occurrences of a repeated local hour belong to the same bucket`() {
        record("2025-10-26T00:15:00Z", 300)
        record("2025-10-26T01:15:00Z", 600)
        val report = totals.snapshot()
        assertEquals(900L, report.weekdaySeconds.getValue(DayOfWeek.SUNDAY))
        assertEquals(2, report.hourlySaves[2])
    }

    @Test
    fun `ties preserve calendar order instead of picking an arbitrary winner`() {
        record("2025-01-12T19:00:00Z", 600)
        record("2025-01-06T09:00:00Z", 600)
        val report = totals.snapshot()
        assertEquals(listOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY), report.topWeekdays)
        assertEquals(listOf(10, 20), report.topHours)
    }

    @Test
    fun `empty history has no peaks`() {
        val report = totals.snapshot()
        assertEquals(0, report.sessionCount)
        assertTrue(report.topHours.isEmpty())
        assertTrue(report.topWeekdays.isEmpty())
    }

    private fun record(time: String, seconds: Long, count: Int = 1) {
        totals.add(StudyTimeGroup(Instant.parse(time).toEpochMilli(), seconds, count))
    }
}
