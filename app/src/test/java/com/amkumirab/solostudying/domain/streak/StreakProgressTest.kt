package com.amkumirab.solostudying.domain.streak

import com.amkumirab.solostudying.data.entity.UserProfileEntity
import com.amkumirab.solostudying.ui.viewmodel.calculateMissedDayUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StreakProgressTest {
    private val lastStudy = LocalDate.of(2026, 3, 28)
    private val covered = UserProfileEntity(
        gold = 67, currentStreak = 4, longestStreak = 6, lastStudyDate = lastStudy.toString(),
        streakFreezePurchasedOn = "2026-03-29",
    )

    @Test fun `returning after one missed date defers the penalty without spending the freeze`() {
        val today = lastStudy.plusDays(2)
        assertEquals(null, calculateMissedDayUpdate(covered, today))
        val broken = checkNotNull(calculateMissedDayUpdate(covered, today.plusDays(1)))
        assertEquals(covered.copy(currentStreak = 0, gold = 42, redDungeonDays = 3), broken.profile)
        assertEquals(null, calculateMissedDayUpdate(broken.profile, today.plusDays(1)))
    }

    @Test fun `a late or invalid purchase cannot rescue an earlier gap`() {
        val today = lastStudy.plusDays(2)
        for (invalid in listOf("invalid", today.toString(), today.plusDays(1).toString())) {
            val late = covered.copy(streakFreezePurchasedOn = invalid)
            assertEquals(0, calculateMissedDayUpdate(late, today)?.profile?.currentStreak)
        }
    }

    @Test
    fun `consecutive study dates advance across daylight saving changes`() {
        val springForward = calculateStreakProgress(
            currentStreak = 4,
            longestStreak = 6,
            lastStudyDate = "2026-03-28",
            today = LocalDate.of(2026, 3, 29),
        )
        val fallBack = calculateStreakProgress(
            currentStreak = 5,
            longestStreak = 5,
            lastStudyDate = "2026-10-24",
            today = LocalDate.of(2026, 10, 25),
        )

        assertEquals(5, springForward.current)
        assertEquals(6, springForward.longest)
        assertTrue(springForward.advanced)
        assertEquals(6, fallBack.current)
        assertEquals(6, fallBack.longest)
        assertTrue(fallBack.advanced)
    }

    @Test
    fun `same date does not advance or repeat a streak reward`() {
        val progress = calculateStreakProgress(
            currentStreak = 7,
            longestStreak = 9,
            lastStudyDate = "2026-09-29",
            today = LocalDate.of(2026, 9, 29),
        )

        assertEquals(7, progress.current)
        assertEquals(9, progress.longest)
        assertFalse(progress.advanced)
    }

    @Test
    fun `missed or invalid dates restart the streak safely`() {
        val missedDay = calculateStreakProgress(
            currentStreak = 12,
            longestStreak = 12,
            lastStudyDate = "2026-09-26",
            today = LocalDate.of(2026, 9, 29),
        )
        val invalidDate = calculateStreakProgress(
            currentStreak = 4,
            longestStreak = 8,
            lastStudyDate = "not-a-date",
            today = LocalDate.of(2026, 9, 29),
        )

        assertEquals(1, missedDay.current)
        assertEquals(12, missedDay.longest)
        assertTrue(missedDay.advanced)
        assertEquals(1, invalidDate.current)
        assertEquals(8, invalidDate.longest)
        assertTrue(invalidDate.advanced)
    }
}
