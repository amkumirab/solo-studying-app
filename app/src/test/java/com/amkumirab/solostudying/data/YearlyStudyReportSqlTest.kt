package com.amkumirab.solostudying.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.data.entity.StudySessionEntity
import com.amkumirab.solostudying.data.repository.SoloStudyingRepository
import com.amkumirab.solostudying.domain.insights.YearlyStudyReport
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YearlyStudyReportSqlTest {
    private val zone = ZoneId.of("Europe/Rome")

    @Test
    fun `current year compares through local today and updates after a late session on a short day`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        try {
            val dao = db.soloStudyingDao()
            val repository = SoloStudyingRepository(db)
            val today = LocalDate.of(2025, 3, 30)
            val empty = repository.yearlyStudyReport(2020, today, zone).first()
            assertEquals(2025, empty.selected.period.year)
            assertNull(empty.previous)

            dao.insertSession(session(start("2024-01-01") - 1, 4_000))
            dao.insertSession(session(start("2024-01-01"), 120))
            dao.insertSession(session(start("2024-03-31") - 1, 240))
            dao.insertSession(session(start("2024-03-31"), 4_000))
            dao.insertSession(session(start("2025-01-01"), 900))
            dao.insertSession(session(start("2025-03-30"), 60))
            dao.insertSession(session(start("2025-03-31"), 4_000))

            withTimeout(10_000) {
                val reports = Channel<YearlyStudyReport>()
                launch { repository.yearlyStudyReport(null, today, zone).take(2).collect { reports.send(it) } }
                val initial = reports.receive()
                assertEquals(960L, initial.selected.studySeconds)
                assertEquals(360L, initial.previous?.studySeconds)
                assertEquals(3, initial.months.size)
                dao.insertSession(session(start("2025-03-31") - 1, 120))
                val updated = reports.receive()
                assertEquals(1_080L, updated.selected.studySeconds)
                assertEquals(2, updated.selected.activeDays)
                assertEquals(720L, updated.changeSeconds)
            }

            val past = repository.yearlyStudyReport(2024, today, zone).first()
            assertEquals(12, past.months.size)
            assertEquals(4_360L, past.selected.studySeconds)
            assertEquals(4_000L, past.previous?.studySeconds)
            assertEquals(2023, repository.yearlyStudyReport(2000, today, zone).first().selected.period.year)
            assertEquals(2025, repository.yearlyStudyReport(2027, today, zone).first().selected.period.year)
        } finally {
            db.close()
        }
    }

    private fun start(date: String) = LocalDate.parse(date).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun session(time: Long, seconds: Long) = StudySessionEntity(
        bossId = null, bossName = "Algorithms", durationSeconds = seconds, timestamp = time,
        xpEarned = 0, goldEarned = 0, wasCompleted = true,
    )
}
