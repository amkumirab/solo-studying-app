package com.amkumirab.solostudying.data.dao

import androidx.paging.PagingSource
import androidx.room.*
import com.amkumirab.solostudying.data.entity.*
import com.amkumirab.solostudying.domain.insights.InsightSessionGroup
import com.amkumirab.solostudying.domain.insights.StudyDayTotal
import com.amkumirab.solostudying.domain.insights.StudyTimeGroup
import com.amkumirab.solostudying.domain.insights.SubjectTimeGroup
import kotlinx.coroutines.flow.Flow

private const val VISIBLE_GOAL = """
    goal.archivedAtMillis IS NULL AND (goal.secondGateOfId IS NULL OR EXISTS (
        SELECT 1 FROM bosses AS parent WHERE parent.id = goal.secondGateOfId
        AND parent.archivedAtMillis IS NULL
    ))
"""

internal const val SESSION_RANGE_QUERY =
    "SELECT * FROM study_sessions WHERE timestamp >= :startMillis AND timestamp < :endMillis " +
        "ORDER BY timestamp DESC, id ASC"

private const val SESSION_HISTORY_QUERY = "SELECT * FROM study_sessions ORDER BY timestamp DESC, id ASC"

data class ReminderStudyTotals(val todaySeconds: Long, val weekSeconds: Long)

@Dao
interface SoloStudyingDao {

    // --- Bosses ---
    @Query("SELECT goal.* FROM bosses AS goal WHERE " + VISIBLE_GOAL + " ORDER BY goal.createdAt DESC")
    fun getAllBosses(): Flow<List<BossEntity>>

    @Query("SELECT goal.* FROM bosses AS goal WHERE goal.id = :id AND " + VISIBLE_GOAL)
    suspend fun getBossById(id: Int): BossEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBoss(boss: BossEntity): Long

    @Update
    suspend fun updateBoss(boss: BossEntity)

    @Query("SELECT * FROM bosses WHERE archivedAtMillis IS NOT NULL ORDER BY archivedAtMillis DESC, id DESC")
    fun getArchivedBosses(): Flow<List<BossEntity>>

    @Query("SELECT * FROM bosses WHERE secondGateOfId = :id")
    suspend fun getSecondGate(id: Int): BossEntity?

    @Query("UPDATE bosses SET archivedAtMillis = :archivedAt WHERE id = :id AND archivedAtMillis IS NULL")
    suspend fun archiveBoss(id: Int, archivedAt: Long): Int

    @Query("""
        UPDATE bosses SET archivedAtMillis = NULL WHERE id = :id AND archivedAtMillis IS NOT NULL
        AND (secondGateOfId IS NULL OR secondGateOfId IN (SELECT id FROM bosses WHERE archivedAtMillis IS NULL))
    """)
    suspend fun restoreBoss(id: Int): Int

    @Query("""
        UPDATE bosses SET timeSpentSeconds = :seconds, isCompleted = :completed
        WHERE id = :id AND (isCompleted = 0 OR :completed = 1)
    """)
    suspend fun updateBossProgress(id: Int, seconds: Long, completed: Boolean)

    // --- Boss study steps ---
    @Query("SELECT * FROM boss_steps ORDER BY bossId ASC, sortOrder ASC, createdAt ASC")
    fun getAllBossSteps(): Flow<List<BossStepEntity>>

    @Query("SELECT * FROM boss_steps WHERE id = :id LIMIT 1")
    suspend fun getBossStepById(id: Int): BossStepEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM boss_steps WHERE bossId = :bossId")
    suspend fun getNextBossStepOrder(bossId: Int): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBossStep(step: BossStepEntity): Long

    @Update
    suspend fun updateBossStep(step: BossStepEntity)

    @Delete
    suspend fun deleteBossStep(step: BossStepEntity)

    // --- Dungeons ---
    @Query("SELECT * FROM dungeons ORDER BY id ASC")
    fun getAllDungeons(): Flow<List<DungeonEntity>>

    @Query("SELECT * FROM dungeons WHERE name = :name ORDER BY id ASC")
    suspend fun getDungeonsNamed(name: String): List<DungeonEntity>

    @Query("SELECT * FROM dungeons WHERE id = :id")
    suspend fun getDungeonById(id: Int): DungeonEntity?

    @Query("UPDATE bosses SET dungeonId = :id WHERE dungeonId IS NULL AND dungeonName = :name")
    suspend fun linkLegacyGoals(id: Int, name: String)

    @Update
    suspend fun updateDungeon(dungeon: DungeonEntity)

    @Insert
    suspend fun insertDungeon(dungeon: DungeonEntity): Long

    @Delete
    suspend fun deleteDungeon(dungeon: DungeonEntity)

    // --- Boss-skill relationships ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBossSkill(bossSkill: BossSkillEntity)

    @Query("DELETE FROM boss_skills WHERE bossId = :bossId")
    suspend fun deleteBossSkillsForBoss(bossId: Int)

    @Query("SELECT skills.* FROM skills INNER JOIN boss_skills ON skills.id = boss_skills.skillId WHERE boss_skills.bossId = :bossId")
    fun getSkillsForBoss(bossId: Int): Flow<List<SkillEntity>>

