package com.amkumirab.solostudying.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.amkumirab.solostudying.data.entity.StudySessionEntity
import com.amkumirab.solostudying.domain.insights.StudyCalendar
import com.amkumirab.solostudying.domain.insights.StudyCalendarDayTotal
import com.amkumirab.solostudying.domain.insights.StudyCalendarPeriod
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
class StudyCalendarUiTest {
    @get:Rule val rule = createComposeRule()

    private val today = LocalDate.of(2026, 1, 3)
    private val studiedDay = today.minusDays(1)
    private val period = StudyCalendarPeriod(today.year, today, ZoneOffset.UTC)
    private val studiedStart = period.dayBounds(studiedDay).first

    @Test fun `tapping a calendar day shows that day's exact totals and session`() {
        val calendar = StudyCalendar(period, today.year, listOf(StudyCalendarDayTotal(studiedStart, 1_848, 1)))
        val session = StudySessionEntity(1, 2, "Algorithms", 1_848, 0, 0, studiedStart + 3_600_000, true)
        var selected by mutableStateOf(today)
        rule.setContent {
            SoloStudyingTheme {
                StudyCalendarContent(
                    calendar, selected,
                    sessions = Result.success(if (selected == studiedDay) listOf(session) else emptyList()),
                    onSelectDay = { selected = it },
                    onSelectYear = {},
                )
            }
        }

        rule.onNodeWithContentDescription("Next day").assertIsNotEnabled()
        rule.onNodeWithTag("study_calendar_day_${today.plusDays(1)}").assertDoesNotExist()
        rule.onNodeWithTag("study_calendar_day_$studiedDay").performClick().assertIsSelected()
        rule.onNodeWithTag("study_calendar_content").performScrollToIndex(3)
        rule.onNodeWithTag("study_calendar_day_total").assertTextEquals("30m 48s studied · 1 session")
        rule.onNodeWithText("Algorithms").assertExists()
        rule.onNodeWithContentDescription("Next day").performClick()
        rule.onNodeWithTag("study_calendar_day_total").assertTextEquals("0s studied · 0 sessions")
        rule.onNodeWithText("No sessions recorded on this day.").assertExists()
    }

    @Test fun `year controls only navigate inside the available history`() {
        var year by mutableStateOf(today.year)
        rule.setContent {
            SoloStudyingTheme {
                val calendar = StudyCalendar(StudyCalendarPeriod(year, today, ZoneOffset.UTC), 2025, emptyList())
                StudyCalendarContent(calendar, calendar.period.lastInspectableDay, Result.success(emptyList()), {}, { year = it })
            }
        }

        rule.onNodeWithContentDescription("Next year").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Previous year").performClick()
        rule.runOnIdle { assertEquals(2025, year) }
        rule.onNodeWithContentDescription("Previous year").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Next year").performClick()
        rule.runOnIdle { assertEquals(2026, year) }
    }
}
