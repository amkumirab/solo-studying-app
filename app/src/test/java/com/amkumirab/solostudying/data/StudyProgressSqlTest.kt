package com.amkumirab.solostudying.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.data.entity.BossEntity
import com.amkumirab.solostudying.data.entity.StudySessionEntity
import com.amkumirab.solostudying.data.repository.SoloStudyingRepository
import com.amkumirab.solostudying.domain.insights.InsightRange
import com.amkumirab.solostudying.domain.session.SessionReadPeriod
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudyProgressSqlTest {
    private val db = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(), SoloStudyingDatabase::class.java,
    ).build()
    private val dao = db.soloStudyingDao()
    private val repository = SoloStudyingRepository(db)
    private val period = SessionReadPeriod(LocalDate.of(2025, 3, 30), ZoneId.of("Europe/Rome"))

    @After fun close() = db.close()

    private fun start(daysAgo: Long) =
        period.today.minusDays(daysAgo).atStartOfDay(period.zoneId).toInstant().toEpochMilli()

    private suspend fun save(time: Long, seconds: Long, name: String = "Art", goal: Int? = null) {
        dao.insertSession(StudySessionEntity(
            bossId = goal, bossName = name, durationSeconds = seconds, timestamp = time,
            xpEarned = 0, goldEarned = 0, wasCompleted = true,
        ))
    }

    @Test fun `compares adjacent local windows including a short Sunday and keeps previous only rows`() = runBlocking {
        save(start(59) - 1, 1000)
        save(start(59), 100)
        save(start(29), 50)
        save(start(13), 25, "Logic")
        save(start(6) - 1, 10)
        save(start(6), 15)
        save(period.todayMillis, 0, "Empty")
        save(period.tomorrowMillis - 1, 5)
        save(period.tomorrowMillis, 500)
        val week = repository.subjectProgress(InsightRange.Last7Days, period, emptyMap()).first()
        assertEquals(listOf("Art", "Logic"), week.map { it.name })
        assertEquals(listOf(20L, 0L), week.map { it.seconds })
        assertEquals(listOf(10L, 25L), week.map { it.previousSeconds })
        assertEquals(listOf(2, 0), week.map { it.sessionCount })
        val month = repository.subjectProgress(InsightRange.Last30Days, period, emptyMap()).first()
        assertEquals(80L, month.first().seconds)
        assertEquals(100L, month.first().previousSeconds)
        val lifetime = repository.subjectProgress(InsightRange.AllTime, period, emptyMap()).first()
        assertEquals(1_205L, lifetime.sumOf { it.seconds })
        assertNull(lifetime.first().previousSeconds)
    }

    @Test fun `a removed goal keeps its time and latest title without a current target`() = runBlocking {
        val goal = BossEntity(8, "Database systems", "Easy", 120, timeSpentSeconds = 600L)
        dao.insertBoss(goal)
        save(start(2), 300, "SQL: Queries", 8)
        save(start(1), 300, "SQL (Manual Conquest)", 8)
        val rows = repository.subjectProgress(InsightRange.Last7Days, period, emptyMap())
        val active = rows.first().single()
        assertEquals(goal.name, active.name)
        assertEquals(6_600L, active.target!!.remainingSeconds)
        dao.archiveBoss(8, period.todayMillis)
        val archived = rows.first().single()
        assertEquals("SQL", archived.name)
        assertEquals(600L, archived.seconds)
        assertNull(archived.target)
    }
}
