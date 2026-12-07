package com.amkumirab.solostudying.ui.screens

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.amkumirab.solostudying.focus.DistractionSettings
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
}
