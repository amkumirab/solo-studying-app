package com.amkumirab.solostudying.ui.screens

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.amkumirab.solostudying.data.entity.SkillEntity
import com.amkumirab.solostudying.domain.insights.InsightRange
import com.amkumirab.solostudying.domain.insights.SubjectProgress
import com.amkumirab.solostudying.domain.insights.TimeTarget
import com.amkumirab.solostudying.domain.insights.skillProgress
import com.amkumirab.solostudying.ui.theme.SoloStudyingTheme
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp")
class StudyProgressUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun `a narrow screen shows previous totals and separates the goal from recent study`() {
        val subject = SubjectProgress(
            "goal:1", "Operating systems", 1, false, 1_800L, 2, 1_200L, TimeTarget(4_800, 7_200),
        )
        rule.setContent {
            SoloStudyingTheme {
                StudyProgressDialog(
                    InsightRange.Last7Days,
                    loadSubjects = { flowOf(listOf(subject)) },
                    loadSkills = { flowOf(skillProgress(List(20) { SkillEntity(it + 1, "Recall", 10 + it) })) },
                    onClose = {},
                )
            }
        }
        rule.onNodeWithText("30m · 2 sessions").assertIsDisplayed()
        rule.onNodeWithText("Previous: 20m · 10m more").assertExists()
        rule.onNodeWithText("Goal: 1h 20m of 2h").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("40m left").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Skills").performClick().assertIsSelected()
        rule.onNodeWithText("All time · 0 of 20 mastered").assertIsDisplayed()
        rule.onNodeWithTag("skill_progress_list").performScrollToNode(hasText("29m to mastery"))
        rule.onNodeWithText("29m to mastery").assertIsDisplayed()
    }

    @Test fun `an empty comparison identifies the selected window and the previous one`() {
        rule.setContent {
            SoloStudyingTheme {
                StudyProgressDialog(
                    InsightRange.Last7Days,
                    loadSubjects = { flowOf(emptyList()) },
                    loadSkills = { flowOf(emptyList()) },
                    onClose = {},
                )
            }
        }
        rule.onNodeWithText("Last 7 days vs. previous 7 days").assertIsDisplayed()
        rule.onNodeWithText("No study recorded in either period.").assertIsDisplayed()
    }

    @Test fun `free study keeps its recorded name without a repeated label or a lifetime comparison`() {
        val saved = SubjectProgress("free:Astral Free Study", "Astral Free Study", null, true, 1_536L, 7, null, null)
        rule.setContent {
            SoloStudyingTheme {
                StudyProgressDialog(
                    InsightRange.AllTime,
                    loadSubjects = { flowOf(listOf(saved)) },
                    loadSkills = { flowOf(emptyList()) },
                    onClose = {},
                )
            }
        }
        rule.onNodeWithText("Astral Free Study").assertIsDisplayed()
        rule.onNodeWithText("25m 36s · 7 sessions").assertIsDisplayed()
        rule.onNodeWithText("Previous:", substring = true).assertDoesNotExist()
    }

    @Test fun `the report can retry and show empty subjects and skills independently`() {
        var unavailable = true
        rule.setContent {
            SoloStudyingTheme {
                StudyProgressDialog(
                    InsightRange.AllTime,
                    loadSubjects = { if (unavailable) flow { error("Unavailable") } else flowOf(emptyList()) },
                    loadSkills = { flowOf(emptyList()) },
                    onClose = {},
                )
            }
        }
        rule.onNodeWithText("The study report could not be loaded.").assertExists()
        rule.runOnIdle { unavailable = false }
        rule.onNodeWithText("Retry").performClick()
        rule.onNodeWithText("No study time recorded yet.").assertIsDisplayed()
        rule.onNodeWithText("Skills").performClick()
        rule.onNodeWithText("Add a skill in Profile → Skills to track your progress.").assertIsDisplayed()
    }
}
