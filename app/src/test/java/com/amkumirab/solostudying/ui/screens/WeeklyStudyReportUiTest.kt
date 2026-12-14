package com.amkumirab.solostudying.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.amkumirab.solostudying.domain.insights.StudyDayTotal
import com.amkumirab.solostudying.domain.insights.WeeklyStudyPeriod
import com.amkumirab.solostudying.domain.insights.WeeklyStudyReport
import com.amkumirab.solostudying.ui.theme.SoloStudyingTheme
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WeeklyStudyReportUiTest {
    @get:Rule val rule = createComposeRule()
    private val today = LocalDate.of(2026, 12, 16)

    @Test
    fun `partial report presents both totals and does not show later weekdays`() {
        val period = WeeklyStudyPeriod(null, today, today.minusWeeks(1), ZoneOffset.UTC)
        val report = WeeklyStudyReport(period, listOf(total(today, 1_200), total(today.minusWeeks(1), 2_400)))
        rule.setContent { SoloStudyingTheme { WeeklyStudyReportContent(report, {}) } }

        rule.onNodeWithTag("weekly_study_selected_total").assertTextEquals("20m · 1 active day")
        rule.onNodeWithTag("weekly_study_previous_total").assertTextEquals("40m · 1 active day")
        rule.onNodeWithText("20m less than the previous week").assertExists()
        rule.onNodeWithTag("weekly_study_day_$today").assertExists()
        rule.onNodeWithTag("weekly_study_day_${today.plusDays(1)}").assertDoesNotExist()
        rule.onNodeWithContentDescription("Next week").assertIsNotEnabled()
    }

    @Test
    fun `history arrows navigate older weeks and return to the current week`() {
        var selected by mutableStateOf<LocalDate?>(null)
        rule.setContent {
            SoloStudyingTheme {
                val period = WeeklyStudyPeriod(selected, today, today.minusWeeks(1), ZoneOffset.UTC)
                WeeklyStudyReportContent(WeeklyStudyReport(period, emptyList()), { selected = it })
            }
        }

        rule.onNodeWithContentDescription("Previous week").performClick()
        rule.runOnIdle { assertEquals(today.minusDays(2).minusWeeks(1), selected) }
        rule.onNodeWithContentDescription("Previous week").assertIsNotEnabled()
        rule.onNodeWithText("No study recorded in either period.").assertExists()
        rule.onNodeWithContentDescription("Next week").performClick()
        rule.onNodeWithText("This week").assertExists()
        rule.runOnIdle { assertEquals(null, selected) }
    }

    @Test
    fun `weekly report and calendar have distinct entry actions`() {
        var action = ""
        rule.setContent {
            SoloStudyingTheme {
                StudyInsightsCard(
                    onOpenCalendar = { action = "calendar" },
                    onOpenWeeklyReport = { action = "report" },
                ) { null }
            }
        }
        rule.onNodeWithTag("open_weekly_study_report").performClick()
        rule.runOnIdle { assertEquals("report", action) }
        rule.onNodeWithTag("open_study_calendar").performClick()
        rule.runOnIdle { assertEquals("calendar", action) }
    }

    private fun total(day: LocalDate, seconds: Long) =
        StudyDayTotal(day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), seconds, 1)
}
