package com.amkumirab.solostudying.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amkumirab.solostudying.data.entity.BossEntity
import com.amkumirab.solostudying.data.entity.BossStepEntity
import com.amkumirab.solostudying.data.entity.DungeonEntity
import com.amkumirab.solostudying.data.entity.UserProfileEntity
import com.amkumirab.solostudying.data.repository.SoloStudyingRepository
import com.amkumirab.solostudying.domain.dungeon.DungeonStudyPlanInput
import com.amkumirab.solostudying.domain.dungeon.DungeonGoalEdit
import com.amkumirab.solostudying.sound.RpgSoundManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DungeonViewModel(
    private val repository: SoloStudyingRepository,
) : ViewModel() {

    val bosses: StateFlow<List<BossEntity>> = repository.allBosses.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )
    val deletedGoals = repository.archivedBosses.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList(),
    )

    val bossSteps: StateFlow<List<BossStepEntity>> = repository.allBossSteps.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val dungeons: StateFlow<List<DungeonEntity>> = repository.allDungeons.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    init {
        // Prepopulate default dungeons if empty
        viewModelScope.launch {
            val list = repository.allDungeons.first()
            if (list.isEmpty()) {
                prepopulateDefaultDungeons()
            }
        }
    }

    private suspend fun prepopulateDefaultDungeons() {
        val defaults = listOf(
            DungeonEntity(name = "Main Realm", description = "Standard daily learning quests.", status = "Unlocked"),
            DungeonEntity(name = "Language Colosseum", description = "Conquer linguistics and foreign tongues.", status = "Unlocked"),
            DungeonEntity(name = "Code Catacombs", description = "Crawl through compiler depths and algorithm dungeons.", status = "Unlocked"),
            DungeonEntity(name = "Academic Citadel", description = "Review major exams, lecture summaries, and grand texts.", status = "Unlocked")
        )
        repository.runInTransaction {
            if (allDungeons.first().isEmpty()) defaults.forEach { insertDungeon(it) }
        }
    }

    fun createBoss(
        name: String,
        difficulty: String,
        durationMinutes: Int,
        imagePath: String?,
        dungeonName: String = "Main Realm",
        isRealBoss: Boolean = false,
        deadlineDate: String? = null,
    ) {
        viewModelScope.launch {
            repository.insertBoss(
                BossEntity(
                    name = name,
                    difficulty = difficulty,
                    requiredMinutes = durationMinutes,
                    imagePath = imagePath,
                    dungeonName = dungeonName,
                    isRealBoss = isRealBoss,
                    deadlineDate = deadlineDate,
                )
            )
        }
    }

    suspend fun archiveGoal(boss: BossEntity): Boolean = repository.deleteBoss(boss)

    suspend fun restoreGoal(id: Int): Boolean = repository.restoreBoss(id)

    suspend fun editGoal(id: Int, input: DungeonGoalEdit): Boolean = repository.editBoss(id, input)

    suspend fun openSecondGate(id: Int, minutes: Int): Boolean = repository.openSecondGate(id, minutes)

    fun createBossStep(bossId: Int, title: String, estimatedMinutes: Int) {
        val cleanTitle = title.trim()
        if (bossId <= 0 || cleanTitle.isEmpty() || estimatedMinutes !in 1..480) return
        viewModelScope.launch {
            repository.insertBossStep(
                BossStepEntity(
                    bossId = bossId,
                    title = cleanTitle,
                    estimatedMinutes = estimatedMinutes,
                    sortOrder = repository.getNextBossStepOrder(bossId),
                ),
            )
        }
    }

    fun updateBossStep(step: BossStepEntity, title: String, estimatedMinutes: Int) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty() || estimatedMinutes !in 1..480) return
        viewModelScope.launch {
            repository.updateBossStep(
                step.copy(title = cleanTitle, estimatedMinutes = estimatedMinutes),
            )
        }
    }

    fun setBossStepCompleted(step: BossStepEntity, completed: Boolean) {
        viewModelScope.launch {
            repository.updateBossStep(
                step.copy(
                    isCompleted = completed,
                    completedAt = if (completed) System.currentTimeMillis() else null,
                ),
            )
        }
    }

    fun deleteBossStep(step: BossStepEntity) {
        viewModelScope.launch {
            repository.deleteBossStep(step)
        }
    }

    fun createDungeon(name: String, description: String, unlockedTitle: String) {
        viewModelScope.launch {
            repository.insertDungeon(
                DungeonEntity(
                    name = name,
                    description = description,
                    status = "Unlocked",
                    unlockedTitle = unlockedTitle
                )
            )
        }
    }

    suspend fun saveStudyPlan(input: DungeonStudyPlanInput) = repository.saveDungeonStudyPlan(input)

    suspend fun clearStudyPlan(name: String, dungeonId: Int? = null) = repository.clearDungeonStudyPlan(name, dungeonId)

    fun activateRedDungeonXpBoost() {
        viewModelScope.launch {
            val profile = repository.getProfileSync() ?: return@launch
            if (profile.gold >= 100 && !profile.isRedDungeonBoostActive) {
                val updated = profile.copy(
                    gold = profile.gold - 100,
                    isRedDungeonBoostActive = true
                )
                repository.insertOrUpdateProfile(updated)
                RpgSoundManager.playGoldSpendSound()
            }
        }
    }
}
