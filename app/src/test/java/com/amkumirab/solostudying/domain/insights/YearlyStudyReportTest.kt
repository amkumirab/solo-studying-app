package com.amkumirab.solostudying.domain.insights

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YearlyStudyReportTest {
    private val zone = ZoneId.of("Europe/Rome")

    @Test
    fun `a leap day in the selected year counts for February and active days but not the change`() {
        val report = YearlyStudyReport(
            calendar("2024-02-29", "2024-01-03" to 900L, "2024-02-29" to 600L),
            calendar("2023-02-28", "2023-02-28" to 1_200L),
        )

        assertEquals(1_500L, report.selected.studySeconds)
        assertEquals(2, report.selected.activeDays)
        assertEquals(listOf(900L, 600L), report.months.map { it.studySeconds })
        assertEquals(listOf(0L, 1_200L), report.months.map { it.priorStudySeconds })
        assertEquals(-300L, report.changeSeconds)
        assertEquals(LocalDate.of(2024, 2, 29), report.excludedDate)
    }

    @Test
    fun `previous leap day stays in totals and does not shift the March comparison`() {
        val report = YearlyStudyReport(
            calendar("2025-03-01", "2025-03-01" to 900L),
            calendar("2024-03-01", "2024-02-29" to 3_600L, "2024-03-01" to 900L),
        )

        assertEquals(listOf(0L, 3_600L, 900L), report.months.map { it.priorStudySeconds })
        assertEquals(4_500L, report.previous?.studySeconds)
        assertEquals(0L, report.changeSeconds)
        assertEquals(LocalDate.of(2024, 2, 29), report.excludedDate)
    }

    @Test
    fun `missing history or only an unmatched leap day cannot imply an increase`() {
        val current = calendar("2025-04-01", "2025-04-01" to 120L)
        val firstYear = YearlyStudyReport(current, null)
        assertNull(firstYear.changeSeconds)
        assertNull(firstYear.months.first().priorStudySeconds)
        assertNull(YearlyStudyReport(current, calendar("2024-04-01")).changeSeconds)
        val leapOnly = calendar("2024-04-01", "2024-02-29" to 1_800L)
        assertNull(YearlyStudyReport(current, leapOnly).changeSeconds)
    }

    private fun calendar(through: String, vararg sessions: Pair<String, Long>): StudyCalendar {
        val end = LocalDate.parse(through)
        return StudyCalendar(StudyCalendarPeriod(end.year, end, zone), 2023, sessions.map { (date, seconds) ->
            StudyDayTotal(LocalDate.parse(date).atStartOfDay(zone).toInstant().toEpochMilli(), seconds, 1)
        })
    }
}
