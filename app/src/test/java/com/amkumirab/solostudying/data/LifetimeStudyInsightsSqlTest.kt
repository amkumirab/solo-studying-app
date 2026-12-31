package com.amkumirab.solostudying.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.data.entity.StudySessionEntity
import com.amkumirab.solostudying.data.repository.SoloStudyingRepository
import com.amkumirab.solostudying.domain.insights.InsightRange
import com.amkumirab.solostudying.domain.insights.calculateLifetimeStudyInsights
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
class LifetimeStudyInsightsSqlTest {
    private val zone = ZoneId.of("Europe/Rome")
    private val targets = listOf(20, 45, 0, 30, 60, 25, 30)

    @Test
    fun `lifetime summaries match history across batches and local months`() = runBlocking {
        withRepository { repository, db ->
            val now = startOf(2026, 3, 29)
            val september = startOf(2025, 9, 1)
            val october = startOf(2025, 10, 26)
            val dao = db.soloStudyingDao()
            val records = listOf(
                session(september - 1, "Physics (chapter 1)", 400),
                session(september, "Earlier goal", 200),
                session(october - 1, "\u2003", 60, isFree = true),
                session(october, null, 30),
                session(now, "Math", 600),
                session(now, "Physics (chapter 2)", 200),
                session(startOf(2026, 3, 30), "Tomorrow", 40_000),
            )
            records.forEach { dao.insertSession(it) }
            repeat(10) { dao.insertSession(session(now + it + 1L, "Practice", 1)) }

            val stored = repository.allSessions.first()
            val history = repository.lifetimeInsightHistory(now, zone).first()
            val insight = calculateLifetimeStudyInsights(history, targets, Locale.US)
            assertEquals(legacy(stored, now), insight)
            assertEquals("Math", insight.topSubject)
            assertEquals(8, insight.buckets.size)
            assertEquals(5, insight.activity.activeDays)
            assertEquals(300L, insight.activity.secondsPerActiveDay)
            assertEquals(0L, insight.buckets[4].studySeconds)
            assertTrue(history.groups.any { it.sessionCount == 10 })
            assertEquals(stored, repository.allSessions.first())
        }
    }

    @Test
    fun `empty and future only history keep the lifetime empty state`() = runBlocking {
        withRepository { repository, db ->
            val now = startOf(2026, 10, 25)
            val empty = repository.lifetimeInsightHistory(now, zone).first()
            assertEquals(legacy(emptyList(), now), calculateLifetimeStudyInsights(empty, targets, Locale.US))

            val future = session(startOf(2026, 11, 3), "Future study", 500)
            db.soloStudyingDao().insertSession(future)
            val futureOnly = repository.lifetimeInsightHistory(now, zone).first()
            assertEquals(legacy(listOf(future), now), calculateLifetimeStudyInsights(futureOnly, targets, Locale.US))
        }
    }

    @Test
    fun `midnight clock change preserves a chart boundary within the next month start`() = runBlocking {
        withRepository { repository, db ->
            val localZone = ZoneId.of("America/Asuncion")
            fun time(month: Int, day: Int, hour: Int, minute: Int = 0) =
                LocalDate.of(2023, month, day).atTime(hour, minute).atZone(localZone).toInstant().toEpochMilli()
            val now = time(11, 2, 12)
            val dao = db.soloStudyingDao()
            dao.insertSession(session(time(10, 1, 2), "Physics", 120))
            dao.insertSession(session(time(11, 1, 0, 30), "Physics", 180))
            dao.insertSession(session(time(11, 1, 1, 30), "Physics", 240))

            val stored = repository.allSessions.first()
            val history = repository.lifetimeInsightHistory(now, localZone).first()
            val expected = calculateStudyInsights(
                stored, InsightRange.AllTime, targets, now, TimeZone.getTimeZone(localZone.id), Locale.US,
            )
            assertEquals(expected, calculateLifetimeStudyInsights(history, targets, Locale.US))
            assertEquals(listOf(300L, 240L), expected.buckets.map { it.studySeconds })
            assertEquals(420L, expected.bestDaySeconds)
        }
    }

    private suspend fun withRepository(
        test: suspend (SoloStudyingRepository, SoloStudyingDatabase) -> Unit,
    ) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        try {
            test(SoloStudyingRepository(db), db)
        } finally {
            db.close()
        }
    }

    private fun legacy(sessions: List<StudySessionEntity>, now: Long) =
        calculateStudyInsights(sessions, InsightRange.AllTime, targets, now, TimeZone.getTimeZone(zone.id), Locale.US)

    private fun startOf(year: Int, month: Int, day: Int): Long =
        LocalDate.of(year, month, day).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun session(time: Long, name: String?, seconds: Long, isFree: Boolean = false) =
        StudySessionEntity(
            bossId = null, bossName = name, durationSeconds = seconds, timestamp = time,
            xpEarned = 7, goldEarned = 3, wasCompleted = true, isFreeStudy = isFree,
            note = "A stored note",
        )
}
