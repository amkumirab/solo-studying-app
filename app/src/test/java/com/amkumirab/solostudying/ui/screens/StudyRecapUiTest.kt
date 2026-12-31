package com.amkumirab.solostudying.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.amkumirab.solostudying.data.entity.StudySessionEntity
import com.amkumirab.solostudying.domain.insights.calculateStudyInsights
import com.amkumirab.solostudying.ui.theme.SoloStudyingTheme
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.TimeZone
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp")
class StudyRecapUiTest {
    @get:Rule val rule = createComposeRule()
    private val today = LocalDate.of(2026, 4, 3)

    @Test fun `more study days can mean a lower daily average despite a higher total`() {
        show(
            session(0, 1_800), session(0, 1_800), session(2, 1_800), session(6, 3_600),
            session(7, 3_600), session(13, 3_600),
        )
        rule.onNodeWithText("30m more than the previous 7 days (+25%)").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Active days: 3 (previously 2)").assertExists()
        rule.onNodeWithText("Per active day: 50m (previously 1h)").performScrollTo().assertIsDisplayed()
    }

    @Test fun `a short first session has no invented baseline or rounded zero`() {
        show(session(0, 20), session(2, 0), session(7, 0))
        rule.onNodeWithText("No study time recorded in the previous 7 days.").assertExists()
        rule.onNodeWithText("Active days: 1").assertExists()
        rule.onNodeWithText("Per active day: 20s").assertExists()
        rule.onNodeWithText("Top subject: Physics · 20s").assertExists()
        rule.onNodeWithText("STUDY TIME").assertExists()
    }

    @Test fun `past activity stays separate when the current window is empty`() {
        show(session(7, 1_800), session(13, 1_800), session(30, 7_200))
        rule.onNodeWithText("No study time recorded in the last 7 days.").assertExists()
        rule.onNodeWithText("Previous 7 days: 1h · 2 active days").assertExists()
        rule.onNodeWithText("Per active day:", substring = true).assertDoesNotExist()

        rule.onNodeWithTag("insights_range_Last30Days").performClick()
        rule.onNodeWithText("1h less than the previous 30 days (-50%)").assertExists()
        rule.onNodeWithText("Active days: 2 (previously 1)").assertExists()
        rule.onNodeWithTag("insights_range_AllTime").performClick()
        rule.onNodeWithText("Active days: 3").assertExists()
        rule.onNodeWithText("Per active day: 1h").assertExists()
        rule.onNodeWithText("previous", substring = true, ignoreCase = true).assertDoesNotExist()
    }

    @Test fun `no saved time gives neither a percentage change nor a top subject`() {
        show(session(0, 0))
        rule.onNodeWithText("No study time recorded in this range.").assertExists()
        rule.onNodeWithText("Top subject:", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Active days:", substring = true).assertDoesNotExist()
    }

    @Test fun `a change of one second is different from equal totals`() {
        show(session(0, 3_601), session(7, 3_600), session(30, 7_201))
        rule.onNodeWithText("1s more than the previous 7 days").assertExists()
        rule.onNodeWithTag("insights_range_Last30Days").performClick()
        rule.onNodeWithText("Same study time as the previous 30 days").assertExists()
    }

    @Test fun `a small positive total is not shown as a complete drop`() {
        show(session(0, 1), session(8, 3_600))
        rule.onNodeWithText("59m 59s less than the previous 7 days").assertExists()
        rule.onNodeWithText("Per active day: 1s (previously 1h)").assertExists()
    }

    @Test fun `a short session still appears in the chart and its target summary`() {
        show(session(6, 20), session(0, 40))
        rule.onNodeWithText("<1% OF TARGET").assertExists()
        rule.onNodeWithTag("insights_chart")
            .assertContentDescriptionEquals("7 days of study history. Less than 1 percent of target completed")
        rule.onNodeWithText("20s").performScrollTo().assertIsDisplayed()
    }

    @Test fun `rounding does not mark a time target reached one second early`() {
        show(session(0, 7 * 45 * 60L - 1))
        rule.onNodeWithText(">99% OF TARGET").assertExists()
        rule.onNodeWithTag("insights_chart")
            .assertContentDescriptionEquals("7 days of study history. Over 99 percent of target completed")
    }

    @Test fun `no scheduled time is not zero percent completion`() {
        show(session(0, 1_800), targetMinutes = 0)
        rule.onNodeWithText("NO TARGET SET").assertExists()
        rule.onNodeWithTag("insights_chart").assertContentDescriptionEquals("7 days of study history. No target set")
    }

    private fun show(vararg sessions: StudySessionEntity, targetMinutes: Int = 45) {
        rule.setContent {
            SoloStudyingTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    StudyInsightsCard { range ->
                        calculateStudyInsights(
                            sessions.toList(), range, List(7) { targetMinutes },
                            today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
                            TimeZone.getTimeZone("UTC"),
                        )
                    }
                }
            }
        }
    }

    private fun session(daysAgo: Long, seconds: Long) = StudySessionEntity(
        bossId = null, bossName = "Physics", durationSeconds = seconds,
        timestamp = today.minusDays(daysAgo).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
        xpEarned = 0, goldEarned = 0, wasCompleted = true,
    )
}
