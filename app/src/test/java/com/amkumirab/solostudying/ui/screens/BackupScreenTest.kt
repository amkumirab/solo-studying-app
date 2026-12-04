package com.amkumirab.solostudying.ui.screens

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.amkumirab.solostudying.backup.BackupScreen
import com.amkumirab.solostudying.backup.BackupScreenState
import com.amkumirab.solostudying.backup.BackupSummary
import com.amkumirab.solostudying.ui.theme.SoloStudyingTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun `restore requires explicit confirmation after preview`() {
        var confirmed = 0
        rule.setContent {
            SoloStudyingTheme {
                BackupScreen(
                    state = BackupScreenState(summary = BackupSummary(1_750_000_000_000, 30, 2)),
                    onBack = {}, onExport = {}, onImport = {}, onRecovery = {},
                    onConfirm = { confirmed++ }, onCancel = {}, onRestart = {},
                )
            }
        }
        rule.onNodeWithText("Replace data on this device?").assertExists()
        rule.onNodeWithText("Sessions: 30 · Goals: 2").assertExists()
        rule.runOnIdle { assertEquals(0, confirmed) }
        rule.onNodeWithTag("backup_confirm").assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(1, confirmed) }
    }

    @Test fun `restore cannot be submitted again while busy`() {
        rule.setContent {
            SoloStudyingTheme {
                BackupScreen(
                    state = BackupScreenState(busy = true, summary = BackupSummary(1_750_000_000_000, 1, 1)),
                    onBack = {}, onExport = {}, onImport = {}, onRecovery = {},
                    onConfirm = {}, onCancel = {}, onRestart = {},
                )
            }
        }
        rule.onNodeWithTag("backup_confirm").assertIsNotEnabled()
        rule.onNodeWithText("Cancel").assertIsNotEnabled()
    }
}
