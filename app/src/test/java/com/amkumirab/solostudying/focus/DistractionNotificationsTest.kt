package com.amkumirab.solostudying.focus

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DistractionNotificationsTest {
    @Test fun `feedback choices use their own system channel without changing the existing default`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(NotificationManager::class.java)
        DistractionFeedback.entries.forEach { DistractionNotifications.createChannels(context, it) }

        val default = manager.getNotificationChannel("focus_distraction_alerts")
        val vibration = manager.getNotificationChannel("focus_distraction_vibration")
        val combined = manager.getNotificationChannel("focus_distraction_sound_vibration")
        val silent = manager.getNotificationChannel("focus_distraction_silent")
        assertNotNull(default.sound)
        assertFalse(default.shouldVibrate())
        assertNull(vibration.sound)
        assertTrue(vibration.shouldVibrate())
        assertNotNull(combined.sound)
        assertTrue(combined.shouldVibrate())
        assertNull(silent.sound)
        assertFalse(silent.shouldVibrate())
    }
}
