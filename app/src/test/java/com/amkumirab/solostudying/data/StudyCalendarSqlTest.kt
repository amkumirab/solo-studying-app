package com.amkumirab.solostudying.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.data.entity.StudySessionEntity
import com.amkumirab.solostudying.data.repository.SoloStudyingRepository
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudyCalendarSqlTest {
    private val zone = ZoneId.of("Europe/Rome")
    private val today = LocalDate.of(2024, 10, 27)

    @Test
    fun `year totals exclude adjacent years and future days and match selected-day details`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        try {
            val dao = db.soloStudyingDao()
            val repo = SoloStudyingRepository(db)
            val first = today.withDayOfYear(1)
            dao.insertSession(session(start(first) - 1, 3_600))
            dao.insertSession(session(start(first), 30))
            dao.insertSession(session(start(today) - 1, 150))
            dao.insertSession(session(start(today), 300))
            dao.insertSession(session(start(today.plusDays(1)) - 1, 900))
            dao.insertSession(session(start(today.plusDays(1)), 4_000))

            val calendar = repo.studyCalendar(2024, today, zone).first()
            val (from, until) = calendar.period.dayBounds(today)
            val details = repo.sessionsBetween(from, until).first()

            assertEquals(1_380L, calendar.studySeconds)
            assertEquals(3, calendar.activeDays)
            assertEquals(2023, calendar.earliestYear)
            assertEquals(details.sumOf { it.durationSeconds }, calendar.day(today)?.studySeconds)
            assertEquals(details.size, calendar.day(today)?.sessionCount)
            assertEquals(listOf(900L, 300L), details.map { it.durationSeconds })
            assertFalse(calendar.period.canInspect(today.plusDays(1)))
        } finally {
            db.close()
        }
    }

    private fun start(date: LocalDate) = date.atStartOfDay(zone).toInstant().toEpochMilli()

    private fun session(time: Long, seconds: Long) = StudySessionEntity(
        bossId = null, bossName = "Study", durationSeconds = seconds, timestamp = time,
        xpEarned = 0, goldEarned = 0, wasCompleted = true, isFreeStudy = false,
    )
}
