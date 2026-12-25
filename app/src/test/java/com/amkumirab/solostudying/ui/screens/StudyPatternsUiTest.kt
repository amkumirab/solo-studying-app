package com.amkumirab.solostudying.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.amkumirab.solostudying.domain.insights.InsightRange
import com.amkumirab.solostudying.domain.insights.StudyPatterns
import com.amkumirab.solostudying.ui.theme.SoloStudyingTheme
import java.time.DayOfWeek
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp")
class StudyPatternsUiTest {
    @get:Rule val rule = createComposeRule()
    private val patterns = StudyPatterns(
        weekdaySeconds = DayOfWeek.entries.associateWith { if (it.value <= 2) 1_200L else 0L },
        hourlySaves = List(24) { if (it == 0 || it == 23) 2 else 0 },
    )

    @Test
    fun `tied peaks and late hours stay readable on a narrow screen`() {
        rule.setContent {
            SoloStudyingTheme {
                StudyPatternsDialog(InsightRange.AllTime, { flowOf(patterns) }, {})
            }
        }
        rule.onNodeWithText("2 weekdays tied · 20m each").assertExists()
        rule.onNodeWithText("2 hours tied · 2 sessions each").assertExists()
        rule.onNodeWithTag("pattern_day_7").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Hours").performScrollTo().performClick().assertIsSelected()
        rule.onNodeWithTag("pattern_hour_0").assertExists()
        rule.onNodeWithTag("pattern_hour_1").assertDoesNotExist()
        rule.onNodeWithText("23:00–23:59").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Weekdays").performScrollTo().performClick().assertIsSelected()
        rule.onNodeWithTag("pattern_day_1").assertExists()
    }

    @Test
    fun `a failed read can be retried without closing the dialog`() {
        var fail = true
        rule.setContent {
            SoloStudyingTheme {
                StudyPatternsDialog(InsightRange.Last7Days, {
                    if (fail) flow { error("Unavailable") } else flowOf(patterns)
                }, {})
            }
        }
        rule.onNodeWithText("The study report could not be loaded.").assertExists()
        rule.runOnIdle { fail = false }
        rule.onNodeWithText("Retry").performClick()
        rule.onNodeWithTag("pattern_day_1").assertExists()
    }
}
