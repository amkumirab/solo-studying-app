package com.amkumirab.solostudying.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.amkumirab.solostudying.domain.insights.MonthlyStudyPeriod
import com.amkumirab.solostudying.domain.insights.MonthlyStudyReport
import com.amkumirab.solostudying.domain.insights.StudyDayTotal
import com.amkumirab.solostudying.domain.insights.WeeklyStudyPeriod
import com.amkumirab.solostudying.domain.insights.WeeklyStudyReport
import com.amkumirab.solostudying.domain.insights.monthlyDistractionReport
import com.amkumirab.solostudying.domain.session.DistractionTally
import com.amkumirab.solostudying.ui.theme.SoloStudyingTheme
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MonthlyStudyReportUiTest {
    @get:Rule val rule = createComposeRule()
    private val today = LocalDate.of(2024, 4, 9)
    private val earliestDate = LocalDate.of(2024, 2, 1)

    @Test
    fun `week and month keep separate navigation and the chosen month restores`() {
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            SoloStudyingTheme {
                StudyReportDialog(
                    weekdayTargets = List(7) { 45 },
                    loadWeek = { date ->
                        flowOf(WeeklyStudyReport(WeeklyStudyPeriod(date, today, earliestDate, ZoneOffset.UTC), emptyList()))
                    },
                    loadMonth = { month ->
                        val period = MonthlyStudyPeriod(month, today, earliestDate, ZoneOffset.UTC)
                        flowOf(MonthlyStudyReport(period, emptyList()))
                    },
                    loadYear = { error("Yearly totals should load only when selected") },
                    onClose = {},
                )
            }
        }

        rule.onNodeWithTag("study_report_week").assertIsSelected()
        rule.onNodeWithContentDescription("Previous week").performClick()
        rule.onNodeWithTag("study_report_month").performClick().assertIsSelected()
        rule.onNodeWithText("This month").assertExists()
        rule.onNodeWithContentDescription("Next month").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Previous month").performClick()
        rule.onNodeWithContentDescription("Previous month").performClick()
        rule.onNodeWithContentDescription("Previous month").assertIsNotEnabled()
        restoration.emulateSavedInstanceStateRestore()
        rule.onNodeWithTag("study_report_month").assertIsSelected()
        rule.onNodeWithContentDescription("Previous month").assertIsNotEnabled()
        rule.onNodeWithTag("study_report_week").performClick().assertIsSelected()
        rule.onNodeWithText("This week").assertDoesNotExist()
        rule.onNodeWithContentDescription("Next week").performClick()
        rule.onNodeWithText("This week").assertExists()
    }

    @Test
    fun `longer month shows its full total separately from the matching days`() {
        val march = YearMonth.of(2024, 3)
        val period = MonthlyStudyPeriod(march, today, earliestDate, ZoneOffset.UTC)
        val report = MonthlyStudyReport(period, listOf(
            total(march.atDay(29), 600),
            total(march.atDay(31), 1_800),
            total(earliestDate.plusDays(28), 1_200),
        ))
        rule.setContent { SoloStudyingTheme { MonthlyStudyReportContent(report, List(7) { 45 }, {}) } }

        rule.onNodeWithTag("monthly_study_selected_total").assertTextEquals("40m · 2 active days")
        rule.onNodeWithTag("monthly_study_matched_total").assertTextEquals("10m · 1 active day")
        rule.onNodeWithTag("monthly_study_previous_total").assertTextEquals("20m · 1 active day")
        rule.onNodeWithText("10m less than the previous month").assertExists()
        rule.onNodeWithText("Comparison uses the first 29 days of each month.").assertExists()
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun `daily distractions distinguish a missing date from missing data on a narrow screen`() {
        val march = YearMonth.of(2024, 3)
        val period = MonthlyStudyPeriod(march, today, earliestDate, ZoneOffset.UTC)
        val saved = mapOf(
            earliestDate to DistractionTally(2, 60_000),
            earliestDate.plusDays(2) to DistractionTally(),
            march.atDay(1) to DistractionTally(1, 45_000),
            march.atDay(31) to DistractionTally(3, 500),
        )
        val report = MonthlyStudyReport(period, emptyList(), monthlyDistractionReport(period, saved::get))
        rule.setContent { SoloStudyingTheme { MonthlyStudyReportContent(report, List(7) { 45 }, {}) } }

        rule.onNodeWithText("Selected month: 4 detected visits · 45s estimated · 2 days with data").assertExists()
        rule.onNodeWithText("Previous month: 2 detected visits · 1m estimated · 2 days with data").assertExists()
        rule.onNodeWithText("Compared on 1 matching date").assertExists()
        rule.onNodeWithText("1 fewer detected visit").assertExists()
        rule.onNodeWithText("15s less estimated time").assertExists()
        fun day(date: String) = rule.onNodeWithTag("distraction_day_$date", useUnmergedTree = true)
        day("2024-03-31").assertDoesNotExist()
        rule.onNodeWithText("Show daily distractions").performScrollTo().performClick()
        day("2024-03-02").assertDoesNotExist()
        day("2024-03-03").assertTextEquals("No data")
        day("2024-02-03").assertTextEquals("0 visits · 0s")
        day("2024-03-31").performScrollTo().assertIsDisplayed()
            .assertTextEquals("3 visits · <1s")
        rule.onNodeWithText("No matching date").assertExists()
    }

    private fun total(day: LocalDate, seconds: Long) =
        StudyDayTotal(day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), seconds, 1)
}
