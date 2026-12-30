package com.amkumirab.solostudying.focus

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.domain.insights.DistractionPeriodTotal
import com.amkumirab.solostudying.domain.insights.MatchedDistractionChange
import com.amkumirab.solostudying.domain.insights.MonthlyStudyPeriod
import com.amkumirab.solostudying.domain.insights.WeeklyStudyPeriod
import com.amkumirab.solostudying.domain.session.DistractionTally
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DistractionHistoryStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val day = LocalDate.of(2026, 12, 11)

    @Test fun `recording boundaries distinguish permission changes and cleared data from the preceding interval`() {
        val settings = DistractionSettingsStore(context)
        val history = DistractionHistoryStore(context)
        settings.setEnabled(true)
        assertNull(settings.read().recordingWindow(history.revision()))

        settings.setRecordHistory(true)
        val optedIn = settings.read().recordingWindow(history.revision())
        settings.setRecordHistory(false)
        settings.setRecordHistory(true)
        val toggled = settings.read().recordingWindow(history.revision())
        assertNotEquals(optedIn, toggled)

        settings.setSelected("video", true)
        val selected = settings.read().recordingWindow(history.revision())
        assertNotEquals(toggled, selected)
        assertEquals(selected, settings.read().recordingWindow(history.revision()))

        history.clear()
        assertNotEquals(selected, settings.read().recordingWindow(history.revision()))
    }

    @Test fun `estimates survive recreation and only count once in history`() {
        val store = DistractionHistoryStore(context)
        store.record("session", store.revision(), mapOf("a" to DistractionTally(1, 200)))
        val reopened = DistractionHistoryStore(context)
        reopened.record("session", reopened.revision(), mapOf("a" to DistractionTally(0, 800)))
        assertEquals(DistractionTally(1, 1_000), reopened.finish("session", day)?.total)
        assertNull(reopened.finish("session", day))
        assertEquals(DistractionTally(1, 1_000), reopened.report(day, 7).total)
    }

    @Test fun `history ranges and most frequent apps include only completed records`() {
        val store = DistractionHistoryStore(context)
        store.record("old", store.revision(), mapOf("old.app" to DistractionTally(5, 25_000)))
        store.finish("old", day.minusDays(8))
        store.record("recent", store.revision(), mapOf(
            "long.visit" to DistractionTally(1, 9_000),
            "frequent" to DistractionTally(3, 5_000),
        ))
        store.finish("recent", day)
        store.record("not.done", store.revision(), mapOf("active.app" to DistractionTally(20, 2_000)))

        assertEquals(listOf("frequent", "long.visit"), store.report(day, 7).topApps.map { it.key })
        assertEquals(9, store.report(day, 30).total.visits)
    }

    @Test fun `clearing invalidates an in flight observation and removes active and finished stats`() {
        val store = DistractionHistoryStore(context)
        val oldRevision = store.revision()
        val sample = mapOf("a" to DistractionTally(1, 500))
        store.record("done", oldRevision, sample)
        store.finish("done", day)
        store.record("running", oldRevision, sample)
        store.clear()
        store.record("running", oldRevision, sample)
        assertNull(store.finish("running", day))
        assertFalse(store.hasData(day))
    }

    @Test fun `new sessions do not inherit abandoned statistics and observed zero days survive recreation`() {
        val store = DistractionHistoryStore(context)
        val revision = store.revision()
        store.record("expired", revision, mapOf("a" to DistractionTally(5, 500)))
        store.finish("expired", day.minusDays(90))
        store.record("abandoned", revision, mapOf("a" to DistractionTally(2, 200)))
        store.record("new", revision, emptyMap())
        assertEquals(DistractionTally(), store.finish("new", day)?.total)
        assertEquals(DistractionTally(), store.report(day, 90).total)
        val period = WeeklyStudyPeriod(null, day, day.minusDays(90), ZoneOffset.UTC)
        assertEquals(DistractionPeriodTotal(DistractionTally(), 1), DistractionHistoryStore(context).weeklyReport(period, day).selected)
    }

    @Test fun `weekly history reads saved legacy totals and excludes active sessions`() {
        val store = DistractionHistoryStore(context)
        val prefs = context.getSharedPreferences("solo_studying_distraction_history", Context.MODE_PRIVATE)
        val prior = day.minusWeeks(1)
        prefs.edit().putString("day_${prior.toEpochDay()}", """{"video":[3,1500]}""")
            .putString("day_${day.minusDays(1).toEpochDay()}", """{"bad":null}""").apply()
        val revision = store.revision()
        store.record("done", revision, emptyMap())
        store.finish("done", day)
        store.record("in progress", revision, mapOf("stream" to DistractionTally(8, 2_500)))
        val period = WeeklyStudyPeriod(null, day, prior, ZoneOffset.UTC)
        val report = store.weeklyReport(period, day)

        assertEquals(DistractionPeriodTotal(DistractionTally(), 1), report.selected)
        assertEquals(DistractionPeriodTotal(DistractionTally(3, 1_500), 1), report.previous)
        assertEquals(MatchedDistractionChange(1, -3, -1_500), report.change)
    }

    @Test fun `an older selected week cannot recover expired dates`() {
        val store = DistractionHistoryStore(context)
        val expired = day.minusDays(90)
        store.record("expired", store.revision(), mapOf("video" to DistractionTally(5, 500)))
        store.finish("expired", expired)
        val period = WeeklyStudyPeriod(expired, day, expired, ZoneOffset.UTC)
        assertNull(store.weeklyReport(period, day).selected)
        assertFalse(store.hasData(day))
    }

    @Test fun `month navigation respects the retention boundary without changing saved history`() {
        val firstRetained = day.minusDays(89)
        val expired = firstRetained.minusDays(1)
        val prefs = context.getSharedPreferences("solo_studying_distraction_history", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("day_${expired.toEpochDay()}", """{"video":[4,5000]}""")
            .putString("day_${firstRetained.toEpochDay()}", "{}")
            .putString("day_${firstRetained.plusDays(1).toEpochDay()}", "invalid")
            .apply()
        val before = prefs.all
        val period = MonthlyStudyPeriod(YearMonth.from(firstRetained), day, expired, ZoneOffset.UTC)
        val store = DistractionHistoryStore(context)
        val report = store.monthlyReport(period, day)

        assertEquals(firstRetained, report.days.single().date)
        assertEquals(DistractionPeriodTotal(DistractionTally(), 1), report.selected)
        assertNull(report.previous)
        assertNull(report.change)
        assertEquals(before, prefs.all)
    }
}
