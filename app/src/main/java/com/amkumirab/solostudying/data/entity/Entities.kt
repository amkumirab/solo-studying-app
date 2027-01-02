package com.amkumirab.solostudying.data.entity

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "dungeons")
data class DungeonEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val description: String,
    val status: String = "Locked", // "Unlocked", "Locked"
    val unlockedTitle: String = "Novice Scholar",
    val targetMinutes: Int? = null,
    val planStartDate: String? = null,
    val planDeadlineDate: String? = null,
    @ColumnInfo(defaultValue = "127") val studyWeekdaysMask: Int = 127,
)

@Entity(
    tableName = "bosses",
    indices = [Index(value = ["secondGateOfId"], unique = true), Index("dungeonId")],
    foreignKeys = [ForeignKey(
        entity = DungeonEntity::class, parentColumns = ["id"], childColumns = ["dungeonId"],
        onDelete = ForeignKey.SET_NULL,
    )],
)
data class BossEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val difficulty: String, // "Easy", "Medium", "Hard", "Legendary"
    val requiredMinutes: Int,
    val imagePath: String? = null,
    val timeSpentSeconds: Long = 0,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val deadlineDate: String? = null,
    val dungeonName: String = "Main Realm", // Category folder like Semester 5, Java Course, Life Goals
    val isRealBoss: Boolean = false, // Real-life goals requiring manual confirmation
    val archivedAtMillis: Long? = null,
    val secondGateOfId: Int? = null,
    val dungeonId: Int? = null,
)

@Entity(
    tableName = "boss_steps",
    foreignKeys = [
        ForeignKey(
            entity = BossEntity::class,
            parentColumns = ["id"],
            childColumns = ["bossId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["bossId"])],
)
data class BossStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val bossId: Int,
    val title: String,
    val estimatedMinutes: Int,
    val sortOrder: Int,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
)

@Entity(tableName = "boss_skills", primaryKeys = ["bossId", "skillId"])
data class BossSkillEntity(
    val bossId: Int,
    val skillId: Int
)

@Entity(tableName = "skills")
data class SkillEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val targetMinutes: Int,
    val spentSeconds: Long = 0,
    val isUnlocked: Boolean = false,
    val suggestion: String = "Estimated study duration required"
)

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = 1,
    val name: String = "Solo Hero",
    val hasCompletedOnboarding: Boolean = false,
    val hasCompletedTutorial: Boolean = false,
    val level: Int = 1,
    val xp: Int = 0,
    val gold: Int = 100, // Starter resources
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val lastStudyDate: String? = null, // "YYYY-MM-DD" style
    val totalStudyTimeSeconds: Long = 0,
    val totalSessionCount: Int = 0,
    val totalBossesDefeated: Int = 0,
    val totalGoldEarned: Int = 100,
    val totalXpEarned: Int = 0,
    val totalFreeStudySeconds: Long = 0, // In Free Study Mode
    val redDungeonDays: Int = 0, // 0 means clean, expands to 7 days cap representing inactivity pressure
    val scheduleDays: String = "Mon,Wed,Fri", // Default scheduled study days
    val scheduleMinutesPerDay: Int = 45, // Target daily minutes focus
    val scheduleFlexibility: String = "Medium", // "Low", "Medium", "High"
    val scheduleWeekdayMinutes: String = "45,45,45,45,45,45,45", // Targets for Mon, Tue, Wed, Thu, Fri, Sat, Sun
    val isRedDungeonBoostActive: Boolean = false,
    val totalRedDungeonsCleared: Int = 0,
    
    // Onboarding preferences
    val hunterClass: String = "Shadow Monarch", // "Shadow Monarch", "Academic Sage", "Code Crusader", "Creative Mystic"
    val mainGoal: String = "Academic Mastery", // "Conquer Exams", "Learn Coding", "Master a Language", "General Growth"
    val learningPath: String = "Sage Path", // "Theoretical Sage", "Code Crusader", "Polyglot Ranger", "Creative Mystic"
    val streakFreezePurchasedOn: String? = null,
    val lastProtectedDate: String? = null,
) {
    fun getTargetMinutesForCalendarDay(calendarDay: Int): Int {
        val index = when (calendarDay) {
            java.util.Calendar.MONDAY -> 0
            java.util.Calendar.TUESDAY -> 1
            java.util.Calendar.WEDNESDAY -> 2
            java.util.Calendar.THURSDAY -> 3
            java.util.Calendar.FRIDAY -> 4
            java.util.Calendar.SATURDAY -> 5
            java.util.Calendar.SUNDAY -> 6
            else -> 0
        }
        val list = scheduleWeekdayMinutes.split(",").mapNotNull { it.trim().toIntOrNull() }
        return if (list.size == 7) list[index] else scheduleMinutesPerDay
    }
}

@Entity(tableName = "rewards")
data class RewardItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val description: String,
    val cost: Int,
    val rewardType: String, // "Time-Based", "One-Time"
    val rewardValue: Int = 1, // e.g., 1 hour for Time-Based
    val isCustom: Boolean = true
)

@Entity(tableName = "reward_balances")
data class RewardBalanceEntity(
    @PrimaryKey val rewardName: String, // e.g. "Gaming Time" or "Anime Episode"
    val availableHours: Float = 0f,
    val purchaseCount: Int = 0
)

@Entity(
    tableName = "study_sessions",
    indices = [Index(value = ["timestamp"], orders = [Index.Order.DESC]), Index("bossId")],
)
data class StudySessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val bossId: Int?,
    val bossName: String?,
    val durationSeconds: Long,
    val xpEarned: Int,
    val goldEarned: Int,
    val timestamp: Long = System.currentTimeMillis(),
    val wasCompleted: Boolean,
    val isFreeStudy: Boolean = false, // Indicates if session was spent on Free Study
    val note: String? = null,
)

@Entity(
    tableName = "daily_quests",
    indices = [
        Index(value = ["scheduledDate"]),
        Index(value = ["recurringQuestId", "scheduledDate"], unique = true),
    ],
)
data class DailyQuestEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val durationMinutes: Int,
    val skillId: Int? = null,
    val scheduledDate: String,
    val priority: Int = 1,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val recurringQuestId: Int? = null,
    @ColumnInfo(defaultValue = "0") val isSkipped: Boolean = false,
)

@Entity(tableName = "recurring_quests")
data class RecurringQuestEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val durationMinutes: Int,
    val skillId: Int? = null,
    val priority: Int = 1,
    val weekdaysMask: Int,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "pending_backup_settings")
internal data class PendingBackupSettingsEntity(@PrimaryKey val id: Int, val payload: String)
