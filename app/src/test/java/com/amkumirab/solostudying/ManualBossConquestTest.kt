package com.amkumirab.solostudying

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.data.entity.BossEntity
import com.amkumirab.solostudying.data.entity.SkillEntity
import com.amkumirab.solostudying.data.entity.StudySessionEntity
import com.amkumirab.solostudying.data.entity.UserProfileEntity
import com.amkumirab.solostudying.data.repository.SoloStudyingRepository
import com.amkumirab.solostudying.domain.session.SessionEndState
import com.amkumirab.solostudying.focus.FocusSessionStore
import com.amkumirab.solostudying.ui.viewmodel.BattleViewModel
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ManualBossConquestTest {
    private lateinit var context: Context
    private lateinit var database: SoloStudyingDatabase
    private lateinit var repository: SoloStudyingRepository
    private val models = mutableListOf<BattleViewModel>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteSharedPreferences(FocusSessionStore.PREFERENCES_NAME)
        database = Room.inMemoryDatabaseBuilder(context, SoloStudyingDatabase::class.java).build()
        repository = SoloStudyingRepository(database)
    }

    @After
    fun tearDown() {
        models.forEach { it.viewModelScope.cancel() }
        database.close()
        context.deleteSharedPreferences(FocusSessionStore.PREFERENCES_NAME)
    }

    @Test
    fun `manual conquest after ninety minutes credits only the remaining thirty minutes`() = runBlocking {
        val boss = insertBoss(spent = 5_400L)
        val previousSession = recordPreviousStudy(boss, 5_400L)
        val skill = SkillEntity(id = 1, name = "Algorithms", targetMinutes = 180, spentSeconds = 5_400L)
        repository.insertSkill(skill)
        val model = model()
        model.selectedSkillToTrain = skill

        model.conquerRealBossManual(boss)

        val summary = await { model.sessionSummary }
        val profile = requireNotNull(repository.getProfileSync())
        val history = repository.allSessions.first()
        val completion = history.single { it.id.toLong() == summary.sessionId }
        assertEquals(7_200L, profile.totalStudyTimeSeconds)
        assertEquals(1_800L, completion.durationSeconds)
        assertEquals(1_800L, summary.durationSeconds)
        assertEquals(previousSession, history.single { it.id == previousSession.id })
        assertEquals(7_200L, history.sumOf { it.durationSeconds })
        assertEquals(7_200L, weeklyStudySeconds())
        assertEquals(7_200L, repository.getBossById(boss.id)?.timeSpentSeconds)
        assertTrue(requireNotNull(repository.getBossById(boss.id)).isCompleted)
        assertEquals(2, profile.totalSessionCount)
        assertEquals(1, profile.totalBossesDefeated)
        assertEquals(112, profile.totalXpEarned)
        assertEquals(60, completion.goldEarned)
        assertEquals(160, profile.gold)
        assertEquals(skill, repository.getSkillById(skill.id))
    }

    @Test
    fun `manual conquest of an untouched goal credits its target once despite a repeat request`() = runBlocking {
        val boss = insertBoss()
        val model = model()
        model.conquerRealBossManual(boss)
        val original = await { model.sessionSummary }
        val profile = repository.getProfileSync()
        val request = requestsAfter(model) { model.conquerRealBossManual(boss) }
        await { true.takeIf { request.none(Job::isActive) } }

        assertEquals(7_200L, repository.allSessions.first().single().durationSeconds)
        assertEquals(7_200L, profile?.totalStudyTimeSeconds)
        assertEquals(1, profile?.totalBossesDefeated)
        assertEquals(profile, repository.getProfileSync())
        assertEquals(original, model.sessionSummary)
    }

    @Test
    fun `a fully studied deliverable records completion and rewards without adding time`() = runBlocking {
        val boss = insertBoss(spent = 7_200L)
        recordPreviousStudy(boss, 7_200L)
        val model = model()
        model.conquerRealBossManual(boss)
        assertEquals(0L, await { model.sessionSummary }.durationSeconds)

        val profile = requireNotNull(repository.getProfileSync())
        val history = repository.allSessions.first()
        val completed = history.single { it.wasCompleted }
        assertEquals(2, history.size)
        assertEquals(0L, completed.durationSeconds)
        assertEquals(112, completed.xpEarned)
        assertEquals(60, completed.goldEarned)
        assertEquals(1, profile.totalBossesDefeated)
        assertEquals(7_200L, profile.totalStudyTimeSeconds)
        assertEquals(7_200L, weeklyStudySeconds())
    }

    @Test
    fun `manual conquest does not erase study beyond the deliverable target`() = runBlocking {
        val boss = insertBoss(spent = 9_000L)
        val original = recordPreviousStudy(boss, 9_000L)
        val model = model()
        model.conquerRealBossManual(boss)
        val summary = await { model.sessionSummary }

        assertEquals(0L, summary.durationSeconds)
        assertEquals(9_000L, repository.getBossById(boss.id)?.timeSpentSeconds)
        assertEquals(9_000L, summary.bossProgress?.afterSeconds)
        assertEquals(9_000L, repository.getProfileSync()?.totalStudyTimeSeconds)
        assertEquals(original, repository.allSessions.first().single { !it.wasCompleted })
    }

    @Test
    fun `active timer checkpoints do not reduce manual credit for time not yet logged`() = runBlocking {
        val boss = insertBoss(spent = 5_400L)
        recordPreviousStudy(boss, 5_400L)
        val model = model()
        model.selectAndStartBattle(boss)
        await { true.takeIf { model.isBattleActive } }
        model.simulateStudySeconds(600)
        await { true.takeIf { repository.getBossById(boss.id)?.timeSpentSeconds == 6_000L } }

        model.conquerRealBossManual(boss)
        assertEquals(1_800L, await { model.sessionSummary }.durationSeconds)
        assertEquals(7_200L, repository.getProfileSync()?.totalStudyTimeSeconds)
        assertFalse(model.isBattleActive)
    }

    @Test
    fun `two queued manual conquests create one record and grant one reward`() = runBlocking {
        val boss = insertBoss()
        val first = model()
        val second = model()
        val locked = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val blocker = launch {
            repository.runInTransaction {
                locked.complete(Unit)
                release.await()
            }
        }
        val requests = try {
            withTimeout(5_000) { locked.await() }
            requestsAfter(first, second) {
                first.conquerRealBossManual(boss)
                second.conquerRealBossManual(boss)
            }
        } finally {
            release.complete(Unit)
        }
        blocker.join()
        await { true.takeIf { requests.none(Job::isActive) } }

        assertEquals(2, requests.size)
        assertEquals(1, listOf(first.sessionSummary, second.sessionSummary).count { it != null })
        val completion = repository.allSessions.first().single()
        val profile = requireNotNull(repository.getProfileSync())
        assertEquals(7_200L, completion.durationSeconds)
        assertEquals(7_200L, profile.totalStudyTimeSeconds)
        assertEquals(1, profile.totalSessionCount)
        assertEquals(1, profile.totalBossesDefeated)
        assertEquals(112, profile.totalXpEarned)
        assertEquals(160, profile.gold)
    }

    @Test
    fun `a stale timer cannot reopen a manually conquered goal or award another completion`() = runBlocking {
        val boss = insertBoss(minutes = 1)
        val timer = model()
        val manual = model()
        timer.selectAndStartBattle(boss)
        await { true.takeIf { timer.isBattleActive } }
        manual.conquerRealBossManual(boss)
        await { manual.sessionSummary }
        val profile = repository.getProfileSync()
        timer.simulateStudySeconds(10)
        await { true.takeIf { timer.battleTimeSpentSeconds == 10L } }

        timer.simulateStudySeconds(50)
        await { true.takeIf { !timer.isBattleActive } }

        assertNull(timer.sessionSummary)
        assertEquals(60L, repository.allSessions.first().single().durationSeconds)
        assertEquals(profile, repository.getProfileSync())
        assertTrue(requireNotNull(repository.getBossById(boss.id)).isCompleted)
    }

    @Test
    fun `normal boss timer and free study still log time rewards and skill progress`() = runBlocking {
        val boss = insertBoss(minutes = 1, deliverable = false)
        val skill = SkillEntity(id = 1, name = "Algorithms", targetMinutes = 2)
        repository.insertSkill(skill)
        val model = model()
        model.selectedSkillToTrain = skill
        model.selectAndStartBattle(boss)
        await { true.takeIf { model.isBattleActive } }
        model.simulateStudySeconds(60)
        assertEquals(SessionEndState.Completed, await { model.sessionSummary }.endState)
        await { true.takeIf { !model.isBattleActive } }
        assertEquals(60L, repository.getSkillById(skill.id)?.spentSeconds)
        assertTrue(requireNotNull(repository.getBossById(boss.id)).isCompleted)

        model.dismissSessionSummary()
        model.selectedSkillToTrain = repository.getSkillById(skill.id)
        model.selectAndStartFreeStudy(1)
        await { true.takeIf { model.isBattleActive } }
        model.simulateStudySeconds(60)
        val free = await { model.sessionSummary }
        assertEquals(60L, free.durationSeconds)
        val history = repository.allSessions.first()
        assertEquals(75, history.single { !it.isFreeStudy }.xpEarned)
        assertEquals(1, history.single { it.isFreeStudy }.xpEarned)
        val profile = requireNotNull(repository.getProfileSync())
        assertEquals(120L, profile.totalStudyTimeSeconds)
        assertEquals(60L, profile.totalFreeStudySeconds)
        assertEquals(1, profile.totalBossesDefeated)
        assertTrue(requireNotNull(repository.getSkillById(skill.id)).isUnlocked)
    }

    private suspend fun insertBoss(spent: Long = 0L, minutes: Int = 120, deliverable: Boolean = true): BossEntity {
        val boss = BossEntity(name = "Algorithms", requiredMinutes = minutes, difficulty = "Easy",
            timeSpentSeconds = spent, isRealBoss = deliverable)
        return boss.copy(id = repository.insertBoss(boss).toInt())
    }

    private suspend fun recordPreviousStudy(boss: BossEntity, seconds: Long): StudySessionEntity {
        repository.insertOrUpdateProfile(UserProfileEntity(totalStudyTimeSeconds = seconds, totalSessionCount = 1))
        val session = StudySessionEntity(bossId = boss.id, bossName = boss.name, durationSeconds = seconds,
            xpEarned = 0, goldEarned = 0, wasCompleted = false)
        return session.copy(id = repository.insertSession(session).toInt())
    }

    private suspend fun weeklyStudySeconds(): Long {
        val zone = ZoneId.systemDefault()
        return repository.weeklyStudyReport(null, LocalDate.now(zone), zone).first().studySeconds
    }

    private fun model() = BattleViewModel(repository, context, clock = { 10_000_000L }).also(models::add)

    private fun requestsAfter(vararg models: BattleViewModel, action: () -> Unit): List<Job> {
        fun jobs() = models.flatMap { requireNotNull(it.viewModelScope.coroutineContext[Job]).children.toList() }
        val existing = jobs().toSet()
        action()
        ShadowLooper.idleMainLooper()
        return jobs().filterNot { it in existing }
    }

    private suspend fun <T : Any> await(block: suspend () -> T?): T = withTimeout(5_000) {
        var result = block()
        while (result == null) {
            ShadowLooper.idleMainLooper()
            delay(10)
            result = block()
        }
        result
    }
}
