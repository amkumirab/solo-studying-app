package com.amkumirab.solostudying.ui.screens

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import com.amkumirab.solostudying.data.entity.BossEntity
import com.amkumirab.solostudying.data.entity.RewardItemEntity
import com.amkumirab.solostudying.data.entity.SkillEntity
import com.amkumirab.solostudying.data.entity.StudySessionEntity
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.data.entity.UserProfileEntity
import com.amkumirab.solostudying.data.repository.SoloStudyingRepository
import com.amkumirab.solostudying.domain.session.SessionReadPeriod
import com.amkumirab.solostudying.ui.theme.SoloStudyingTheme
import com.amkumirab.solostudying.ui.viewmodel.SoloStudyingViewModel
import com.amkumirab.solostudying.ui.viewmodel.SoloStudyingViewModelFactory
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h800dp")
class AppNavigationIntegrationTest {
    @get:Rule val rule = createComposeRule()
    private lateinit var database: SoloStudyingDatabase
    private lateinit var viewModel: SoloStudyingViewModel

    @Before fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).allowMainThreadQueries().build()
        runBlocking { database.soloStudyingDao().insertOrUpdateProfile(UserProfileEntity(hasCompletedOnboarding = true, hasCompletedTutorial = true)) }
        viewModel = SoloStudyingViewModelFactory(SoloStudyingRepository(database), context).create(SoloStudyingViewModel::class.java)
    }

    @After fun cleanup() {
        if (::viewModel.isInitialized) listOf(
            viewModel, viewModel.statusViewModel, viewModel.dungeonViewModel, viewModel.battleViewModel,
            viewModel.skillViewModel, viewModel.shopViewModel, viewModel.tutorialViewModel,
            viewModel.breakViewModel, viewModel.dailyQuestViewModel, viewModel.focusCycleViewModel,
            viewModel.focusProfileViewModel,
        ).forEach { it.viewModelScope.cancel() }
        if (::database.isInitialized) database.close()
    }

    @Test fun `home study weekly plan settings and profile remain independently reachable`() {
        val restoration = StateRestorationTester(rule)
        restoration.setContent { SoloStudyingTheme { MainAppScreen(viewModel) } }
        rule.waitUntil(10000) { rule.onAllNodesWithTag("daily_tasks_toggle").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("bottom_nav_today").assertIsSelected()
        rule.onNodeWithTag("study_hub_sections").assertDoesNotExist()
        rule.onNodeWithTag("daily_tasks_toggle").performScrollTo().performClick()
        rule.onNodeWithTag("daily_quest_board").assertExists()
        rule.onNodeWithTag("bottom_nav_dungeons").performClick()
        rule.onNodeWithTag("study_hub_goals").assertIsSelected()
        rule.onNodeWithTag("gate_status_toggle").performScrollTo().performClick()
        rule.onNodeWithText("No active penalty. Keep studying on your scheduled days to maintain your streak.").assertExists()
        rule.onNodeWithTag("study_hub_plan").performScrollTo()
        rule.onNodeWithTag("study_hub_plan").performClick()
        rule.onNodeWithText("Weekly study plan").assertExists()
        rule.onNodeWithText("Planned courses today").assertDoesNotExist()
        restoration.emulateSavedInstanceStateRestore()
        rule.onNodeWithTag("bottom_nav_dungeons").assertIsSelected()
        rule.onNodeWithTag("study_hub_plan").assertIsSelected()
        rule.onNodeWithTag("bottom_nav_shop").performClick()
        rule.onNodeWithTag("create_reward_button").assertExists()
        rule.onNodeWithTag("bottom_nav_dungeons").performClick()
        rule.onNodeWithTag("study_hub_plan").assertIsSelected()
        rule.onNodeWithTag("open_app_settings").performClick()
        rule.onAllNodesWithText("Settings").assertCountEquals(1)
        rule.onNodeWithTag("back_to_profile").assertDoesNotExist()
        rule.onNodeWithTag("app_header_back").assertExists().performClick()
        rule.onNodeWithTag("profile_overview").assertIsSelected()
        rule.onNodeWithTag("bottom_nav_today").performClick()
        rule.onNodeWithTag("daily_quest_board").assertExists()
    }

    @Test fun `today updates after a session while profile still shows older history`() {
        val period = SessionReadPeriod.current()
        val dao = database.soloStudyingDao()
        val oldSession = StudySessionEntity(
            id = 31, bossId = null, bossName = "Earlier study", durationSeconds = 1800,
            xpEarned = 30, goldEarned = 15, timestamp = period.weekMillis - 1, wasCompleted = true,
            note = "Keep this note",
        )
        runBlocking {
            val profile = checkNotNull(dao.getProfileSync())
            dao.insertOrUpdateProfile(profile.copy(scheduleDays = "Mon,Tue,Wed,Thu,Fri,Sat,Sun"))
            dao.insertSession(oldSession)
        }
        rule.setContent { SoloStudyingTheme { MainAppScreen(viewModel) } }
        fun waitForProgress(text: String) =
            rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        waitForProgress("0 of 45 minutes · 45 minutes remaining")
        runBlocking {
            dao.insertSession(oldSession.copy(
                id = 32, timestamp = period.todayMillis, durationSeconds = 900,
                bossName = "Current study", note = null,
            ))
        }
        waitForProgress("15 of 45 minutes · 30 minutes remaining")

        rule.onNodeWithTag("bottom_nav_stats").performClick()
        rule.onNodeWithTag("profile_history").performClick()
        waitForHistory(hasTestTag("session_history_31"))
        rule.onNodeWithText("Keep this note").assertExists()
    }

    @Test
    @Config(qualifiers = "port") // Fixed window dimensions can stall a text-field dialog in Robolectric.
    fun `scrolling history loads older sessions and keeps their notes editable`() {
        val dao = database.soloStudyingDao()
        runBlocking {
            for (id in 1..34) {
                dao.insertSession(StudySessionEntity(
                    id = id, bossId = null, bossName = "History session $id", durationSeconds = 600,
                    timestamp = 1_750_000_000_000L + id * 1_000L, xpEarned = 10, goldEarned = 5,
                    wasCompleted = true,
                ))
            }
        }
        rule.setContent { SoloStudyingTheme { MainAppScreen(viewModel) } }
        rule.waitUntil(10_000) {
            rule.onAllNodesWithTag("daily_tasks_toggle").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("bottom_nav_stats").performClick()
        rule.onNodeWithTag("profile_history").performClick()
        waitForHistory(hasTestTag("session_history_34"))

        val history = rule.onNodeWithTag("profile_history_list")
        fun hasSessionKey(id: Int) = history.fetchSemanticsNode().config[SemanticsProperties.IndexForKey](id) >= 0
        assertTrue(!hasSessionKey(2))
        history.performScrollToIndex(30)
        rule.waitUntil(10_000) { hasSessionKey(2) }
        history.performScrollToKey(2)
        rule.onNodeWithTag("edit_session_note_2").performScrollTo().performClick()
        rule.onNodeWithTag("session_note_editor").performTextInput("Reviewed chapter two")
        rule.onNodeWithTag("save_session_note").performClick()

        rule.waitUntil(10_000) {
            rule.onAllNodesWithText("Reviewed chapter two").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("session_note_preview_2").assertExists()
    }

    @Test fun `history shows the empty state after the first page loads`() {
        rule.setContent { SoloStudyingTheme { MainAppScreen(viewModel) } }
        rule.waitUntil(10_000) {
            rule.onAllNodesWithTag("daily_tasks_toggle").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("bottom_nav_stats").performClick()
        rule.onNodeWithTag("profile_history").performClick()
        waitForHistory(hasText("No sessions yet. Complete a study session to see it here."))
    }

    private fun waitForHistory(matcher: SemanticsMatcher) {
        rule.onNodeWithTag("profile_history").assertIsSelected()
        try {
            rule.waitUntil(10_000) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        } catch (timeout: ComposeTimeoutException) {
            throw AssertionError(rule.onNodeWithTag("profile_history_list").printToString(), timeout)
        }
    }

    @Test fun `insight ranges refresh and all time still includes older sessions`() {
        val period = SessionReadPeriod.current()
        val dao = database.soloStudyingDao()
        fun session(name: String, minutes: Long, daysAgo: Long) = StudySessionEntity(
            bossId = null, bossName = name, durationSeconds = minutes * 60L,
            timestamp = period.today.minusDays(daysAgo).atStartOfDay(period.zoneId).toInstant().toEpochMilli(),
            xpEarned = 5, goldEarned = 2, wasCompleted = true,
        )
        runBlocking {
            dao.insertSession(session("Physics", 20, 0))
            dao.insertSession(session("Engineering", 30, 15))
            dao.insertSession(session("History", 60, 75))
        }
        rule.setContent { SoloStudyingTheme { StudyInsightsSection(UserProfileEntity(), viewModel.statusViewModel) } }
        fun waitForInsight(text: String) = rule.waitUntil(10_000) {
            rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }

        waitForInsight("Top subject: Physics · 20m")
        runBlocking { dao.insertSession(session("Math", 10, 7)) }
        waitForInsight("10m more than the previous 7 days (+100%)")
        rule.onNodeWithTag("insights_range_Last30Days").performClick().assertIsSelected()
        waitForInsight("Top subject: Engineering · 30m")
        waitForInsight("Per active day: 20m")
        runBlocking { dao.insertSession(session("Physics", 15, 0)) }
        waitForInsight("Top subject: Physics · 35m")
        waitForInsight("Per active day: 25m")
        rule.onNodeWithTag("insights_range_AllTime").performClick().assertIsSelected()
        waitForInsight("Top subject: History · 1h")
        waitForInsight("Active days: 4")
        runBlocking { dao.insertSession(session("Databases", 90, 150)) }
        waitForInsight("Top subject: Databases · 1h 30m")
        waitForInsight("Active days: 5")
    }

    @Test fun `study patterns follow the selected range and refresh when another session is saved`() {
        val period = SessionReadPeriod.current()
        fun save(daysAgo: Long) = runBlocking {
            database.soloStudyingDao().insertSession(
                StudySessionEntity(
                    bossId = null, bossName = "History", durationSeconds = 600L,
                    timestamp = period.today.minusDays(daysAgo).atTime(18, 30)
                        .atZone(period.zoneId).toInstant().toEpochMilli(),
                    xpEarned = 5, goldEarned = 2, wasCompleted = true,
                )
            )
        }
        save(15)
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            SoloStudyingTheme { StudyInsightsSection(UserProfileEntity(), viewModel.statusViewModel) }
        }
        fun waitFor(text: String) = rule.waitUntil(10_000) {
            rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("open_study_patterns").performClick()
        waitFor("No study time recorded in this range.")
        rule.onNodeWithText("Done").performClick()
        rule.onNodeWithTag("insights_range_Last30Days").performClick()
        rule.onNodeWithTag("open_study_patterns").performClick()
        waitFor("18:00–18:59 · 1 session")
        save(0)
        waitFor("18:00–18:59 · 2 sessions")
        rule.onNodeWithText("Hours").performScrollTo().performClick().assertIsSelected()
        restoration.emulateSavedInstanceStateRestore()
        waitFor("18:00–18:59 · 2 sessions")
        rule.onNodeWithText("Hours").assertIsSelected()
        rule.onNodeWithText("Done").performClick()
        rule.onNodeWithTag("insights_range_Last30Days").assertIsSelected()
        rule.onNodeWithTag("study_patterns_dialog").assertDoesNotExist()
    }

    @Test fun `study progress keeps the range and refreshes subjects and skills independently`() {
        val dao = database.soloStudyingDao()
        val period = SessionReadPeriod.current()
        val oldSession = StudySessionEntity(
            bossId = null, bossName = "Algorithms", durationSeconds = 600L,
            timestamp = period.today.minusDays(18).atStartOfDay(period.zoneId).toInstant().toEpochMilli(),
            xpEarned = 0, goldEarned = 0, wasCompleted = true,
        )
        val skill = SkillEntity(id = 700, name = "Recall", spentSeconds = 120L, targetMinutes = 3)
        runBlocking {
            dao.insertSession(oldSession)
            dao.insertSkill(skill)
        }
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            SoloStudyingTheme { StudyInsightsSection(UserProfileEntity(), viewModel.statusViewModel) }
        }
        fun waitFor(text: String) = rule.waitUntil(10_000) {
            rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("insights_range_Last30Days").performClick()
        rule.onNodeWithTag("open_study_progress").performClick()
        waitFor("10m · 1 session")
        runBlocking { dao.insertSession(oldSession.copy(timestamp = period.todayMillis)) }
        waitFor("20m · 2 sessions")
        rule.onNodeWithText("Skills").performClick().assertIsSelected()
        waitFor("1m to mastery")
        runBlocking { dao.updateSkill(skill.copy(spentSeconds = 160L)) }
        waitFor("20s to mastery")
        restoration.emulateSavedInstanceStateRestore()
        waitFor("20s to mastery")
        rule.onNodeWithText("Skills").assertIsSelected()
        rule.onNodeWithText("Subjects").performClick()
        waitFor("20m · 2 sessions")
        rule.onNodeWithText("Done").performClick()
        rule.onNodeWithTag("insights_range_Last30Days").assertIsSelected()
        rule.onNodeWithTag("study_progress_dialog").assertDoesNotExist()
    }

    @Test fun `freeze purchase needs confirmation and updates rewards and profile together`() {
        val dao = database.soloStudyingDao()
        val original = runBlocking {
            checkNotNull(dao.getProfileSync()).copy(gold = 250).also { dao.insertOrUpdateProfile(it) }
        }
        rule.setContent { SoloStudyingTheme { MainAppScreen(viewModel) } }
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("daily_tasks_toggle").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("bottom_nav_shop").performClick()
        val buy = rule.onNodeWithTag("streak_freeze_offer")
        buy.performScrollTo().assertIsEnabled().performClick()
        rule.onNodeWithText("Cancel").performClick()
        assertEquals(original, runBlocking { dao.getProfileSync() })
        buy.performClick()
        rule.onNodeWithText("Spend 120 Gold").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("1 / 1 ready").fetchSemanticsNodes().isNotEmpty() }
        buy.assertDoesNotExist()
        val saved = runBlocking { checkNotNull(dao.getProfileSync()) }
        assertEquals(original.copy(gold = 130, streakFreezePurchasedOn = java.time.LocalDate.now().toString()), saved)
        rule.onNodeWithTag("bottom_nav_stats").performClick()
        rule.onNodeWithText("Streak Freeze ready").performScrollTo().assertIsDisplayed()
    }

    @Test fun `shop shows a gold shortfall and a protected date separately at larger font size`() {
        val dao = database.soloStudyingDao()
        val yesterday = java.time.LocalDate.now().minusDays(1)
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.4f)) {
                SoloStudyingTheme { MainAppScreen(viewModel) }
            }
        }
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("daily_tasks_toggle").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("bottom_nav_shop").performClick()
        rule.onNodeWithText("Need 20 more Gold").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("streak_freeze_offer").assertIsNotEnabled()
        runBlocking {
            val updated = checkNotNull(dao.getProfileSync()).copy(gold = 300, lastProtectedDate = yesterday.toString())
            dao.insertOrUpdateProfile(updated)
        }
        val available = "Available again on ${yesterday.plusDays(7)}"
        rule.waitUntil(10_000) { rule.onAllNodesWithText(available).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(available).performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("streak_freeze_offer").assertDoesNotExist()
        rule.onNodeWithTag("bottom_nav_stats").performClick()
        rule.onNodeWithText("Last protected: $yesterday").performScrollTo().assertIsDisplayed()
    }

    @Test fun `rewards refresh after a change made while another tab is visible`() {
        rule.setContent { SoloStudyingTheme { MainAppScreen(viewModel) } }
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("daily_tasks_toggle").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("bottom_nav_shop").performClick()
        rule.onNodeWithTag("create_reward_button").assertIsDisplayed()
        rule.onNodeWithTag("bottom_nav_today").performClick()

        val name = "Library break"
        runBlocking {
            database.soloStudyingDao().insertReward(
                RewardItemEntity(name = name, description = "Read for fun.", cost = 5, rewardType = "One-Time"),
            )
        }
        rule.onNodeWithText(name).assertDoesNotExist()

        rule.onNodeWithTag("bottom_nav_shop").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(name).assertIsDisplayed()
    }

    @Test fun `leaving session keeps timer active and return bar restores paused session`() {
        rule.setContent { SoloStudyingTheme { MainAppScreen(viewModel) } }
        rule.waitUntil(10000) { rule.onAllNodesWithTag("daily_tasks_toggle").fetchSemanticsNodes().isNotEmpty() }
        rule.runOnIdle { viewModel.battleViewModel.selectAndStartFreeStudy(25) }
        rule.waitUntil(10000) { viewModel.isBattleActive }
        rule.onNodeWithTag("bottom_nav_today").performClick()
        rule.onNodeWithTag("focus_navigation_warning_dialog").assertExists()
        rule.onNodeWithTag("keep_focusing_button").performClick()
        rule.onNodeWithTag("return_to_session").assertDoesNotExist()
        rule.onNodeWithTag("bottom_nav_today").performClick()
        rule.onNodeWithTag("confirm_leave_focus_screen_button").performClick()
        rule.onNodeWithText("Session in progress").assertExists()
        rule.runOnIdle {
            assertTrue(viewModel.isBattleActive)
            viewModel.battleViewModel.pauseBattle()
        }
        rule.onNodeWithText("Session paused").assertExists()
        val remaining = viewModel.battleTimeLeftSeconds
        rule.onNodeWithTag("return_to_session").performClick()
        rule.onNodeWithTag("return_to_session").assertDoesNotExist()
        rule.runOnIdle {
            assertTrue(viewModel.isBattleActive && viewModel.isBattlePaused)
            assertEquals(remaining, viewModel.battleTimeLeftSeconds)
        }
    }

    @Test fun `goal creation remains visible at large font size`() {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.6f)) {
                SoloStudyingTheme { MainAppScreen(viewModel) }
            }
        }
        rule.waitUntil(10000) { rule.onAllNodesWithTag("daily_tasks_toggle").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("bottom_nav_dungeons").performClick()
        rule.onNodeWithTag("create_boss_button").assertIsDisplayed().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test fun `Study restores each section scroll and expanded recovery details`() {
        runBlocking {
            repeat(12) { index ->
                database.soloStudyingDao().insertBoss(BossEntity(
                    name = "Course ${index + 1}", difficulty = "Medium", requiredMinutes = 600,
                    createdAt = index.toLong(),
                ))
            }
        }
        val restoration = StateRestorationTester(rule)
        restoration.setContent { SoloStudyingTheme { MainAppScreen(viewModel) } }
        rule.waitUntil(10000) {
            rule.onAllNodesWithTag("daily_tasks_toggle").fetchSemanticsNodes().isNotEmpty() &&
                viewModel.bosses.value.size == 12
        }
        rule.onNodeWithTag("bottom_nav_dungeons").performClick()
        rule.onNodeWithTag("gate_status_toggle").performScrollTo().performClick()
        rule.onNodeWithTag("study_hub_focus").performScrollTo().performClick()
        rule.onNodeWithTag("study_hub_goals").performScrollTo().performClick()
        rule.onNodeWithText("No active penalty. Keep studying on your scheduled days to maintain your streak.").assertExists()

        rule.onNodeWithText("COURSE 1").performScrollTo()
        fun offset() = rule.onNode(hasScrollAction() and hasAnyDescendant(hasText("COURSE 1")))
            .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        val goalsOffset = offset()
        assertTrue(goalsOffset > 0f)
        // Invoke section navigation directly so the test does not scroll back to the header first.
        rule.onNodeWithTag("study_hub_focus").performSemanticsAction(SemanticsActions.OnClick) { it() }
        rule.onNodeWithTag("study_hub_plan").performSemanticsAction(SemanticsActions.OnClick) { it() }
        rule.onNodeWithTag("study_hub_goals").performSemanticsAction(SemanticsActions.OnClick) { it() }
        assertEquals(goalsOffset, offset(), 0f)
        restoration.emulateSavedInstanceStateRestore()
        assertEquals(goalsOffset, offset(), 0f)
        rule.onNodeWithText("No active penalty. Keep studying on your scheduled days to maintain your streak.").assertExists()
    }
}
