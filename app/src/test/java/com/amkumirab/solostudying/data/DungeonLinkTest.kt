package com.amkumirab.solostudying.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.data.entity.BossEntity
import com.amkumirab.solostudying.data.entity.DungeonEntity
import com.amkumirab.solostudying.data.repository.SoloStudyingRepository
import com.amkumirab.solostudying.domain.dungeon.DungeonStudyPlanInput
import com.amkumirab.solostudying.domain.dungeon.calculateDungeonStudyPlan
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DungeonLinkTest {
    private val today = LocalDate.of(2026, 12, 4)
    private val plan = DungeonStudyPlanInput("Operating Systems", 6_000, today.plusMonths(2), 127)

    @Test fun `renaming a dungeon keeps progress and second gate membership`() = runBlocking {
        withRepository { repository, database ->
            repository.saveDungeonStudyPlan(plan, today)
            val original = repository.allDungeons.first().single()
            val goal = repository.insertBoss(BossEntity(
                name = "Processes", difficulty = "Medium", requiredMinutes = 60,
                dungeonName = original.name, timeSpentSeconds = 3_600, isCompleted = true,
            )).toInt()
            val renamed = original.copy(name = "Semester five")
            database.soloStudyingDao().updateDungeon(renamed)
            assertTrue(repository.openSecondGate(goal, 20))
            val linked = repository.allBosses.first()
            assertEquals(listOf(original.id, original.id), linked.map { it.dungeonId })
            assertEquals(setOf(renamed.name), linked.map { it.dungeonName }.toSet())
            assertEquals(3_600L, calculateDungeonStudyPlan(renamed, linked, today)?.completedSeconds)
        }
    }

    @Test fun `an explicitly selected dungeon disambiguates equal names`() = runBlocking {
        withRepository { repository, _ ->
            val first = DungeonEntity(id = 1, name = plan.dungeonName, description = "First")
            val second = first.copy(id = 2, description = "Second")
            repository.insertDungeon(first)
            repository.insertDungeon(second)
            repository.saveDungeonStudyPlan(plan.copy(dungeonId = second.id), today)
            val saved = repository.allDungeons.first()
            assertNull(saved.first { it.id == first.id }.targetMinutes)
            assertEquals(6_000, saved.first { it.id == second.id }.targetMinutes)
            val ambiguous = repository.insertBoss(BossEntity(
                name = "Legacy", difficulty = "Medium", requiredMinutes = 60, dungeonName = first.name,
            )).toInt()
            assertNull(repository.getBossById(ambiguous)?.dungeonId)
        }
    }

    private suspend fun withRepository(action: suspend (SoloStudyingRepository, SoloStudyingDatabase) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        try {
            action(SoloStudyingRepository(database), database)
        } finally {
            database.close()
        }
    }
}
