package com.amkumirab.solostudying.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amkumirab.solostudying.domain.insights.DistractionTrend
import com.amkumirab.solostudying.domain.insights.MonthlyStudyPeriod
import com.amkumirab.solostudying.domain.insights.MonthlyStudyReport
import com.amkumirab.solostudying.domain.insights.WeeklyStudyPeriod
import com.amkumirab.solostudying.domain.insights.WeeklyStudyReport
import com.amkumirab.solostudying.domain.insights.monthlyDistractionReport
import com.amkumirab.solostudying.domain.session.DistractionTally
import com.amkumirab.solostudying.ui.theme.SoloStudyingTheme
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DistractionTrendDeviceTest {
    @get:Rule val rule = createComposeRule()

    @Test fun fullMonthScrollsAndClearedHistoryLeavesNoStaleDays() {
        val today = LocalDate.of(2026, 3, 31)
        val start = today.minusMonths(2)
        val week = WeeklyStudyPeriod(null, today, start, ZoneOffset.UTC)
        val month = MonthlyStudyPeriod(null, today, start, ZoneOffset.UTC)
        val trend = monthlyDistractionReport(month) { day ->
            DistractionTally(day.dayOfMonth, day.dayOfMonth * 1_000L)
        }
        val reports = MutableStateFlow(MonthlyStudyReport(month, emptyList(), trend))
        rule.setContent {
            SoloStudyingTheme {
                StudyReportDialog(
                    weekdayTargets = List(7) { 45 },
                    loadWeek = { flowOf(WeeklyStudyReport(week, emptyList())) },
                    loadMonth = { reports },
                    loadYear = { error("Year tab not selected") },
                    onClose = {},
                )
            }
        }

        rule.onNodeWithTag("study_report_month").performClick()
        rule.onNodeWithText("Compared on 28 matching dates").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Show daily distractions").performScrollTo().performClick()
        val lastDay = rule.onNodeWithTag("distraction_day_$today", useUnmergedTree = true)
        lastDay.performScrollTo().assertIsDisplayed().assertTextEquals("31 visits · 31s")

        rule.runOnIdle { reports.value = reports.value.copy(distractions = DistractionTrend()) }
        rule.onNodeWithText("No saved distraction data for these dates.").performScrollTo().assertIsDisplayed()
        lastDay.assertDoesNotExist()
        rule.onNodeWithText("Hide daily distractions").assertDoesNotExist()
        rule.onNodeWithTag("monthly_study_day_$today").performScrollTo().assertIsDisplayed()
    }
}
