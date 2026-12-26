package com.amkumirab.solostudying.domain.insights

import com.amkumirab.solostudying.data.entity.BossEntity
import com.amkumirab.solostudying.data.entity.SkillEntity

data class SubjectTimeGroup(
    val bossId: Int?,
    val bossName: String?,
    val isFreeStudy: Boolean,
    val seconds: Long,
    val sessionCount: Int,
    val previousSeconds: Long,
) {
    // Only strip the markers used when saving a session, not course names like "Math (II)".
    internal val label: String
        get() = bossName?.removeSuffix(" (Suspended)")?.removeSuffix(" (Manual Conquest)")
            ?.takeIf { it.isNotBlank() } ?: if (isFreeStudy) "Free Study" else "Study Session"
}

internal data class TimeTarget(val spentSeconds: Long, val targetSeconds: Long) {
    val remainingSeconds = (targetSeconds - spentSeconds).coerceAtLeast(0L)
    val reached = targetSeconds > 0 && remainingSeconds == 0L
    val fraction = if (targetSeconds > 0) (spentSeconds.toFloat() / targetSeconds).coerceIn(0f, 1f) else 0f
}

internal data class SubjectProgress(
    val key: String,
    val name: String,
    val goalId: Int?,
    val isFreeStudy: Boolean,
    val seconds: Long,
    val sessionCount: Int,
    val previousSeconds: Long?,
    val target: TimeTarget?,
)

internal fun subjectProgress(
    groups: List<SubjectTimeGroup>,
    goals: List<BossEntity>,
    plannerNames: Map<Int, String>,
    range: InsightRange,
): List<SubjectProgress> {
    val goalsById = goals.associateBy { it.id }
    return groups.groupBy {
        when {
            it.isFreeStudy -> "free:${it.label}"
            it.bossId != null -> "goal:${it.bossId}"
            else -> "session:${it.label}"
        }
    }.map { (key, records) ->
        // The query puts the most recently saved title first for removed goals.
        val latest = records.first()
        val id = latest.bossId.takeUnless { latest.isFreeStudy }
        val goal = goalsById[id]
        SubjectProgress(
            key = key,
            name = plannerNames[id] ?: goal?.name ?: latest.label,
            goalId = id,
            isFreeStudy = latest.isFreeStudy,
            seconds = records.sumOf { it.seconds },
            sessionCount = records.sumOf { it.sessionCount },
            previousSeconds = range.dayCount?.let { records.sumOf { it.previousSeconds } },
            target = goal?.takeIf { it.requiredMinutes > 0 }?.let {
                TimeTarget(it.timeSpentSeconds, it.requiredMinutes * 60L)
            },
        )
    }.sortedWith(compareByDescending<SubjectProgress> { it.seconds }.thenBy { it.name }.thenBy { it.key })
}

internal data class SkillProgress(val id: Int, val name: String, val target: TimeTarget, val mastered: Boolean)

internal fun skillProgress(skills: List<SkillEntity>): List<SkillProgress> =
    skills.map {
        val target = TimeTarget(it.spentSeconds, it.targetMinutes * 60L)
        SkillProgress(it.id, it.name, target, it.isUnlocked || target.reached)
    }.sortedWith(
        compareBy<SkillProgress> { it.mastered }
            .thenBy { if (it.target.targetSeconds > 0) it.target.remainingSeconds else Long.MAX_VALUE }
            .thenBy { it.name }.thenBy { it.id },
    )
