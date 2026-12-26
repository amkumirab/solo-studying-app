package com.amkumirab.solostudying.domain.insights

import com.amkumirab.solostudying.data.entity.BossEntity
import com.amkumirab.solostudying.data.entity.SkillEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StudyProgressTest {
    private val goal = BossEntity(
        id = 4, name = "Physics", difficulty = "Medium", requiredMinutes = 120, timeSpentSeconds = 4_800L,
    )

    @Test fun `steps and renames stay with the same goal even if another goal has the same name`() {
        val subjects = subjectProgress(
            listOf(
                SubjectTimeGroup(4, "Physics: Waves", false, 600, 2, 0),
                SubjectTimeGroup(4, "Old course", false, 400, 1, 200),
                SubjectTimeGroup(5, "Physics", false, 90, 1, 0),
                SubjectTimeGroup(null, "Physics", true, 120, 1, 0),
            ),
            listOf(goal, goal.copy(id = 5)), mapOf(4 to "Electromagnetism"), InsightRange.Last7Days,
        )
        assertEquals(listOf("Electromagnetism", "Physics", "Physics"), subjects.map { it.name })
        assertEquals(3, subjects.distinctBy { it.key }.size)
        assertEquals(1_210L, subjects.sumOf { it.seconds })
        val first = subjects.first()
        assertEquals(3, first.sessionCount)
        assertEquals(200L, first.previousSeconds)
        assertEquals(2_400L, first.target!!.remainingSeconds)
        assertNull(subjects[1].target)
    }

    @Test fun `sessions without a goal keep meaningful parentheses and suspended time`() {
        val subjects = subjectProgress(
            listOf(
                SubjectTimeGroup(null, "Math (I)", true, 100, 1, 0),
                SubjectTimeGroup(null, "Math (I) (Suspended)", true, 50, 1, 0),
                SubjectTimeGroup(null, "Math (II)", true, 120, 1, 0),
                SubjectTimeGroup(null, null, false, 1, 1, 0),
            ),
            emptyList(), emptyMap(), InsightRange.AllTime,
        )
        assertEquals(listOf("Math (I)", "Math (II)", "Study Session"), subjects.map { it.name })
        assertEquals(150L, subjects.first().seconds)
        assertNull(subjects.first().previousSeconds)
    }

    @Test fun `skills closest to mastery come first and extra time remains visible`() {
        val skills = skillProgress(
            listOf(
                SkillEntity(9, "Recall", 10, 620, isUnlocked = true),
                SkillEntity(3, "Writing", 30, 600),
                SkillEntity(7, "Recall", 60, 3_580),
            ),
        )
        assertEquals(listOf(7, 3, 9), skills.map { it.id })
        assertEquals(20L, skills.first().target.remainingSeconds)
        assertEquals(620L, skills.last().target.spentSeconds)
        assertEquals(0L, skills.last().target.remainingSeconds)
        assertEquals(1f, skills.last().target.fraction)
    }
}
