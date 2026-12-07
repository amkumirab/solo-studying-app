package com.amkumirab.solostudying.focus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DistractionAlertPolicyTest {
    @Test fun `a selected app must stay open before the warning`() {
        val policy = DistractionAlertPolicy()
        policy.observe("example.video", 1_000L)
        assertNull(policy.alertDue(5_999L))
        assertEquals("example.video", policy.alertDue(6_000L))
    }

    @Test fun `switching back quickly cancels the warning`() {
        val policy = DistractionAlertPolicy()
        policy.observe("example.video", 1_000L)
        policy.observe(null, 3_000L)
        assertNull(policy.alertDue(8_000L))
    }

    @Test fun `duplicate events do not restart the dwell or repeat a warning`() {
        val policy = DistractionAlertPolicy()
        policy.observe("example.video", 1_000L)
        policy.observe("example.video", 4_000L)
        assertEquals("example.video", policy.alertDue(6_000L))
        policy.markAlerted(6_000L)
        assertNull(policy.alertDue(90_000L))
    }

    @Test fun `switching between selected apps respects the shared cooldown`() {
        val policy = DistractionAlertPolicy()
        policy.observe("example.video", 1_000L)
        policy.markAlerted(6_000L)
        policy.observe("example.social", 7_000L)
        assertNull(policy.alertDue(65_999L))
        assertEquals("example.social", policy.alertDue(66_000L))
    }

    @Test fun `only running unexpired focus outside a break can be monitored`() {
        val focus = FocusSessionSnapshot(
            isActive = true, isFreeStudy = true, isPaused = false, timeLeftSeconds = 25,
            timeSpentSeconds = 0, initialBossTimeSpentSeconds = 0,
            lastTickTimeMillis = 1_000, bossId = null, skillId = null,
        )
        assertTrue(isDistractionMonitorWindow(focus, 2_000))
        assertFalse(isDistractionMonitorWindow(focus.copy(isPaused = true), 2_000))
        assertFalse(isDistractionMonitorWindow(focus, 26_000))
        assertFalse(isDistractionMonitorWindow(focus, 2_000, duringBreak = true))
        assertFalse(isDistractionMonitorWindow(null, 2_000))
    }
}
