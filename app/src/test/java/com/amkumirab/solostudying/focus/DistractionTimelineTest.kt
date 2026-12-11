package com.amkumirab.solostudying.focus

import com.amkumirab.solostudying.domain.session.DistractionTally
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DistractionTimelineTest {
    private val selected = setOf("video", "social")

    @Test fun `two short visits within one poll are counted without logging other apps`() {
        val poll = DistractionTimeline(1_000L, 3_000L, null, selected, true)
        poll.resume("video", 1_100L)
        poll.resume("system", 1_500L)
        poll.resume("social", 2_000L)
        poll.pause("social", 2_800L)

        val result = poll.finish()
        assertNull(result.packageName)
        assertEquals(mapOf("video" to DistractionTally(1, 400), "social" to DistractionTally(1, 800)), result.totals)
    }

    @Test fun `an existing visit adds time but not another visit until it leaves and returns`() {
        val poll = DistractionTimeline(1_000L, 3_000L, "video", selected, true)
        poll.resume("video", 1_250L)
        poll.resume("study", 1_500L)
        poll.resume("video", 2_000L)

        val result = poll.finish()
        assertTrue(result.leftPrevious)
        assertEquals("video", result.packageName)
        assertEquals(mapOf("video" to DistractionTally(1, 1_500)), result.totals)
    }

    @Test fun `recording off still detects the foreground without producing any statistics`() {
        val poll = DistractionTimeline(1_000L, 3_000L, null, selected, false)
        poll.resume("video", 1_100L)
        assertEquals("video", poll.finish().packageName)
        assertTrue(poll.finish().totals.isEmpty())
    }

    @Test fun `switching screens inside one app does not restart its warning or count a new visit`() {
        val poll = DistractionTimeline(1_000L, 3_000L, "video", selected, true)
        poll.pause("video", 1_500L)
        poll.resume("video", 1_700L)

        val result = poll.finish()
        assertFalse(result.leftPrevious)
        assertEquals("video", result.packageName)
        assertEquals(mapOf("video" to DistractionTally(0, 1_800)), result.totals)
    }

    @Test fun `malformed or out of range platform events cannot inflate an estimate`() {
        val poll = DistractionTimeline(1_000L, 3_000L, null, selected, true)
        poll.resume("video", 500L)
        poll.resume("social", 2_000L)
        poll.pause("social", 1_500L)
        poll.resume("video", 3_000L)
        assertEquals(mapOf("social" to DistractionTally(1, 1_000)), poll.finish().totals)
    }
}
