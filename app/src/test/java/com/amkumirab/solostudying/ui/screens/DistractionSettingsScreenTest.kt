package com.amkumirab.solostudying.ui.screens

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.runtime.mutableStateOf
import com.amkumirab.solostudying.focus.DistractionSettings
import com.amkumirab.solostudying.focus.DistractionDelay
import com.amkumirab.solostudying.focus.DistractionFeedback
import com.amkumirab.solostudying.focus.DistractionSettingsScreen
import com.amkumirab.solostudying.focus.DistractionSettingsUiState
import com.amkumirab.solostudying.focus.SelectableDistractionApp
import com.amkumirab.solostudying.ui.theme.SoloStudyingTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DistractionSettingsScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun `warning preferences are adjustable and recording is separately opted in`() {
        val settings = mutableStateOf(DistractionSettings(true, emptySet()))
        rule.setContent {
            SoloStudyingTheme {
                DistractionSettingsScreen(
                    state = DistractionSettingsUiState(
                        settings.value, hasUsageAccess = true, notificationsAvailable = true,
                    ),
                    onBack = {}, onEnabled = {}, onSelected = { _, _ -> },
                    onUsageAccess = {}, onNotificationSettings = {},
                    onDelay = { settings.value = settings.value.copy(delay = it) },
                    onFeedback = { settings.value = settings.value.copy(feedback = it) },
                    onRecordHistory = { settings.value = settings.value.copy(recordHistory = it) },
                )
            }
        }
        rule.onNodeWithText("Warning and history settings").performClick()
        val recording = rule.onNodeWithTag("record_distraction_history")
        recording.assertIsOff()
        rule.onNodeWithText("Warning delay: 5 seconds").performClick()
        rule.onNodeWithText("10 seconds").performClick()
        rule.onNodeWithText("Warning feedback: Default").performClick()
        rule.onNodeWithText("Vibration").performClick()
        recording.performScrollTo().performClick()
        rule.runOnIdle {
            assertEquals(DistractionDelay.TenSeconds, settings.value.delay)
            assertEquals(DistractionFeedback.Vibration, settings.value.feedback)
            assertEquals(true, settings.value.recordHistory)
        }
    }

    @Test fun `access is not requested before opt in`() {
        var enabled = false
        rule.setContent {
            SoloStudyingTheme {
                DistractionSettingsScreen(
                    state = DistractionSettingsUiState(DistractionSettings(false, emptySet())),
                    onBack = {}, onEnabled = { enabled = it }, onSelected = { _, _ -> },
                    onUsageAccess = {}, onNotificationSettings = {},
                )
            }
        }
        rule.onNodeWithText("Open Usage Access settings").assertDoesNotExist()
        rule.onNodeWithTag("distraction_alerts_switch").assertIsOff().performClick()
        rule.runOnIdle { assertEquals(true, enabled) }
    }

    @Test fun `selecting a labeled app reports its package not its display name`() {
        var choice: Pair<String, Boolean>? = null
        rule.setContent {
            SoloStudyingTheme {
                DistractionSettingsScreen(
                    state = DistractionSettingsUiState(
                        DistractionSettings(true, emptySet()), hasUsageAccess = true,
                        notificationsAvailable = true,
                        apps = listOf(SelectableDistractionApp("example.video", "Video")),
                    ),
                    onBack = {}, onEnabled = {}, onSelected = { app, checked -> choice = app to checked },
                    onUsageAccess = {}, onNotificationSettings = {},
                )
            }
        }
        rule.onNodeWithTag("distraction_app_example.video").assertIsOff().performClick()
        rule.runOnIdle { assertEquals("example.video" to true, choice) }
    }

    @Test fun `only requesting popups prompts for permission and turning them off leaves alerts enabled`() {
        val settings = mutableStateOf(DistractionSettings(true, setOf("example.video")))
        var permissionRequests = 0
        rule.setContent {
            SoloStudyingTheme {
                DistractionSettingsScreen(
                    state = DistractionSettingsUiState(
                        settings.value, hasUsageAccess = true, notificationsAvailable = true,
                        supportsOverlay = true,
                    ),
                    onBack = {}, onEnabled = {}, onSelected = { _, _ -> },
                    onUsageAccess = {}, onNotificationSettings = {},
                    onShowPopup = { settings.value = settings.value.copy(showPopup = it) },
                    onOverlayAccess = { permissionRequests++ },
                )
            }
        }
        rule.onNodeWithText("Allow display over other apps").assertDoesNotExist()
        val toggle = rule.onNodeWithTag("distraction_popup_switch")
        toggle.assertIsOff().performClick()
        rule.onNodeWithText("Allow display over other apps").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(1, permissionRequests) }
        toggle.performScrollTo().performClick().assertIsOff()
        rule.onNodeWithText("Allow display over other apps").assertDoesNotExist()
        rule.runOnIdle { assertEquals(true, settings.value.enabled) }
    }
}
