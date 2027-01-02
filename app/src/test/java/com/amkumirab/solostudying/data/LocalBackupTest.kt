package com.amkumirab.solostudying.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.backup.BackupService
import com.amkumirab.solostudying.backup.BackupPreferences
import com.amkumirab.solostudying.backup.BackupPreview
import com.amkumirab.solostudying.backup.MAX_BACKUP_BYTES
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.data.entity.*
import com.amkumirab.solostudying.domain.planner.PlannerSubject
import com.amkumirab.solostudying.focus.FocusSessionSnapshot
import com.amkumirab.solostudying.focus.FocusSessionStore
import com.amkumirab.solostudying.planner.StudyPlannerStore
import com.amkumirab.solostudying.planner.encodePlannerSubjects
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalBackupTest {
    private lateinit var context: Context
    private lateinit var database: SoloStudyingDatabase
    private lateinit var service: BackupService
    private lateinit var recovery: File

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        recovery = File.createTempFile("study-recovery-", ".json", context.cacheDir)
        assertTrue(recovery.delete())
        service = BackupService(context, database, recovery)
    }

    @After fun tearDown() {
        database.close()
        recovery.delete()
    }

    @Test fun `restore replaces the data once and keeps a copy of the previous state`() = runBlocking {
        val dao = database.soloStudyingDao()
        val sound = context.getSharedPreferences("solo_studying_sound_settings", Context.MODE_PRIVATE)
        val session = StudySessionEntity(
            id = 4, bossId = null, bossName = "Physics", durationSeconds = 600L, xpEarned = 9,
            goldEarned = 5, timestamp = 1_750_000_000_000, wasCompleted = true, note = "Review induction",
        )
        dao.insertOrUpdateProfile(UserProfileEntity(xp = 31, gold = 87))
        dao.insertSession(session)
        sound.edit().putBoolean("sound_enabled", false).commit()
        val file = ByteArrayOutputStream().also { service.exportTo(it) }.toByteArray()
        dao.insertOrUpdateProfile(UserProfileEntity(xp = 50, gold = 120))
        dao.insertSession(session.copy(id = 9, note = "Newer entry"))
        sound.edit().putBoolean("sound_enabled", true).commit()

        val preview = service.preview(file.inputStream())
        assertEquals(1, preview.summary.sessionCount)
        service.restore(preview)
        val previous = service.previewRecovery()
        assertEquals(2, previous.summary.sessionCount)
        service.restore(previous)
        assertEquals(50, dao.getProfileSync()?.xp)
        assertEquals(2, dao.getAllSessions().first().size)
        assertTrue(sound.getBoolean("sound_enabled", false))

        service.restore(preview)
        service.restore(preview)
        assertEquals(listOf(session), dao.getAllSessions().first())
        assertEquals(31, dao.getProfileSync()?.xp)
        assertEquals(87, dao.getProfileSync()?.gold)
        assertFalse(sound.getBoolean("sound_enabled", true))
        assertTrue(recovery.isFile)
    }

    @Test fun `version one profiles still restore without inventing protection`() = runBlocking {
        val dao = database.soloStudyingDao()
        val original = UserProfileEntity(gold = 340, currentStreak = 4, lastStudyDate = "2026-03-28")
        dao.insertOrUpdateProfile(original)
        val archive = JSONObject(ByteArrayOutputStream().also { service.exportTo(it) }.toString("UTF-8"))
        assertEquals(2, archive.getInt("version"))
        archive.put("version", 1)
        val row = archive.getJSONObject("tables").getJSONArray("user_profile").getJSONArray(0)
        val names = database.openHelper.readableDatabase.query("SELECT * FROM user_profile").use {
            it.columnNames.sorted()
        }
        for (index in names.indices.reversed()) {
            if (names[index] in setOf("lastProtectedDate", "streakFreezePurchasedOn")) row.remove(index)
        }
        dao.insertOrUpdateProfile(UserProfileEntity())
        service.restore(service.preview(archive.toString().byteInputStream()))
        assertEquals(original, dao.getProfileSync())
    }

    @Test fun `a stored freeze survives restore but an invalid date cannot grant protection`() = runBlocking {
        val dao = database.soloStudyingDao()
        val profile = UserProfileEntity(
            gold = 34, streakFreezePurchasedOn = "2026-03-28", lastProtectedDate = "2026-03-18",
        )
        dao.insertOrUpdateProfile(profile)
        val bytes = ByteArrayOutputStream().also { service.exportTo(it) }.toByteArray()
        dao.insertOrUpdateProfile(UserProfileEntity())
        val invalid = bytes.decodeToString().replace("2026-03-28", "2026-02-30")
        assertTrue(runCatching { service.preview(invalid.byteInputStream()) }.isFailure)
        assertEquals(UserProfileEntity(), dao.getProfileSync())
        service.restore(service.preview(bytes.inputStream()))
        assertEquals(profile, dao.getProfileSync())
    }

    @Test fun `invalid versions and duplicate IDs cannot change live data`() = runBlocking {
        val dao = database.soloStudyingDao()
        val original = UserProfileEntity(xp = 235)
        dao.insertOrUpdateProfile(original)
        val bytes = ByteArrayOutputStream().also { service.exportTo(it) }.toByteArray()
        val badVersion = JSONObject(bytes.decodeToString()).put("version", 999).toString().byteInputStream()
        assertTrue(runCatching { service.preview(badVersion) }.isFailure)

        val duplicate = JSONObject(bytes.decodeToString())
        val profiles = duplicate.getJSONObject("tables").getJSONArray("user_profile")
        profiles.put(profiles.getJSONArray(0))
        assertTrue(runCatching { service.preview(duplicate.toString().byteInputStream()) }.isFailure)
        assertTrue(runCatching { service.preview(bytes.copyOf(bytes.size / 2).inputStream()) }.isFailure)
        assertTrue(runCatching { service.preview(ByteArray(MAX_BACKUP_BYTES + 1).inputStream()) }.isFailure)
        assertEquals(original, dao.getProfileSync())
        assertFalse(recovery.isFile)
    }

    @Test fun `settings marker can be completed on restart without reapplying records`() = runBlocking {
        val sound = context.getSharedPreferences("solo_studying_sound_settings", Context.MODE_PRIVATE)
        val preferenceBackup = BackupPreferences(context)
        sound.edit().putBoolean("sound_enabled", false).commit()
        val restorePayload = preferenceBackup.encode(preferenceBackup.snapshot())
        sound.edit().putBoolean("sound_enabled", true).commit()
        val db = database.openHelper.writableDatabase
        db.execSQL("INSERT INTO pending_backup_settings (id, payload) VALUES (1, ?)", arrayOf(restorePayload))
        database.soloStudyingDao().insertOrUpdateProfile(UserProfileEntity(xp = 220))

        service.finishPendingSettings()
        assertFalse(sound.getBoolean("sound_enabled", true))
        assertEquals(220, database.soloStudyingDao().getProfileSync()?.xp)
        db.query("SELECT COUNT(*) FROM pending_backup_settings").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
    }

    @Test fun `a constraint failure inside replacement rolls back the live database`() = runBlocking {
        val dao = database.soloStudyingDao()
        dao.insertOrUpdateProfile(UserProfileEntity(xp = 10))
        val bytes = ByteArrayOutputStream().also { service.exportTo(it) }.toByteArray()
        val preview = service.preview(bytes.inputStream())
        val original = UserProfileEntity(xp = 220, gold = 140)
        dao.insertOrUpdateProfile(original)
        val originalSession = StudySessionEntity(
            id = 11, bossId = null, bossName = null, durationSeconds = 600L, xpEarned = 5, goldEarned = 3,
            timestamp = 1_750_000_000_000, wasCompleted = true, note = "Existing notes remain",
        )
        dao.insertSession(originalSession)
        val invalid = JSONObject(bytes.decodeToString())
        val profiles = invalid.getJSONObject("tables").getJSONArray("user_profile")
        profiles.put(profiles.getJSONArray(0))

        assertTrue(runCatching {
            service.restore(BackupPreview(preview.summary, invalid.toString().encodeToByteArray()))
        }.isFailure)
        assertEquals(original, dao.getProfileSync())
        assertEquals(listOf(originalSession), dao.getAllSessions().first())
    }

    @Test fun `database relationships and planner survive restore into a different database`() = runBlocking {
        val dao = database.soloStudyingDao()
        val dungeon = DungeonEntity(id = 3, name = "Physics", description = "Semester one")
        val goal = BossEntity(id = 5, name = "Fields", difficulty = "Medium", requiredMinutes = 90, dungeonId = dungeon.id)
        val step = BossStepEntity(id = 7, bossId = goal.id, title = "Induction", estimatedMinutes = 35, sortOrder = 0)
        val skill = SkillEntity(id = 11, name = "Physics", targetMinutes = 300)
        val repeat = RecurringQuestEntity(id = 13, title = "Problem set", durationMinutes = 20, skillId = skill.id, weekdaysMask = 31)
        val quest = DailyQuestEntity(id = 17, title = repeat.title, durationMinutes = 20, skillId = skill.id,
            scheduledDate = "2026-12-04", recurringQuestId = repeat.id)
        val reward = RewardItemEntity(id = 19, name = "Coffee", description = "", cost = 10, rewardType = "One-Time")
        val balance = RewardBalanceEntity(rewardName = reward.name, purchaseCount = 2)
        val subjects = listOf(PlannerSubject(goal.id, goal.name, 5))
        dao.insertDungeon(dungeon)
        dao.insertBoss(goal)
        dao.insertBossStep(step)
        dao.insertSkill(skill)
        dao.insertBossSkill(BossSkillEntity(goal.id, skill.id))
        dao.insertRecurringQuest(repeat)
        dao.insertDailyQuest(quest)
        dao.insertReward(reward)
        dao.insertOrUpdateBalance(balance)
        val planner = context.getSharedPreferences(StudyPlannerStore.PREFERENCES_NAME, Context.MODE_PRIVATE)
        planner.edit().putString("subjects", encodePlannerSubjects(subjects)).commit()
        val bytes = ByteArrayOutputStream().also { service.exportTo(it) }.toByteArray()
        planner.edit().remove("subjects").commit()

        val target = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        try {
            val importer = BackupService(context, target, recovery)
            importer.restore(importer.preview(bytes.inputStream()))
            val restored = target.soloStudyingDao()
            assertEquals(listOf(dungeon), restored.getAllDungeons().first())
            assertEquals(goal, restored.getBossById(goal.id))
            assertEquals(listOf(step), restored.getAllBossSteps().first())
            assertEquals(listOf(skill), restored.getSkillsForBoss(goal.id).first())
            assertEquals(listOf(repeat), restored.getAllRecurringQuests().first())
            assertEquals(listOf(quest), restored.getAllDailyQuests().first())
            assertEquals(listOf(reward), restored.getAllRewards().first())
            assertEquals(listOf(balance), restored.getAllBalances().first())
            assertEquals(subjects, StudyPlannerStore(context).readData().subjects)
        } finally {
            target.close()
        }
    }

    @Test fun `an active focus session prevents replacement and is not included in export`() = runBlocking {
        val focus = FocusSessionStore(context)
        val timer = FocusSessionSnapshot(
            isActive = true, isFreeStudy = true, isPaused = true, timeLeftSeconds = 600L,
            timeSpentSeconds = 60L, initialBossTimeSpentSeconds = 0L,
            lastTickTimeMillis = 1_750_000_000_000L, bossId = null, skillId = null,
        )
        focus.write(timer)
        try {
            val bytes = ByteArrayOutputStream().also { service.exportTo(it) }.toByteArray()
            val snapshot = JSONObject(bytes.decodeToString())
            assertFalse(snapshot.getJSONObject("settings").has(FocusSessionStore.PREFERENCES_NAME))
            val preview = service.preview(bytes.inputStream())
            assertTrue(runCatching { service.restore(preview) }.isFailure)
            assertEquals(timer, focus.read())
            assertFalse(recovery.isFile)
        } finally {
            focus.clear()
        }
    }
}
