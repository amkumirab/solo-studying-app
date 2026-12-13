package com.amkumirab.solostudying.domain.insights

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyCalendarTest {
    private val zone = ZoneId.of("Europe/Rome")

    @Test
    fun `leap years align to Monday and keep future dates distinct from inactive dates`() {
        val today = LocalDate.of(2024, 3, 1)
        val period = StudyCalendarPeriod(2024, today, zone)
        assertEquals(366, period.weeks.flatten().filterNotNull().size)
        assertEquals(DayOfWeek.MONDAY, period.weeks.first().first()?.dayOfWeek)
        assertNull(period.weeks.last().last())
        assertTrue(period.canInspect(today))
        assertFalse(period.canInspect(today.plusDays(1)))
        assertEquals(62, period.queryBoundaries.size)
    }

    @Test
    fun `day intervals reflect both daylight saving changes`() {
        val period = StudyCalendarPeriod(2024, LocalDate.of(2024, 12, 31), zone)
        val (springStart, springEnd) = period.dayBounds(LocalDate.of(2024, 3, 31))
        val (autumnStart, autumnEnd) = period.dayBounds(LocalDate.of(2024, 10, 27))

        assertEquals(23 * 3_600_000L, springEnd - springStart)
        assertEquals(25 * 3_600_000L, autumnEnd - autumnStart)
    }

    @Test
    fun `colors use stable time thresholds across every year`() {
        assertEquals(listOf(0, 1, 1, 2, 3, 4), listOf(0L, 1L, 1_799L, 1_800L, 3_600L, 7_200L)
            .map(::studyCalendarLevel))
    }
}
