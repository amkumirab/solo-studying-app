package com.amkumirab.solostudying.data

import android.content.Context
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.data.dao.SESSION_RANGE_QUERY
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.data.entity.StudySessionEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SessionTimestampMigrationTest {
    @Test
    fun `v13 upgrade keeps sessions and uses index`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val filename = "session-v13.db"
        context.deleteDatabase(filename)
        val samples = listOf(
            session(30, 999L),
            session(31, 1_000L),
            session(32, 2_000L).copy(note = "Review page four."),
            session(33, 2_000L).copy(bossId = null, bossName = null, isFreeStudy = true),
            session(34, 3_000L),
        )
        try {
            val fixture = createFixture(context, filename, 13)
            try {
                val oldDb = fixture.writableDatabase
                assertEquals(13, oldDb.version)
                oldDb.execSQL(
                    "INSERT INTO bosses (id, name, difficulty, requiredMinutes, timeSpentSeconds, " +
                        "isCompleted, createdAt, dungeonName, isRealBoss) " +
                        "VALUES (7, 'Physics', 'Medium', 90, 1800, 0, 1000, 'Main Realm', 0)",
                )
                samples.forEach { row ->
                    oldDb.execSQL(
                        "INSERT INTO study_sessions (id, bossId, bossName, durationSeconds, xpEarned, " +
                            "goldEarned, timestamp, wasCompleted, isFreeStudy, note) VALUES (?,?,?,?,?,?,?,?,?,?)",
                        arrayOf<Any?>(
                            row.id, row.bossId, row.bossName, row.durationSeconds, row.xpEarned,
                            row.goldEarned, row.timestamp, row.wasCompleted, row.isFreeStudy, row.note,
                        ),
                    )
                }
                assertTrue(rangeQueryPlan(oldDb).any { it.contains("SCAN") && it.contains("study_sessions") })
            } finally {
                fixture.close()
            }

            val upgraded = SoloStudyingDatabase.builderWithMigrations(context, filename).build()
            try {
                val dao = upgraded.soloStudyingDao()
                val allRows = dao.getAllSessions().first()
                assertEquals(listOf(34, 32, 33, 31, 30), allRows.map { it.id })
                assertEquals(samples, allRows.sortedBy { it.id })
                assertEquals(1_800L, checkNotNull(dao.getBossById(7)).timeSpentSeconds)
                assertEquals(listOf(32, 33, 31), dao.getSessionsBetween(1_000L, 3_000L).first().map { it.id })

                val newDb = upgraded.openHelper.writableDatabase
                assertEquals(17, newDb.version)
                val plan = rangeQueryPlan(newDb)
                assertTrue(plan.toString(), plan.any {
                    it.contains("SEARCH") && it.contains("index_study_sessions_timestamp")
                })
                assertFalse(plan.toString(), plan.any { it.contains("TEMP B-TREE") })

                val newId = dao.insertSession(session(0, 4_000L))
                assertTrue(newId > 34)
            } finally {
                upgraded.close()
            }
        } finally {
            context.deleteDatabase(filename)
        }
    }

    @Test
    fun `v14 migration links only unambiguous dungeon names and keeps progress`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val filename = "dungeon-link-v14.db"
        context.deleteDatabase(filename)
        try {
            createFixture(context, filename, 14).use { fixture ->
                val old = fixture.writableDatabase
                old.execSQL("INSERT INTO dungeons (id,name,description,status,unlockedTitle) VALUES " +
                    "(1,'Physics','','Unlocked',''),(2,'Duplicate','','Unlocked',''),(3,'Duplicate','','Unlocked','')")
                old.execSQL("INSERT INTO bosses (id,name,difficulty,requiredMinutes,timeSpentSeconds," +
                    "isCompleted,createdAt,dungeonName,isRealBoss) VALUES " +
                    "(7,'Old goal','Medium',90,1800,0,1000,'Physics',0)," +
                    "(8,'Ambiguous','Medium',90,60,0,1000,'Duplicate',0)," +
                    "(9,'Missing','Medium',90,60,0,1000,'Legacy',0)")
                old.execSQL("INSERT INTO study_sessions (id,bossId,bossName,durationSeconds,xpEarned,goldEarned," +
                    "timestamp,wasCompleted,isFreeStudy,note) VALUES (9,7,'Old goal',120,5,3,2000,1,0,'Keep this')")
            }
            val upgraded = SoloStudyingDatabase.builderWithMigrations(context, filename).build()
            try {
                val dao = upgraded.soloStudyingDao()
                assertEquals(1, dao.getBossById(7)?.dungeonId)
                assertEquals(null, dao.getBossById(8)?.dungeonId)
                assertEquals(null, dao.getBossById(9)?.dungeonId)
                assertEquals("Legacy", dao.getBossById(9)?.dungeonName)
                assertEquals(1800L, dao.getBossById(7)?.timeSpentSeconds)
                assertEquals("Keep this", dao.getAllSessions().first().single().note)
                dao.deleteDungeon(dao.getAllDungeons().first().first())
                assertEquals(null, dao.getBossById(7)?.dungeonId)
                assertEquals("Physics", dao.getBossById(7)?.dungeonName)
            } finally {
                upgraded.close()
            }
        } finally {
            context.deleteDatabase(filename)
        }
    }

    @Test
    fun `v16 profiles keep their progress and start without a freeze`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val filename = "streak-v16.db"
        context.deleteDatabase(filename)
        try {
            createFixture(context, filename, 16).use { fixture ->
                fixture.writableDatabase.execSQL(
                    "INSERT INTO user_profile VALUES (1,'River',1,1,6,43,207,4,8,'2026-03-28'," +
                        "13500,11,2,340,512,300,0,'Mon',45,'Medium','45,0,0,0,0,0,0',0,1,'Mage','Exams','Sage')",
                )
            }
            val upgraded = SoloStudyingDatabase.builderWithMigrations(context, filename).build()
            try {
                val profile = checkNotNull(upgraded.soloStudyingDao().getProfileSync())
                assertEquals(207, profile.gold)
                assertEquals(4, profile.currentStreak)
                assertEquals("2026-03-28", profile.lastStudyDate)
                assertEquals(13_500L, profile.totalStudyTimeSeconds)
                val db = upgraded.openHelper.readableDatabase
                assertEquals(17, db.version)
                db.query("SELECT streakFreezePurchasedOn, lastProtectedDate FROM user_profile").use {
                    assertTrue(it.moveToFirst() && it.isNull(0) && it.isNull(1))
                }
            } finally {
                upgraded.close()
            }
        } finally {
            context.deleteDatabase(filename)
        }
    }

    private fun createFixture(context: Context, filename: String, version: Int): SupportSQLiteOpenHelper {
        val callback = object : SupportSQLiteOpenHelper.Callback(version) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.createReleasedTables(version)
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
                error("The fixture must open at its original version")
        }
        return FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context).name(filename).callback(callback).build(),
        )
    }

    private fun rangeQueryPlan(db: SupportSQLiteDatabase): List<String> =
        db.query(SimpleSQLiteQuery("EXPLAIN QUERY PLAN $SESSION_RANGE_QUERY", arrayOf(1_000L, 3_000L)))
            .use { cursor ->
                val detail = cursor.getColumnIndexOrThrow("detail")
                buildList { while (cursor.moveToNext()) add(cursor.getString(detail)) }
            }

    private fun session(id: Int, time: Long) = StudySessionEntity(
        id = id, bossId = 7, bossName = "Physics", durationSeconds = 600, xpEarned = 10,
        goldEarned = 5, timestamp = time, wasCompleted = true,
    )
}
