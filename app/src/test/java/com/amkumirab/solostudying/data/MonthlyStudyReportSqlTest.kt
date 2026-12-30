package com.amkumirab.solostudying.data

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.data.entity.StudySessionEntity
import com.amkumirab.solostudying.data.repository.SoloStudyingRepository
import com.amkumirab.solostudying.domain.insights.MonthlyStudyReport
import com.amkumirab.solostudying.domain.session.DistractionTally
import com.amkumirab.solostudying.focus.DistractionHistoryStore
import com.amkumirab.solostudying.ui.viewmodel.StatusViewModel
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MonthlyStudyReportSqlTest {
    @Test
    fun `monthly totals use local date boundaries and update from recorded sessions`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        try {
            val dao = db.soloStudyingDao()
            val repository = SoloStudyingRepository(db)
            val zone = ZoneId.of("Europe/Rome")
            val today = LocalDate.of(2025, 3, 10)
            fun start(day: LocalDate) = day.atStartOfDay(zone).toInstant().toEpochMilli()
            val first = today.withDayOfMonth(1)
            val priorFirst = first.minusMonths(1)
            dao.insertSession(session(start(priorFirst) - 1, 3_600))
            dao.insertSession(session(start(priorFirst), 120))
            dao.insertSession(session(start(today.minusMonths(1).plusDays(1)) - 1, 240))
            dao.insertSession(session(start(today.minusMonths(1).plusDays(1)), 4_000))
            dao.insertSession(session(start(first), 900))
            dao.insertSession(session(start(today.plusDays(1)), 4_000))

            withTimeout(10_000) {
                val reports = Channel<MonthlyStudyReport>()
                launch { repository.monthlyStudyReport(null, today, zone).take(2).collect { reports.send(it) } }
                val initial = reports.receive()
                assertEquals(900L, initial.studySeconds)
                assertEquals(360L, initial.priorStudySeconds)

                dao.insertSession(session(start(today.plusDays(1)) - 1, 120))
                val updated = reports.receive()
                assertEquals(1_020L, updated.studySeconds)
                assertEquals(2, updated.activeDays)
                assertEquals(660L, updated.changeSeconds)
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun `a live month shows only finished observations and keeps study totals after clearing`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        val history = DistractionHistoryStore(context)
        val status = StatusViewModel(SoloStudyingRepository(db), context)
        try {
            val today = LocalDate.now()
            val prior = today.withDayOfMonth(1).minusMonths(1)
            db.soloStudyingDao().insertSession(session(today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(), 600))
            history.record("prior", history.revision(), emptyMap())
            history.finish("prior", prior)
            val tally = DistractionTally(2, 45_000)
            history.record("running", history.revision(), mapOf("news" to tally))
            withTimeout(10_000) {
                val reports = Channel<MonthlyStudyReport>()
                launch { status.monthlyStudyReport(null).take(3).collect { reports.send(it) } }
                val before = reports.receive().distractions
                assertEquals(null, before.selected)
                assertEquals(DistractionTally(), before.previous?.tally)
                history.finish("running", today)
                assertEquals(tally, reports.receive().distractions.selected?.tally)
                history.clear()
                val cleared = reports.receive()
                assertTrue(cleared.distractions.days.isEmpty())
                assertEquals(600L, cleared.studySeconds)
            }
        } finally {
            status.viewModelScope.cancel()
            db.close()
            history.clear()
        }
    }

    private fun session(time: Long, seconds: Long) = StudySessionEntity(
        bossId = null, bossName = "Algorithms", durationSeconds = seconds, timestamp = time,
        xpEarned = 0, goldEarned = 0, wasCompleted = true,
    )
}
