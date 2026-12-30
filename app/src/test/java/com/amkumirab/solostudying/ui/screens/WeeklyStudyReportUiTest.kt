package com.amkumirab.solostudying.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.amkumirab.solostudying.domain.insights.StudyDayTotal
import com.amkumirab.solostudying.domain.insights.WeeklyStudyPeriod
import com.amkumirab.solostudying.domain.insights.WeeklyStudyReport
import com.amkumirab.solostudying.domain.insights.WeeklyStudySchedule
import com.amkumirab.solostudying.domain.insights.weeklyDistractionReport
import com.amkumirab.solostudying.domain.planner.StudyBlock
import com.amkumirab.solostudying.domain.session.DistractionTally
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
    private val targets = List(7) { 45 }

    @Test
    fun `partial report presents both totals and does not show later weekdays`() {
        val period = WeeklyStudyPeriod(null, today, today.minusWeeks(1), ZoneOffset.UTC)
        val report = WeeklyStudyReport(period, listOf(total(today, 1_200), total(today.minusWeeks(1), 2_400)))
        rule.setContent { SoloStudyingTheme { WeeklyStudyReportContent(report, targets, {}) } }

        rule.onNodeWithTag("weekly_study_selected_total").assertTextEquals("20m · 1 active day")
        rule.onNodeWithTag("weekly_study_previous_total").assertTextEquals("40m · 1 active day")
        rule.onNodeWithText("20m less than the previous week").assertExists()
        rule.onNodeWithText("No saved plan for this week.").assertExists()
        rule.onNodeWithText("No saved distraction data for these dates.").assertExists()
        rule.onNodeWithText("Show daily distractions").assertDoesNotExist()
        rule.onNodeWithText("Show daily plan").assertDoesNotExist()
        rule.onNodeWithTag("weekly_study_day_$today").assertExists()
        rule.onNodeWithTag("weekly_study_day_${today.plusDays(1)}").assertDoesNotExist()
        rule.onNodeWithContentDescription("Next week").assertIsNotEnabled()
    }

    @Test
    fun `weekly distraction report shows recorded totals and deltas for matched weekdays`() {
        val period = WeeklyStudyPeriod(null, today, today.minusWeeks(1), ZoneOffset.UTC)
        val totals = mapOf(
            today to DistractionTally(1, 120_000),
            today.minusWeeks(1) to DistractionTally(3, 300_000),
            today.minusDays(1) to DistractionTally(2, 60_000),
        )
        val report = WeeklyStudyReport(period, emptyList(), distractions = weeklyDistractionReport(period, totals::get))
        rule.setContent { SoloStudyingTheme { WeeklyStudyReportContent(report, targets, {}) } }

        rule.onNodeWithText("Distraction activity").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Selected week: 3 detected visits · 3m estimated · 2 days with data").assertExists()
        rule.onNodeWithText("Previous week: 3 detected visits · 5m estimated · 1 day with data").assertExists()
        rule.onNodeWithText("Compared on 1 matching weekday").assertExists()
        rule.onNodeWithText("2 fewer detected visits").assertExists()
        rule.onNodeWithText("3m less estimated time").assertExists()
    }

    @Test
    fun `weekly distraction report distinguishes observed zero and unavailable history`() {
        val period = WeeklyStudyPeriod(null, today, today.minusWeeks(1), ZoneOffset.UTC)
        val distractions = weeklyDistractionReport(period, mapOf(today to DistractionTally())::get)
        val report = WeeklyStudyReport(period, emptyList(), distractions = distractions)
        rule.setContent { SoloStudyingTheme { WeeklyStudyReportContent(report, targets, {}) } }

        rule.onNodeWithText("Selected week: 0 detected visits · 0s estimated · 1 day with data").assertExists()
        rule.onNodeWithText("Previous week: no saved data").assertExists()
        rule.onNodeWithText("Not enough data on matching weekdays to compare.").assertExists()
        rule.onNodeWithText("Show daily distractions").performScrollTo().performClick()
        rule.onNodeWithTag("distraction_day_$today", useUnmergedTree = true).assertTextEquals("0 visits · 0s")
        rule.onNodeWithTag("distraction_day_${today.minusWeeks(1)}", useUnmergedTree = true).assertTextEquals("No data")
        rule.onNodeWithText("Hide daily distractions").performClick()
        rule.onNodeWithTag("distraction_day_$today", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `weekly plan compares elapsed dates and can expand the daily breakdown`() {
        val period = WeeklyStudyPeriod(null, today, today.minusWeeks(1), ZoneOffset.UTC)
        val schedule = WeeklyStudySchedule.from(listOf(
            StudyBlock(1, 1, today, 30),
            StudyBlock(2, 1, today.plusDays(1), 60),
        ))
        val report = WeeklyStudyReport(period, listOf(total(today, 1_200)), schedule)
        rule.setContent { SoloStudyingTheme { WeeklyStudyReportContent(report, targets, {}) } }

        rule.onNodeWithText("Planned: 30m").assertExists()
        rule.onNodeWithText("Recorded: 20m").assertExists()
        rule.onNodeWithText("10m below plan").assertExists()
        rule.onNodeWithTag("weekly_plan_day_$today").assertDoesNotExist()
        rule.onNodeWithText("Show daily plan").performScrollTo().performClick()
        rule.onNodeWithTag("weekly_plan_day_$today").assertExists()
        rule.onNodeWithTag("weekly_plan_day_${today.plusDays(1)}").assertDoesNotExist()
        rule.onNodeWithText("Hide daily plan").performScrollTo().performClick()
        rule.onNodeWithTag("weekly_plan_day_$today").assertDoesNotExist()
    }

    @Test
    fun `a later session this week does not imply the user is ahead of plan`() {
        val period = WeeklyStudyPeriod(null, today, null, ZoneOffset.UTC)
        val schedule = WeeklyStudySchedule.from(listOf(StudyBlock(1, 1, today.plusDays(1), 30)))
        val report = WeeklyStudyReport(period, listOf(total(today, 600)), schedule)
        rule.setContent { SoloStudyingTheme { WeeklyStudyReportContent(report, targets, {}) } }

        rule.onNodeWithText("No focus sessions scheduled through today.").assertExists()
        rule.onNodeWithText("10m above plan").assertDoesNotExist()
    }

    @Test
    fun `history arrows navigate older weeks and return to the current week`() {
        var selected by mutableStateOf<LocalDate?>(null)
        rule.setContent {
            SoloStudyingTheme {
                val period = WeeklyStudyPeriod(selected, today, today.minusWeeks(1), ZoneOffset.UTC)
                WeeklyStudyReportContent(WeeklyStudyReport(period, emptyList()), targets, { selected = it })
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
    fun `study report and calendar have distinct entry actions`() {
        var action = ""
        rule.setContent {
            SoloStudyingTheme {
                StudyInsightsCard(
                    onOpenCalendar = { action = "calendar" },
                    onOpenReport = { action = "report" },
                ) { null }
            }
        }
        rule.onNodeWithTag("open_study_report").performClick()
        rule.runOnIdle { assertEquals("report", action) }
        rule.onNodeWithTag("open_study_calendar").performClick()
        rule.runOnIdle { assertEquals("calendar", action) }
    }

    private fun total(day: LocalDate, seconds: Long) =
        StudyDayTotal(day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), seconds, 1)
}
