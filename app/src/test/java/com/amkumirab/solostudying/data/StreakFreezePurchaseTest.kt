package com.amkumirab.solostudying.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.data.entity.RewardItemEntity
import com.amkumirab.solostudying.data.entity.UserProfileEntity
import com.amkumirab.solostudying.data.repository.RewardPurchaseStatus
import com.amkumirab.solostudying.data.repository.SoloStudyingRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StreakFreezePurchaseTest {
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(), SoloStudyingDatabase::class.java,
    ).build()
    private val repository = SoloStudyingRepository(database)
    private val today = LocalDate.of(2027, 1, 2)

    @After fun close() = database.close()

    @Test fun `competing purchases charge exactly once and never create a spendable reward`() = runBlocking {
        val original = UserProfileEntity(currentStreak = 6, gold = 400, xp = 87, totalGoldEarned = 590)
        repository.insertOrUpdateProfile(original)
        val results = List(8) { async { repository.purchaseStreakFreeze(today) } }.awaitAll()
        assertEquals(1, results.count { it })
        assertFalse(repository.purchaseStreakFreeze(today.plusWeeks(2)))
        assertEquals(original.copy(gold = 280, streakFreezePurchasedOn = "2027-01-02"), repository.getProfileSync())
        assertTrue(repository.allBalances.first().isEmpty())
        assertTrue(repository.allSessions.first().isEmpty())
    }

    @Test fun `purchase requires a profile and sufficient gold even for a custom reward of the same name`() = runBlocking {
        assertFalse(repository.purchaseStreakFreeze(today))
        val original = UserProfileEntity(gold = 120)
        repository.insertOrUpdateProfile(original)
        val custom = RewardItemEntity(name = "Streak Freeze", description = "", cost = 1, rewardType = "One-Time")
        assertEquals(RewardPurchaseStatus.Purchased, repository.purchaseReward(custom))
        assertFalse(repository.purchaseStreakFreeze(today))
        assertEquals(original.copy(gold = 119), repository.getProfileSync())
    }

    @Test fun `seven calendar days must pass after the protected date before restocking`() = runBlocking {
        val original = UserProfileEntity(gold = 120, lastProtectedDate = "2026-12-26")
        repository.insertOrUpdateProfile(original)
        assertFalse(repository.purchaseStreakFreeze(today.minusDays(1)))
        assertEquals(original, repository.getProfileSync())
        assertTrue(repository.purchaseStreakFreeze(today))
        assertEquals(original.copy(gold = 0, streakFreezePurchasedOn = today.toString()), repository.getProfileSync())
    }
}
