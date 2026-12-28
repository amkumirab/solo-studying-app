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
import com.amkumirab.solostudying.domain.insights.StudyCalendar
import com.amkumirab.solostudying.domain.insights.StudyCalendarPeriod
import com.amkumirab.solostudying.domain.insights.StudyDayTotal
import com.amkumirab.solostudying.domain.insights.WeeklyStudyPeriod
import com.amkumirab.solostudying.domain.insights.WeeklyStudyReport
import com.amkumirab.solostudying.domain.insights.YearlyStudyReport
import com.amkumirab.solostudying.ui.theme.SoloStudyingTheme
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YearlyStudyReportUiTest {
    @get:Rule val rule = createComposeRule()
    private val today = LocalDate.of(2025, 3, 10)
    private val earliest = LocalDate.of(2024, 1, 1)

    @Test
    fun `year navigation respects history and survives switching tabs and restoring state`() {
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            SoloStudyingTheme {
                StudyReportDialog(
                    weekdayTargets = List(7) { 45 },
                    loadWeek = {
                        flowOf(WeeklyStudyReport(WeeklyStudyPeriod(it, today, earliest, ZoneOffset.UTC), emptyList()))
                    },
                    loadMonth = {
                        flowOf(MonthlyStudyReport(MonthlyStudyPeriod(it, today, earliest, ZoneOffset.UTC), emptyList()))
                    },
                    loadYear = { year ->
                        val current = calendar(2025, today, total(today, 3_600))
                        val prior = calendar(
                            earliest.year, if (year == null) today.minusYears(1) else today,
                            total(earliest, 1_200), total(LocalDate.of(2024, 2, 29), 600),
                        )
                        flowOf(if (year == null) YearlyStudyReport(current, prior) else YearlyStudyReport(prior, null))
                    },
                    onClose = {},
                )
            }
        }

        rule.onNodeWithText("Year").performClick().assertIsSelected()
        rule.onNodeWithContentDescription("Next year").assertIsNotEnabled()
        rule.onNodeWithTag("yearly_study_selected_total").assertTextEquals("1h · 1 active day")
        rule.onNodeWithTag("yearly_study_previous_total").assertTextEquals("30m · 2 active days")
        rule.onNodeWithText("40m more than the previous year").assertExists()
        rule.onNodeWithText("Totals include 10m on ", substring = true).assertExists()
        rule.onNodeWithTag("yearly_study_month_3").assertExists()
        rule.onNodeWithTag("yearly_study_month_4").assertDoesNotExist()
        rule.onNodeWithContentDescription("Previous year").performClick()
        rule.onNodeWithContentDescription("Previous year").assertIsNotEnabled()
        rule.onNodeWithTag("study_report_month").performClick().assertIsSelected()
        rule.onNodeWithText("This month").assertExists()
        rule.onNodeWithText("Year").performClick()
        restoration.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("Year").assertIsSelected()
        rule.onNodeWithContentDescription("Previous year").assertIsNotEnabled()
        rule.onNodeWithText("No study recorded for the same dates in 2023.").assertExists()
        rule.onNodeWithTag("yearly_study_leap_note").assertDoesNotExist()
        rule.onNodeWithTag("yearly_study_month_12").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Next year").performScrollTo().performClick()
        rule.onNodeWithText("This year").assertExists()
    }

    private fun calendar(year: Int, through: LocalDate, vararg totals: StudyDayTotal) =
        StudyCalendar(StudyCalendarPeriod(year, through, ZoneOffset.UTC), earliest.year, totals.toList())

    private fun total(day: LocalDate, seconds: Long) =
        StudyDayTotal(day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), seconds, 1)
}
