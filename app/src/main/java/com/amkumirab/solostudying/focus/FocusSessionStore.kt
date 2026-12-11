package com.amkumirab.solostudying.focus

import android.content.Context
import androidx.core.content.edit
import java.util.UUID
import kotlin.math.min

data class FocusSessionSnapshot(
    val isActive: Boolean,
    val isFreeStudy: Boolean,
    val isPaused: Boolean,
    val timeLeftSeconds: Long,
    val timeSpentSeconds: Long,
    val initialBossTimeSpentSeconds: Long,
    val lastTickTimeMillis: Long,
    val bossId: Int?,
    val skillId: Int?,
    val dailyQuestId: Int? = null,
    val dailyQuestTitle: String? = null,
    val bossStepId: Int? = null,
    val bossStepTitle: String? = null,
    val bossTitle: String? = null,
    val skillTitle: String? = null,
    val isTimedBossSession: Boolean = false,
)

class FocusSessionStore(context: Context) {

    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun read(): FocusSessionSnapshot? {
        val isActive = preferences.getBoolean(KEY_ACTIVE, false)
        val isFreeStudy = preferences.getBoolean(KEY_FREE_STUDY, false)
        if (!isActive && !isFreeStudy) return null

        return FocusSessionSnapshot(
            isActive = true,
            isFreeStudy = isFreeStudy,
            isPaused = preferences.getBoolean(KEY_PAUSED, false),
            timeLeftSeconds = preferences.getLong(KEY_TIME_LEFT, 0L).coerceAtLeast(0L),
            timeSpentSeconds = preferences.getLong(KEY_TIME_SPENT, 0L).coerceAtLeast(0L),
            initialBossTimeSpentSeconds = preferences
                .getLong(KEY_INITIAL_BOSS_TIME_SPENT, 0L)
                .coerceAtLeast(0L),
            lastTickTimeMillis = preferences.getLong(KEY_LAST_TICK, 0L),
            bossId = preferences.getInt(KEY_BOSS_ID, NO_ID).takeUnless { it == NO_ID },
            skillId = preferences.getInt(KEY_SKILL_ID, NO_ID).takeUnless { it == NO_ID },
            dailyQuestId = preferences.getInt(KEY_DAILY_QUEST_ID, NO_ID).takeUnless { it == NO_ID },
            dailyQuestTitle = preferences.getString(KEY_DAILY_QUEST_TITLE, null),
            bossStepId = preferences.getInt(KEY_BOSS_STEP_ID, NO_ID).takeUnless { it == NO_ID },
            bossStepTitle = preferences.getString(KEY_BOSS_STEP_TITLE, null),
            bossTitle = preferences.getString(KEY_BOSS_TITLE, null),
            skillTitle = preferences.getString(KEY_SKILL_TITLE, null),
            isTimedBossSession = preferences.getBoolean(KEY_TIMED_BOSS, false),
        )
    }

    fun write(snapshot: FocusSessionSnapshot) {
        preferences.edit {
            putBoolean(KEY_ACTIVE, snapshot.isActive)
            putBoolean(KEY_FREE_STUDY, snapshot.isFreeStudy)
            putBoolean(KEY_PAUSED, snapshot.isPaused)
            putLong(KEY_TIME_LEFT, snapshot.timeLeftSeconds.coerceAtLeast(0L))
            putLong(KEY_TIME_SPENT, snapshot.timeSpentSeconds.coerceAtLeast(0L))
            putLong(
                KEY_INITIAL_BOSS_TIME_SPENT,
                snapshot.initialBossTimeSpentSeconds.coerceAtLeast(0L),
            )
            putLong(KEY_LAST_TICK, snapshot.lastTickTimeMillis)
            putInt(KEY_BOSS_ID, snapshot.bossId ?: NO_ID)
            putInt(KEY_SKILL_ID, snapshot.skillId ?: NO_ID)
            putInt(KEY_DAILY_QUEST_ID, snapshot.dailyQuestId ?: NO_ID)
            putString(KEY_DAILY_QUEST_TITLE, snapshot.dailyQuestTitle)
            putInt(KEY_BOSS_STEP_ID, snapshot.bossStepId ?: NO_ID)
            putString(KEY_BOSS_STEP_TITLE, snapshot.bossStepTitle)
            putString(KEY_BOSS_TITLE, snapshot.bossTitle)
            putString(KEY_SKILL_TITLE, snapshot.skillTitle)
            putBoolean(KEY_TIMED_BOSS, snapshot.isTimedBossSession)
        }
    }

