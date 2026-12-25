package com.amkumirab.solostudying.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudyPatternsSqlTest {
    private val db = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(), SoloStudyingDatabase::class.java,
    ).build()
    private val dao = db.soloStudyingDao()
    private val repository = SoloStudyingRepository(db)
    private val period = SessionReadPeriod(LocalDate.of(2025, 3, 30), ZoneId.of("Europe/Rome"))

    @After fun close() = db.close()

    @Test
    fun `ranges include local midnight and exclude tomorrow and zero time saves`() = runBlocking {
        fun daysAgo(days: Long) = period.today.minusDays(days).atStartOfDay(period.zoneId).toInstant().toEpochMilli()
        dao.insertSession(session(daysAgo(29) - 1, 120))
        dao.insertSession(session(daysAgo(29), 60))
        dao.insertSession(session(daysAgo(6) - 1, 30))
        dao.insertSession(session(daysAgo(6), 15))
        dao.insertSession(session(period.todayMillis, 0))
        dao.insertSession(session(period.tomorrowMillis - 1, 5).copy(isFreeStudy = true, wasCompleted = false))
        dao.insertSession(session(period.tomorrowMillis, 500))

        val week = repository.studyPatterns(InsightRange.Last7Days, period).first()
        assertEquals(20L, week.weekdaySeconds.values.sum())
        assertEquals(2, week.sessionCount)
        assertEquals(listOf(0, 23), week.topHours)
        val month = repository.studyPatterns(InsightRange.Last30Days, period).first()
        assertEquals(110L, month.weekdaySeconds.values.sum())
        assertEquals(4, month.sessionCount)
        val lifetime = repository.studyPatterns(InsightRange.AllTime, period).first()
        assertEquals(230L, lifetime.weekdaySeconds.values.sum())
        assertEquals(5, lifetime.sessionCount)
    }

    @Test
    fun `pagination preserves multiple sessions saved at the same instant`() = runBlocking {
        db.withTransaction {
            repeat(520) { index ->
                val time = period.todayMillis + index
                dao.insertSession(session(time, 1))
                dao.insertSession(session(time, 2))
            }
        }
        val report = repository.studyPatterns(InsightRange.AllTime, period).first()
        assertEquals(1_040, report.hourlySaves[0])
        assertEquals(1_560L, report.weekdaySeconds.getValue(period.today.dayOfWeek))
    }

    private fun session(time: Long, seconds: Long) = StudySessionEntity(
        bossId = null, bossName = "Algorithms", durationSeconds = seconds, timestamp = time,
        xpEarned = 0, goldEarned = 0, wasCompleted = true,
    )
}
