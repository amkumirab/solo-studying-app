package com.amkumirab.solostudying.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.data.entity.StudySessionEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReminderStudyTotalsTest {
    @Test fun `daily and weekly reminder totals use inclusive boundaries and ignore older rows`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        try {
            val dao = database.soloStudyingDao()
            val empty = dao.getReminderStudyTotals(todayStart = 2_000, weekStart = 1_000)
            assertEquals(0L, empty.todaySeconds)
            assertEquals(0L, empty.weekSeconds)
            for ((timestamp, elapsed) in listOf(999L to 500L, 1_000L to 25L, 1_999L to 60L, 2_000L to 120L)) {
                dao.insertSession(StudySessionEntity(
                    bossId = null, bossName = null, durationSeconds = elapsed, timestamp = timestamp,
                    xpEarned = 0, goldEarned = 0, wasCompleted = true, isFreeStudy = true,
                ))
            }
            val totals = dao.getReminderStudyTotals(todayStart = 2_000, weekStart = 1_000)
            assertEquals(120L, totals.todaySeconds)
            assertEquals(205L, totals.weekSeconds)
        } finally {
            database.close()
        }
    }
}
