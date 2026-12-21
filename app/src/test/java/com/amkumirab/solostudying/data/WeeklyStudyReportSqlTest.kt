package com.amkumirab.solostudying.data

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.data.entity.StudySessionEntity
import com.amkumirab.solostudying.data.repository.SoloStudyingRepository
import com.amkumirab.solostudying.domain.insights.WeeklyStudyReport
import com.amkumirab.solostudying.domain.insights.WeeklyStudySchedule
import com.amkumirab.solostudying.domain.planner.PlannerConfig
import com.amkumirab.solostudying.domain.planner.PlannerCourse
import com.amkumirab.solostudying.domain.planner.StudyBlock
import com.amkumirab.solostudying.domain.planner.StudyDayAvailability
import com.amkumirab.solostudying.domain.planner.StudyPlan
import com.amkumirab.solostudying.domain.planner.StudyTimeWindow
import com.amkumirab.solostudying.domain.planner.WeeklyAvailability
import com.amkumirab.solostudying.domain.session.DistractionTally
import com.amkumirab.solostudying.focus.DistractionHistoryStore
import com.amkumirab.solostudying.planner.StudyPlannerStore
import com.amkumirab.solostudying.ui.viewmodel.StatusViewModel
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WeeklyStudyReportSqlTest {
    private val zone = ZoneId.of("Europe/Rome")

    @Test
    fun `report refreshes from saved sessions and excludes unmatched weekdays and adjacent weeks`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        try {
            val dao = db.soloStudyingDao()
            val repository = SoloStudyingRepository(db)
            val today = LocalDate.of(2025, 1, 1)
            val monday = today.minusDays(2)
            val priorMonday = monday.minusWeeks(1)
            dao.insertSession(session(start(priorMonday) - 1, 600))
            dao.insertSession(session(start(priorMonday), 120))
            dao.insertSession(session(start(monday) - 1, 4_000))
            dao.insertSession(session(start(monday), 900))
            dao.insertSession(session(start(today.plusDays(1)) - 1, 30))
            dao.insertSession(session(start(today.plusDays(1)), 4_000))

            withTimeout(10_000) {
                val reports = Channel<WeeklyStudyReport>()
                val schedule = WeeklyStudySchedule.from(listOf(StudyBlock(1, 1, monday, 20)))
                launch { repository.weeklyStudyReport(null, today, zone, schedule).take(2).collect { reports.send(it) } }
                val initial = reports.receive()
                assertEquals(930L, initial.studySeconds)
                assertEquals(120L, initial.priorStudySeconds)
                assertEquals(priorMonday.minusWeeks(1), initial.period.earliestWeek)
                assertEquals(1_200L, initial.plannedSeconds)
                assertEquals(-270L, initial.planDifferenceSeconds)

                dao.insertSession(session(start(monday.plusDays(1)), 210))
                val updated = reports.receive()
                assertEquals(1_140L, updated.studySeconds)
                assertEquals(3, updated.activeDays)
                assertEquals(1_200L, updated.plannedSeconds)
                assertEquals(-60L, updated.planDifferenceSeconds)
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun `past scheduled weeks are accessible without any recorded sessions`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        try {
            val sunday = LocalDate.of(2025, 3, 30)
            val monday = sunday.minusDays(6)
            val schedule = WeeklyStudySchedule.from(listOf(StudyBlock(1, 1, sunday, 45)))
            val report = withTimeout(10_000) {
                SoloStudyingRepository(db).weeklyStudyReport(monday, sunday.plusDays(8), zone, schedule).first()
            }
            assertEquals(monday, report.period.earliestWeek)
            assertEquals(monday, report.period.weekStart)
            assertEquals(7, report.days.size)
            assertEquals(2_700L, report.days.last().plannedSeconds)
            assertEquals(0L, report.studySeconds)
            assertEquals(-2_700L, report.planDifferenceSeconds)
        } finally {
            db.close()
        }
    }

    @Test
    fun `report reads the accepted plan without counting breaks or changing study history`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteSharedPreferences(StudyPlannerStore.PREFERENCES_NAME)
        val store = StudyPlannerStore(context)
        val db = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        val viewModel = StatusViewModel(SoloStudyingRepository(db), context)
        try {
            val date = LocalDate.of(2025, 3, 24)
            val windows = WeeklyAvailability(List(7) { StudyDayAvailability(true, listOf(StudyTimeWindow(540, 660))) })
            val plan = StudyPlan(
                PlannerConfig(date, listOf(PlannerCourse(1, 120, date, 3, 0)), List(7) { 120 }, 60,
                    studyWindows = windows, breakMinutes = 10),
                listOf(StudyBlock(1, 1, date, 30, 540), StudyBlock(2, 1, date, 30, 580)),
            )
            assertTrue(store.write(plan))
            val noon = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            db.soloStudyingDao().insertSession(session(noon, 2_400))

            val planned = withTimeout(10_000) { viewModel.weeklyStudyReport(date).first() }
            assertEquals(3_600L, planned.plannedSeconds)
            assertEquals(2_400L, planned.studySeconds)
            assertEquals(-1_200L, planned.planDifferenceSeconds)
            assertEquals(plan, store.read().plan)

            assertTrue(store.clear())
            val unplanned = withTimeout(10_000) { viewModel.weeklyStudyReport(date).first() }
            assertFalse(unplanned.hasPlanForWeek)
            assertEquals(2_400L, unplanned.studySeconds)
        } finally {
            viewModel.viewModelScope.cancel()
            db.close()
            context.deleteSharedPreferences(StudyPlannerStore.PREFERENCES_NAME)
        }
    }

    private fun start(day: LocalDate) = day.atStartOfDay(zone).toInstant().toEpochMilli()

    @Test
    fun `weekly report refreshes when a monitored session is saved or history is cleared`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val history = DistractionHistoryStore(context)
        history.clear()
        val db = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        val viewModel = StatusViewModel(SoloStudyingRepository(db), context)
        try {
            val date = LocalDate.now()
            val noon = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            db.soloStudyingDao().insertSession(session(noon, 600))
            val savedTally = DistractionTally(2, 45_000)
            history.record("session", history.revision(), mapOf("video" to savedTally))
            withTimeout(10_000) {
                val reports = Channel<WeeklyStudyReport>()
                launch { viewModel.weeklyStudyReport(null).take(3).collect { reports.send(it) } }
                assertEquals(null, reports.receive().distractions.selected)

                history.finish("session", date)
                assertEquals(savedTally, reports.receive().distractions.selected?.tally)

                history.clear()
                val cleared = reports.receive()
                assertEquals(null, cleared.distractions.selected)
                assertEquals(600L, cleared.studySeconds)
            }
        } finally {
            viewModel.viewModelScope.cancel()
            db.close()
            history.clear()
        }
    }

    private fun session(time: Long, seconds: Long) = StudySessionEntity(
        bossId = null, bossName = "Algorithms", durationSeconds = seconds, timestamp = time,
        xpEarned = 0, goldEarned = 0, wasCompleted = true,
    )
}
