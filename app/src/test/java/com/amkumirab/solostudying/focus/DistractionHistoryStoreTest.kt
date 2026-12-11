package com.amkumirab.solostudying.focus

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.domain.session.DistractionTally
import java.time.LocalDate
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

    @Test fun `new sessions never inherit unfinished statistics and expired days are removed`() {
        val store = DistractionHistoryStore(context)
        val revision = store.revision()
        store.record("expired", revision, mapOf("a" to DistractionTally(5, 500)))
        store.finish("expired", day.minusDays(90))
        store.record("abandoned", revision, mapOf("a" to DistractionTally(2, 200)))
        store.record("new", revision, emptyMap())
        assertEquals(DistractionTally(), store.finish("new", day)?.total)
        assertFalse(store.hasData(day))
    }
}
