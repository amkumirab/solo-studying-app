package com.amkumirab.solostudying.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.amkumirab.solostudying.data.dao.SoloStudyingDao
import com.amkumirab.solostudying.data.entity.*

@Database(
    entities = [
        BossEntity::class,
        BossStepEntity::class,
        UserProfileEntity::class,
        RewardItemEntity::class,
        RewardBalanceEntity::class,
        StudySessionEntity::class,
        SkillEntity::class,
        DungeonEntity::class,
        BossSkillEntity::class,
        DailyQuestEntity::class,
        RecurringQuestEntity::class,
        PendingBackupSettingsEntity::class,
    ],
    version = 16,
    exportSchema = true
)
abstract class SoloStudyingDatabase : RoomDatabase() {
    abstract fun soloStudyingDao(): SoloStudyingDao

    companion object {
        @Volatile
        private var INSTANCE: SoloStudyingDatabase? = null

        internal fun builderWithMigrations(
            context: Context,
            name: String,
        ): Builder<SoloStudyingDatabase> =
            Room.databaseBuilder(context.applicationContext, SoloStudyingDatabase::class.java, name)
                .addMigrations(
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_10_11,
                    MIGRATION_11_12,
                    MIGRATION_12_13,
                    MIGRATION_13_14,
                    MIGRATION_14_15,
                    MIGRATION_15_16,
                )

        fun getDatabase(context: Context): SoloStudyingDatabase {
            return INSTANCE ?: synchronized(this) {
                val builder = builderWithMigrations(context, "solo_studying_database")

                // Only use fallbackToDestructiveMigration in development mode to safeguard production users
                if (isDevelopmentMode(context)) {
                    builder.fallbackToDestructiveMigration(dropAllTables = false)
                }

                val instance = builder.build()
                INSTANCE = instance
                instance
            }
        }

        private fun isDevelopmentMode(context: Context): Boolean {
            return try {
                0 != (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)
            } catch (e: Exception) {
                true
            }
        }

        /**
         * Migration strategy for release versions from version 4 to 5.
         */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Create dungeons table
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `dungeons` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`description` TEXT NOT NULL, " +
                        "`status` TEXT NOT NULL DEFAULT 'Locked', " +
                        "`unlockedTitle` TEXT NOT NULL DEFAULT 'Novice Scholar'" +
                        ")"
                )

                // Create boss_skills cross reference relationship table
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `boss_skills` (" +
                        "`bossId` INTEGER NOT NULL, " +
                        "`skillId` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`bossId`, `skillId`)" +
                        ")"
                )

                // Alter user_profile to add onboarding configuration columns if not exists
                try {
                    db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `hunterClass` TEXT NOT NULL DEFAULT 'Shadow Monarch'")
                    db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `mainGoal` TEXT NOT NULL DEFAULT 'Academic Mastery'")
                    db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `learningPath` TEXT NOT NULL DEFAULT 'Sage Path'")
                } catch (ignored: Exception) {
                    // Columns might already be created by Room in dev builds
                }
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `hasCompletedTutorial` INTEGER NOT NULL DEFAULT 0")
                } catch (ignored: Exception) {
                    // Column might already exist in some dev setups
                }
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `daily_quests` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`durationMinutes` INTEGER NOT NULL, " +
                        "`skillId` INTEGER, " +
                        "`scheduledDate` TEXT NOT NULL, " +
                        "`priority` INTEGER NOT NULL, " +
                        "`isCompleted` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`completedAt` INTEGER" +
                        ")",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_daily_quests_scheduledDate` " +
                        "ON `daily_quests` (`scheduledDate`)",
                )
            }
        }

        internal val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `study_sessions` ADD COLUMN `note` TEXT")
            }
        }

        internal val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `bosses` ADD COLUMN `deadlineDate` TEXT")
            }
        }

        internal val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `boss_steps` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`bossId` INTEGER NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`estimatedMinutes` INTEGER NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, " +
                        "`isCompleted` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`completedAt` INTEGER, " +
                        "FOREIGN KEY(`bossId`) REFERENCES `bosses`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_boss_steps_bossId` " +
                        "ON `boss_steps` (`bossId`)",
                )
            }
        }

        internal val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `dungeons` ADD COLUMN `targetMinutes` INTEGER")
                db.execSQL("ALTER TABLE `dungeons` ADD COLUMN `planStartDate` TEXT")
                db.execSQL("ALTER TABLE `dungeons` ADD COLUMN `planDeadlineDate` TEXT")
                db.execSQL("ALTER TABLE `dungeons` ADD COLUMN `studyWeekdaysMask` INTEGER NOT NULL DEFAULT 127")
            }
        }

        internal val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bosses ADD COLUMN archivedAtMillis INTEGER")
                db.execSQL("ALTER TABLE bosses ADD COLUMN secondGateOfId INTEGER")
                db.execSQL("CREATE UNIQUE INDEX index_bosses_secondGateOfId ON bosses(secondGateOfId)")
            }
        }

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX `index_study_sessions_timestamp` ON `study_sessions` (`timestamp` DESC)",
                )
            }
        }

        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bosses ADD COLUMN dungeonId INTEGER REFERENCES dungeons(id) ON DELETE SET NULL")
                db.execSQL("""
                    UPDATE bosses SET dungeonId = (
                        SELECT CASE WHEN COUNT(*) = 1 THEN MIN(dungeons.id) END
                        FROM dungeons WHERE dungeons.name = bosses.dungeonName
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX index_bosses_dungeonId ON bosses(dungeonId)")
                db.execSQL("CREATE INDEX index_study_sessions_bossId ON study_sessions(bossId)")
            }
        }

        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE pending_backup_settings (id INTEGER NOT NULL PRIMARY KEY, payload TEXT NOT NULL)")
            }
        }

        internal val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `daily_quests` ADD COLUMN `recurringQuestId` INTEGER")
                db.execSQL(
                    "ALTER TABLE `daily_quests` ADD COLUMN `isSkipped` INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_daily_quests_recurringQuestId_scheduledDate` " +
                        "ON `daily_quests` (`recurringQuestId`, `scheduledDate`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recurring_quests` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`durationMinutes` INTEGER NOT NULL, " +
                        "`skillId` INTEGER, " +
                        "`priority` INTEGER NOT NULL, " +
                        "`weekdaysMask` INTEGER NOT NULL, " +
                        "`isActive` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)",
                )
            }
        }
    }
}
