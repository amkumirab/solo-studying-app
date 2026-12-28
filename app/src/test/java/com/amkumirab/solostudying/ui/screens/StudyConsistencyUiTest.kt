package com.amkumirab.solostudying.ui.screens

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.data.entity.StudySessionEntity
import com.amkumirab.solostudying.data.entity.UserProfileEntity
import com.amkumirab.solostudying.data.repository.SoloStudyingRepository
import com.amkumirab.solostudying.domain.insights.ConsistencyTotals
import com.amkumirab.solostudying.domain.insights.StudyConsistency
import com.amkumirab.solostudying.domain.session.SessionReadPeriod
import com.amkumirab.solostudying.ui.theme.SoloStudyingTheme
import com.amkumirab.solostudying.ui.viewmodel.StatusViewModel
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp")
class StudyConsistencyUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun `new sessions and changes to daily targets refresh the open report on every tab`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        val status = StatusViewModel(SoloStudyingRepository(db), context)
        var profile by mutableStateOf(UserProfileEntity(scheduleWeekdayMinutes = "1,1,1,1,1,1,1"))
        val today = SessionReadPeriod.current().todayMillis
        fun save(seconds: Long) = runBlocking {
            db.soloStudyingDao().insertSession(StudySessionEntity(
                bossId = null, bossName = "Networks", timestamp = today, durationSeconds = seconds,
                xpEarned = 0, goldEarned = 0, wasCompleted = false,
            ))
        }

        try {
            rule.setContent { SoloStudyingTheme { StudyInsightsSection(profile, status) } }
            rule.onNodeWithTag("open_study_report").performClick()
            waitFor("No study history for this period.")
            save(59)
            waitFor("Daily goals met: 0 of 1 · 0%")
            save(1)
            waitFor("Daily goals met: 1 of 1 · 100%")
            rule.onNodeWithText("Compare periods").assertDoesNotExist()
            for (tab in listOf("Month", "Year")) {
                rule.onNodeWithText(tab).performClick().assertIsSelected()
                waitFor("Daily goals met: 1 of 1 · 100%")
                rule.onNodeWithText("Active days: 1 of 1 · 100%").performScrollTo().assertIsDisplayed()
            }
            rule.runOnIdle { profile = profile.copy(scheduleWeekdayMinutes = "0,0,0,0,0,0,0") }
            waitFor("No daily targets in this period.")
        } finally {
            status.viewModelScope.cancel()
            db.close()
        }
    }

    @Test fun `comparison keeps different goal counts visible and does not replace full period rates`() {
        val trend = StudyConsistency(
            selected = ConsistencyTotals(4, 3, 3, 1),
            matched = ConsistencyTotals(2, 2, 1, 1),
            previous = ConsistencyTotals(2, 1, 2, 1),
            partialStart = null,
        )
        rule.setContent { SoloStudyingTheme { StudyConsistencyContent(trend, DateTimeFormatter.ISO_LOCAL_DATE) } }
        rule.onNodeWithText("Daily goals met: 1 of 3 · 33%").assertIsDisplayed()
        rule.onNodeWithText("Compare periods").performClick()
        rule.onNodeWithText("2 matching days · Previous → Selected").assertIsDisplayed()
        rule.onNodeWithText("Active days: 50% → 100%").assertIsDisplayed()
        rule.onNodeWithText("Daily goals: 1/2 (50%) → 1/1 (100%)").assertIsDisplayed()
        rule.onNodeWithText("Daily goals met: 1 of 3 · 33%").assertIsDisplayed()
        rule.onNodeWithText("Hide comparison").performClick()
        rule.onNodeWithText("Active days: 50% → 100%").assertDoesNotExist()
    }

    @Test fun `one missed goal is never rounded up to a perfect year`() {
        val selected = ConsistencyTotals(365, 364, 365, 364)
        val prior = ConsistencyTotals(365, 1, 365, 1)
        val trend = StudyConsistency(selected, selected, prior, null)
        rule.setContent { SoloStudyingTheme { StudyConsistencyContent(trend, DateTimeFormatter.ISO_LOCAL_DATE) } }
        rule.onNodeWithText("Daily goals met: 364 of 365 · >99%").assertIsDisplayed()
        rule.onNodeWithText("Compare periods").performClick()
        rule.onNodeWithText("Active days: <1% → >99%").assertIsDisplayed()
    }

    private fun waitFor(label: String) = rule.waitUntil(10_000) {
        rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
    }
}