    internal fun trackingId(): String? = preferences.getString(KEY_TRACKING_ID, null)

    internal fun ensureTrackingId(): String = trackingId() ?: UUID.randomUUID().toString().also { id ->
        preferences.edit { putString(KEY_TRACKING_ID, id) }
    }

    fun requestFinish(): Boolean {
        if (read() == null) return false
        preferences.edit { putBoolean(KEY_FINISH_REQUESTED, true) }
        return true
    }

    fun consumeFinishRequest(): Boolean {
        val requested = preferences.getBoolean(KEY_FINISH_REQUESTED, false)
        if (requested) {
            preferences.edit { remove(KEY_FINISH_REQUESTED) }
        }
        return requested
    }

    fun clear() {
        preferences.edit { clear() }
    }

    companion object {
        const val PREFERENCES_NAME = "solo_studying_battle_prefs"

        private const val KEY_ACTIVE = "session_battle_active"
        private const val KEY_TIMED_BOSS = "session_timed_boss"
        private const val KEY_FREE_STUDY = "session_free_active"
        private const val KEY_PAUSED = "session_battle_paused"
        private const val KEY_TIME_LEFT = "session_time_left"
        private const val KEY_TIME_SPENT = "session_time_spent"
        private const val KEY_INITIAL_BOSS_TIME_SPENT = "session_boss_spent_initial"
        private const val KEY_LAST_TICK = "session_last_tick"
        private const val KEY_BOSS_ID = "session_boss_id"
        private const val KEY_SKILL_ID = "session_skill_id"
        private const val KEY_DAILY_QUEST_ID = "session_daily_quest_id"
        private const val KEY_DAILY_QUEST_TITLE = "session_daily_quest_title"
        private const val KEY_BOSS_STEP_ID = "session_boss_step_id"
        private const val KEY_BOSS_STEP_TITLE = "session_boss_step_title"
        private const val KEY_BOSS_TITLE = "session_boss_title"
        private const val KEY_SKILL_TITLE = "session_skill_title"
        private const val KEY_FINISH_REQUESTED = "session_finish_requested"
        private const val KEY_TRACKING_ID = "session_tracking_id"
        private const val NO_ID = -1
    }
}

enum class FocusSessionControlAction {
    Pause,
    Resume,
}

fun applyFocusSessionControl(
    snapshot: FocusSessionSnapshot,
    action: FocusSessionControlAction,
    nowMillis: Long,
): FocusSessionSnapshot {
    if (!snapshot.isActive) return snapshot

    val current = reconcileFocusSession(snapshot, nowMillis)
    if (current.timeLeftSeconds <= 0L) return current

    return when (action) {
        FocusSessionControlAction.Pause -> {
            if (current.isPaused) current else current.copy(
                isPaused = true,
                lastTickTimeMillis = nowMillis,
            )
        }

        FocusSessionControlAction.Resume -> {
            if (!current.isPaused) current else current.copy(
                isPaused = false,
                lastTickTimeMillis = nowMillis,
            )
        }
    }
}

fun FocusSessionSnapshot.displayTitle(): String = when {
    !bossStepTitle.isNullOrBlank() -> bossStepTitle
    !dailyQuestTitle.isNullOrBlank() -> dailyQuestTitle
    !bossTitle.isNullOrBlank() -> bossTitle
    !skillTitle.isNullOrBlank() -> skillTitle
    isFreeStudy -> "Free study"
    else -> "Focus session"
}

fun reconcileFocusSession(
    snapshot: FocusSessionSnapshot,
    nowMillis: Long,
): FocusSessionSnapshot {
    if (!snapshot.isActive || snapshot.isPaused || snapshot.lastTickTimeMillis <= 0L) {
        return snapshot
    }

    val elapsedMillis = (nowMillis - snapshot.lastTickTimeMillis).coerceAtLeast(0L)
    val elapsedSeconds = elapsedMillis / 1_000L
    if (elapsedSeconds <= 0L) return snapshot

    val appliedSeconds = min(elapsedSeconds, snapshot.timeLeftSeconds)
    return snapshot.copy(
        timeLeftSeconds = snapshot.timeLeftSeconds - appliedSeconds,
        timeSpentSeconds = snapshot.timeSpentSeconds + appliedSeconds,
        lastTickTimeMillis = snapshot.lastTickTimeMillis + appliedSeconds * 1_000L,
    )
}
