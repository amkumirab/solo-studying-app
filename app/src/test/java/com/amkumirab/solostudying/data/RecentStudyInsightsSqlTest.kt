package com.amkumirab.solostudying.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.data.entity.StudySessionEntity
import com.amkumirab.solostudying.data.repository.SoloStudyingRepository
import com.amkumirab.solostudying.domain.insights.InsightRange
import com.amkumirab.solostudying.domain.insights.RecentInsightPeriod
import com.amkumirab.solostudying.domain.insights.calculateRecentStudyInsights
import com.amkumirab.solostudying.domain.insights.calculateStudyInsights
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RecentStudyInsightsSqlTest {
    private val zone = ZoneId.of("Europe/Rome")
    private val targets = listOf(25, 30, 0, 60, 25, 40, 35)

    @Test
    fun `SQL summaries match legacy ranges through clock changes and ties`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        try {
            val dao = db.soloStudyingDao()
            val repository = SoloStudyingRepository(db)
            for (day in listOf(LocalDate.of(2026, 3, 29), LocalDate.of(2026, 10, 25))) {
                val today = startOf(day)
                val lastWeek = startOf(day.minusDays(7))
                val lastMonth = startOf(day.minusDays(30))
                val todayRows = listOf(
                    session(today, "Physics (chapter 1)", 90),
                    session(today, "Math", 120),
                    session(today - 1, "Physics (chapter 2)", 30),
                    session(today - 1, "\u2003", 60, isFree = true),
                    session(today - 2, null, 30),
                    session(lastWeek, "Previous week", 200),
                    session(lastWeek, "Another course", 120),
                    session(startOf(day.minusDays(8)), "No recorded time", 0),
                    session(lastMonth, "Previous month", 150),
                    session(startOf(day.minusDays(59)), "First at comparison boundary", 45),
                    session(startOf(day.minusDays(59)) - 1, "Too old", 10_000),
                    session(startOf(day.plusDays(1)), "Too new", 10_000),
                )
                todayRows.forEach { dao.insertSession(it) }
                repeat(24) { dao.insertSession(session(today + 1_000L + it, "Practice", 1)) }
                val all = repository.allSessions.first()

                for (range in listOf(InsightRange.Last7Days, InsightRange.Last30Days)) {
                    val period = RecentInsightPeriod(range, day, zone)
                    val rows = repository.recentInsightGroups(period).first()
                    assertTrue("Expected several practices to share a summary", rows.any { it.sessionCount >= 24 })
                    val summary = calculateRecentStudyInsights(period, rows, targets, Locale.US)
                    if (range == InsightRange.Last7Days) {
                        assertEquals(2, summary.activity.activeDays)
                        assertEquals(1, summary.previousActivity?.activeDays)
                        assertEquals(320L, summary.previousActivity?.secondsPerActiveDay)
                    }
                    assertEquals(
                        calculateStudyInsights(all, range, targets, today, TimeZone.getTimeZone(zone.id), Locale.US),
                        summary,
                    )
                }
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun `previous period alone does not populate the current summary`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        try {
            val day = LocalDate.of(2026, 11, 6)
            val range = InsightRange.Last7Days
            val previous = session(startOf(day.minusDays(7)), "Physics", 600)
            db.soloStudyingDao().insertSession(previous)
            val period = RecentInsightPeriod(range, day, zone)
            val rows = SoloStudyingRepository(db).recentInsightGroups(period).first()
            assertEquals(
                calculateStudyInsights(listOf(previous), range, targets, startOf(day), TimeZone.getTimeZone(zone.id), Locale.US),
                calculateRecentStudyInsights(period, rows, targets, Locale.US),
            )
        } finally {
            db.close()
        }
    }

    private fun startOf(day: LocalDate): Long = day.atStartOfDay(zone).toInstant().toEpochMilli()

    private fun session(time: Long, name: String?, seconds: Long, isFree: Boolean = false) =
        StudySessionEntity(
            bossId = null, bossName = name, durationSeconds = seconds, timestamp = time,
            xpEarned = 7, goldEarned = 3, wasCompleted = !isFree, isFreeStudy = isFree,
        )
}