    // --- User Profile ---
    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    fun getUserProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    suspend fun getProfileSync(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateProfile(profile: UserProfileEntity)

    // --- Rewards ---
    @Query("SELECT * FROM rewards ORDER BY cost ASC")
    fun getAllRewards(): Flow<List<RewardItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReward(reward: RewardItemEntity): Long

    @Delete
    suspend fun deleteReward(reward: RewardItemEntity)

    // --- Reward Balances ---
    @Query("SELECT * FROM reward_balances ORDER BY rewardName ASC")
    fun getAllBalances(): Flow<List<RewardBalanceEntity>>

    @Query("SELECT * FROM reward_balances WHERE rewardName = :name LIMIT 1")
    suspend fun getBalanceByName(name: String): RewardBalanceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateBalance(balance: RewardBalanceEntity)

    // --- Study Sessions ---
    @Query(SESSION_HISTORY_QUERY)
    fun getAllSessions(): Flow<List<StudySessionEntity>>

    @Query(SESSION_HISTORY_QUERY)
    fun sessionHistoryPagingSource(): PagingSource<Int, StudySessionEntity>

    @Query(SESSION_RANGE_QUERY)
    fun getSessionsBetween(startMillis: Long, endMillis: Long): Flow<List<StudySessionEntity>>

    @Query("SELECT * FROM study_sessions WHERE timestamp >= :startMillis ORDER BY timestamp DESC, id ASC")
    fun getSessionsSince(startMillis: Long): Flow<List<StudySessionEntity>>

    @Query("SELECT COALESCE(SUM(durationSeconds), 0) FROM study_sessions WHERE bossId = :bossId")
    suspend fun getRecordedBossStudySeconds(bossId: Int): Long

    @Query("""
        SELECT COALESCE(SUM(CASE WHEN timestamp >= :todayStart THEN durationSeconds ELSE 0 END), 0) AS todaySeconds,
               COALESCE(SUM(CASE WHEN timestamp >= :weekStart THEN durationSeconds ELSE 0 END), 0) AS weekSeconds
        FROM study_sessions WHERE timestamp >= MIN(:todayStart, :weekStart)
    """)
    suspend fun getReminderStudyTotals(todayStart: Long, weekStart: Long): ReminderStudyTotals

    @RawQuery(observedEntities = [StudySessionEntity::class])
    fun getRecentInsightGroups(query: RoomRawQuery): Flow<List<InsightSessionGroup>>

    @Query("SELECT MIN(timestamp) FROM study_sessions")
    suspend fun getEarliestSessionTimestamp(): Long?

    @RawQuery
    suspend fun readInsightGroups(query: RoomRawQuery): List<InsightSessionGroup>

    @RawQuery
    suspend fun readStudyDayTotals(query: RoomRawQuery): List<StudyDayTotal>

    // Keep sessions with the same timestamp together at page boundaries.
    @Query("""
        SELECT timestamp, SUM(durationSeconds) AS studySeconds, COUNT(*) AS sessionCount
        FROM study_sessions
        WHERE timestamp >= :startMillis AND timestamp < :endMillis AND durationSeconds > 0
        GROUP BY timestamp ORDER BY timestamp DESC LIMIT :pageSize
    """)
    suspend fun readStudyTimes(startMillis: Long, endMillis: Long, pageSize: Int): List<StudyTimeGroup>

    @Query("""
        SELECT bossId, bossName, isFreeStudy,
               SUM(CASE WHEN timestamp >= :currentStart THEN durationSeconds ELSE 0 END) AS seconds,
               COUNT(CASE WHEN timestamp >= :currentStart THEN 1 END) AS sessionCount,
               SUM(CASE WHEN timestamp < :currentStart THEN durationSeconds ELSE 0 END) AS previousSeconds
        FROM study_sessions
        WHERE timestamp >= :start AND timestamp < :endExclusive AND durationSeconds > 0
        GROUP BY bossId, bossName, isFreeStudy
        ORDER BY MAX(timestamp) DESC, MAX(id) DESC
    """)
    fun subjectTimes(start: Long, currentStart: Long, endExclusive: Long): Flow<List<SubjectTimeGroup>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: StudySessionEntity): Long

    @Query("UPDATE study_sessions SET note = :note WHERE id = :sessionId")
    suspend fun updateSessionNote(sessionId: Long, note: String?): Int

    // --- Skills (Time-Based) ---
    @Query("SELECT * FROM skills ORDER BY name ASC")
    fun getAllSkills(): Flow<List<SkillEntity>>

    @Query("SELECT * FROM skills WHERE id = :id LIMIT 1")
    suspend fun getSkillById(id: Int): SkillEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSkill(skill: SkillEntity): Long

    @Update
    suspend fun updateSkill(skill: SkillEntity)

    @Delete
    suspend fun deleteSkill(skill: SkillEntity)

    // --- Daily Quests ---
    @Query("SELECT * FROM daily_quests ORDER BY scheduledDate DESC, isCompleted ASC, priority DESC, createdAt ASC")
    fun getAllDailyQuests(): Flow<List<DailyQuestEntity>>

    @Query("SELECT * FROM daily_quests WHERE id = :id LIMIT 1")
    suspend fun getDailyQuestById(id: Int): DailyQuestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDailyQuest(quest: DailyQuestEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDailyQuestIfAbsent(quest: DailyQuestEntity): Long

    @Update
    suspend fun updateDailyQuest(quest: DailyQuestEntity)

    @Delete
    suspend fun deleteDailyQuest(quest: DailyQuestEntity)

    // --- Recurring quests ---
    @Query("SELECT * FROM recurring_quests ORDER BY isActive DESC, createdAt ASC")
    fun getAllRecurringQuests(): Flow<List<RecurringQuestEntity>>

    @Query("SELECT * FROM recurring_quests WHERE isActive = 1 ORDER BY createdAt ASC")
    suspend fun getActiveRecurringQuests(): List<RecurringQuestEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecurringQuest(quest: RecurringQuestEntity): Long

    @Update
    suspend fun updateRecurringQuest(quest: RecurringQuestEntity)

    @Delete
    suspend fun deleteRecurringQuest(quest: RecurringQuestEntity)
}
