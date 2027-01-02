package com.amkumirab.solostudying.data.repository

import androidx.room.withTransaction
import com.amkumirab.solostudying.data.dao.SoloStudyingDao
import com.amkumirab.solostudying.data.dao.insightGroupsQuery
import com.amkumirab.solostudying.data.dao.studyDayTotalsQuery
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.data.entity.*
import com.amkumirab.solostudying.domain.session.SessionNotePolicy
import com.amkumirab.solostudying.domain.session.SessionReadPeriod
import com.amkumirab.solostudying.domain.streak.STREAK_FREEZE_COST
import com.amkumirab.solostudying.domain.streak.canBuyFreeze
import com.amkumirab.solostudying.domain.dungeon.DungeonStudyPlanInput
import com.amkumirab.solostudying.domain.dungeon.DungeonGoalEdit
import com.amkumirab.solostudying.domain.dungeon.MAX_GOAL_MINUTES
import com.amkumirab.solostudying.domain.dungeon.isValid
import com.amkumirab.solostudying.domain.insights.InsightRange
import com.amkumirab.solostudying.domain.insights.LifetimeInsightHistory
import com.amkumirab.solostudying.domain.insights.LifetimeInsightPeriod
import com.amkumirab.solostudying.domain.insights.MonthlyStudyPeriod
import com.amkumirab.solostudying.domain.insights.MonthlyStudyReport
import com.amkumirab.solostudying.domain.insights.RecentInsightPeriod
import com.amkumirab.solostudying.domain.insights.StudyCalendar
import com.amkumirab.solostudying.domain.insights.StudyCalendarPeriod
import com.amkumirab.solostudying.domain.insights.StudyPatternTotals
import com.amkumirab.solostudying.domain.insights.StudyPatterns
import com.amkumirab.solostudying.domain.insights.SubjectProgress
import com.amkumirab.solostudying.domain.insights.WeeklyStudyPeriod
import com.amkumirab.solostudying.domain.insights.WeeklyStudyReport
import com.amkumirab.solostudying.domain.insights.WeeklyStudySchedule
import com.amkumirab.solostudying.domain.insights.YearlyStudyReport
import com.amkumirab.solostudying.domain.insights.subjectProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

enum class RewardPurchaseStatus {
    Purchased,
    InsufficientGold,
    MissingProfile,
}

class SoloStudyingRepository(private val database: SoloStudyingDatabase) {

    private val dao: SoloStudyingDao = database.soloStudyingDao()

    val allDungeons: Flow<List<DungeonEntity>> = dao.getAllDungeons()
    val allBosses: Flow<List<BossEntity>> = goalsWithDungeonNames(dao.getAllBosses())
    val archivedBosses: Flow<List<BossEntity>> = goalsWithDungeonNames(dao.getArchivedBosses())
    val allBossSteps: Flow<List<BossStepEntity>> = dao.getAllBossSteps()
    val userProfile: Flow<UserProfileEntity?> = dao.getUserProfile()
    val allRewards: Flow<List<RewardItemEntity>> = dao.getAllRewards()
    val allBalances: Flow<List<RewardBalanceEntity>> = dao.getAllBalances()
    val allSessions: Flow<List<StudySessionEntity>> = dao.getAllSessions()
    val allSkills: Flow<List<SkillEntity>> = dao.getAllSkills()
    val allDailyQuests: Flow<List<DailyQuestEntity>> = dao.getAllDailyQuests()
    val allRecurringQuests: Flow<List<RecurringQuestEntity>> = dao.getAllRecurringQuests()

    fun sessionsBetween(startMillis: Long, endMillis: Long): Flow<List<StudySessionEntity>> =
        dao.getSessionsBetween(startMillis, endMillis).distinctUntilChanged()

    internal fun sessionsSince(startMillis: Long): Flow<List<StudySessionEntity>> =
        dao.getSessionsSince(startMillis).distinctUntilChanged()

    internal fun sessionHistoryPagingSource() = dao.sessionHistoryPagingSource()

    internal fun recentInsightGroups(period: RecentInsightPeriod) =
        dao.getRecentInsightGroups(insightGroupsQuery(period.starts)).distinctUntilChanged()

    internal fun subjectProgress(
        range: InsightRange, period: SessionReadPeriod, plannerNames: Map<Int, String>,
    ): Flow<List<SubjectProgress>> {
        val recent = range.dayCount?.let { RecentInsightPeriod(range, period.today, period.zoneId) }
        val times = dao.subjectTimes(
            recent?.starts?.first() ?: Long.MIN_VALUE,
            recent?.currentStart ?: Long.MIN_VALUE,
            period.tomorrowMillis,
        )
        return times.combine(dao.getAllBosses()) { groups, goals ->
            subjectProgress(groups, goals, plannerNames, range)
        }.distinctUntilChanged()
    }

    internal fun studyPatterns(range: InsightRange, period: SessionReadPeriod): Flow<StudyPatterns> {
        val start = range.dayCount?.let { days ->
            period.today.minusDays(days - 1L).atStartOfDay(period.zoneId).toInstant().toEpochMilli()
        } ?: Long.MIN_VALUE
        return database.invalidationTracker.createFlow("study_sessions").map {
            database.withTransaction {
                val totals = StudyPatternTotals(period.zoneId)
                val pageSize = 512
                var end = period.tomorrowMillis
                while (true) {
                    val groups = dao.readStudyTimes(start, end, pageSize)
                    groups.forEach(totals::add)
                    if (groups.size < pageSize) break
                    end = groups.last().timestamp
                }
                totals.snapshot()
            }
        }.distinctUntilChanged()
    }

    internal fun studyCalendar(year: Int?, today: LocalDate, zoneId: ZoneId): Flow<StudyCalendar> =
        database.invalidationTracker.createFlow("study_sessions").map {
            database.withTransaction { readStudyCalendar(year, today, zoneId) }
        }.distinctUntilChanged()

    internal fun yearlyStudyReport(year: Int?, today: LocalDate, zoneId: ZoneId): Flow<YearlyStudyReport> =
        database.invalidationTracker.createFlow("study_sessions").map {
            database.withTransaction {
                val selected = readStudyCalendar(year, today, zoneId)
                val previous = if (selected.period.year > selected.earliestYear) {
                    val through = selected.period.lastInspectableDay.minusYears(1)
                    readStudyCalendar(StudyCalendarPeriod(through.year, through, zoneId), selected.earliestYear)
                } else null
                YearlyStudyReport(selected, previous)
            }
        }.distinctUntilChanged()

    private suspend fun readStudyCalendar(year: Int?, today: LocalDate, zoneId: ZoneId): StudyCalendar {
        val earliestYear = dao.getEarliestSessionTimestamp()
            ?.let { Instant.ofEpochMilli(it).atZone(zoneId).year.coerceIn(1, today.year) }
            ?: today.year
        val period = StudyCalendarPeriod((year ?: today.year).coerceIn(earliestYear, today.year), today, zoneId)
        return readStudyCalendar(period, earliestYear)
    }

    private suspend fun readStudyCalendar(period: StudyCalendarPeriod, earliestYear: Int) =
        StudyCalendar(period, earliestYear, dao.readStudyDayTotals(studyDayTotalsQuery(period.queryBoundaries)))

    internal fun weeklyStudyReport(
        week: LocalDate?, today: LocalDate, zoneId: ZoneId, schedule: WeeklyStudySchedule = WeeklyStudySchedule(),
    ): Flow<WeeklyStudyReport> =
        database.invalidationTracker.createFlow("study_sessions").map {
            database.withTransaction {
                val firstStudyDate = dao.getEarliestSessionTimestamp()
                    ?.let { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }
                val period = WeeklyStudyPeriod(week, today, firstStudyDate, zoneId, schedule.firstScheduledDate)
                WeeklyStudyReport(period, dao.readStudyDayTotals(studyDayTotalsQuery(period.queryBoundaries)), schedule)
            }
        }.distinctUntilChanged()

    internal fun monthlyStudyReport(month: YearMonth?, today: LocalDate, zoneId: ZoneId): Flow<MonthlyStudyReport> =
        database.invalidationTracker.createFlow("study_sessions").map {
            database.withTransaction {
                val earliestDate = dao.getEarliestSessionTimestamp()
                    ?.let { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }
                val period = MonthlyStudyPeriod(month, today, earliestDate, zoneId)
                MonthlyStudyReport(period, dao.readStudyDayTotals(studyDayTotalsQuery(period.queryBoundaries)))
            }
        }.distinctUntilChanged()

    internal fun lifetimeInsightHistory(todayMillis: Long, zoneId: ZoneId): Flow<LifetimeInsightHistory> =
        database.invalidationTracker.createFlow("study_sessions").map {
            database.withTransaction {
                val period = LifetimeInsightPeriod(todayMillis, zoneId, dao.getEarliestSessionTimestamp())
                val groups = buildList {
                    if (period.hasSessions) {
                        for (starts in period.dayBatchesNewestFirst()) {
                            addAll(dao.readInsightGroups(insightGroupsQuery(starts)))
                        }
                    }
                }
                LifetimeInsightHistory(period.rangeStart, period.endExclusive, zoneId, groups)
            }
        }.distinctUntilChanged()

    private fun goalsWithDungeonNames(goals: Flow<List<BossEntity>>) =
        goals.combine(allDungeons) { rows, dungeons ->
            val names = dungeons.associate { it.id to it.name }
            rows.map { goal -> names[goal.dungeonId]?.let { goal.copy(dungeonName = it) } ?: goal }
        }.distinctUntilChanged()

    suspend fun getBossById(id: Int): BossEntity? {
        val boss = dao.getBossById(id) ?: return null
        val dungeon = boss.dungeonId?.let { dao.getDungeonById(it) }
        return if (dungeon == null) boss else boss.copy(dungeonName = dungeon.name)
    }

    suspend fun insertBoss(boss: BossEntity): Long = database.withTransaction {
        val dungeon = if (boss.dungeonId != null) {
            requireNotNull(dao.getDungeonById(boss.dungeonId)) { "Dungeon no longer exists" }
        } else {
            val matches = dao.getDungeonsNamed(boss.dungeonName)
            matches.singleOrNull() ?: if (matches.isEmpty() && boss.dungeonName.isNotBlank()) {
                val newDungeon = DungeonEntity(name = boss.dungeonName, description = "", status = "Unlocked")
                newDungeon.copy(id = insertDungeonAndLinkGoals(newDungeon).toInt())
            } else null
        }
        dao.insertBoss(boss.copy(dungeonId = dungeon?.id, dungeonName = dungeon?.name ?: boss.dungeonName))
    }

    suspend fun updateBoss(boss: BossEntity) {
        dao.updateBoss(boss)
    }

    suspend fun updateBossProgress(boss: BossEntity) =
        dao.updateBossProgress(boss.id, boss.timeSpentSeconds, boss.isCompleted)

    suspend fun deleteBoss(boss: BossEntity): Boolean =
        dao.archiveBoss(boss.id, System.currentTimeMillis()) == 1

    suspend fun restoreBoss(id: Int): Boolean = dao.restoreBoss(id) == 1

    suspend fun editBoss(id: Int, input: DungeonGoalEdit): Boolean =
        database.withTransaction {
            val current = dao.getBossById(id) ?: return@withTransaction false
            if (!input.isValidFor(current)) return@withTransaction false
            dao.updateBoss(current.copy(
                name = input.name.trim(),
                difficulty = input.difficulty,
                requiredMinutes = input.minutes,
                deadlineDate = input.deadline?.toString(),
            ))
            true
        }

    suspend fun openSecondGate(parentId: Int, minutes: Int): Boolean =
        database.withTransaction {
            if (minutes !in 1..MAX_GOAL_MINUTES) return@withTransaction false
            val parent = dao.getBossById(parentId) ?: return@withTransaction false
            if (!parent.isCompleted || parent.secondGateOfId != null ||
                dao.getSecondGate(parentId) != null
            ) return@withTransaction false
            dao.insertBoss(BossEntity(
                name = "${parent.name} · Second Gate",
                difficulty = parent.difficulty,
                requiredMinutes = minutes,
                dungeonName = parent.dungeonName,
                deadlineDate = parent.deadlineDate,
                secondGateOfId = parentId,
                dungeonId = parent.dungeonId,
            ))
            true
        }

    suspend fun getBossStepById(id: Int): BossStepEntity? {
        return dao.getBossStepById(id)
    }

    suspend fun getNextBossStepOrder(bossId: Int): Int {
        return dao.getNextBossStepOrder(bossId)
    }

    suspend fun insertBossStep(step: BossStepEntity): Long {
        return dao.insertBossStep(step)
    }

    suspend fun updateBossStep(step: BossStepEntity) {
        dao.updateBossStep(step)
    }

    suspend fun deleteBossStep(step: BossStepEntity) {
        dao.deleteBossStep(step)
    }

    // --- Dungeon Operations ---
    suspend fun insertDungeon(dungeon: DungeonEntity): Long = database.withTransaction {
        insertDungeonAndLinkGoals(dungeon)
    }

    private suspend fun insertDungeonAndLinkGoals(dungeon: DungeonEntity): Long {
        val id = dao.insertDungeon(dungeon)
        if (dao.getDungeonsNamed(dungeon.name).size == 1) dao.linkLegacyGoals(id.toInt(), dungeon.name)
        return id
    }

    suspend fun deleteDungeon(dungeon: DungeonEntity) {
        dao.deleteDungeon(dungeon)
    }

    suspend fun saveDungeonStudyPlan(input: DungeonStudyPlanInput, today: LocalDate = LocalDate.now()): Int {
        require(input.isValid(today)) { "Invalid dungeon study plan" }
        return database.withTransaction {
            val existing = if (input.dungeonId != null) {
                requireNotNull(dao.getDungeonById(input.dungeonId)).also {
                    require(it.name == input.dungeonName) { "Dungeon name changed" }
                }
            } else {
                val matches = dao.getDungeonsNamed(input.dungeonName)
                require(matches.size < 2) { "Select a specific dungeon for this plan" }
                matches.singleOrNull()
            }
            val dungeon = existing ?: DungeonEntity(
                name = input.dungeonName, description = "", status = "Unlocked",
            )
            val planned = dungeon.copy(
                targetMinutes = input.targetMinutes,
                planStartDate = dungeon.planStartDate ?: today.toString(),
                planDeadlineDate = input.deadline.toString(),
                studyWeekdaysMask = input.weekdaysMask,
            )
            if (existing == null) insertDungeonAndLinkGoals(planned).toInt()
            else existing.id.also { dao.updateDungeon(planned) }
        }
    }

    suspend fun clearDungeonStudyPlan(name: String, dungeonId: Int? = null) {
        database.withTransaction {
            val dungeon = if (dungeonId != null) dao.getDungeonById(dungeonId)
                else dao.getDungeonsNamed(name).singleOrNull()
            if (dungeon == null) return@withTransaction
            dao.updateDungeon(dungeon.copy(
                targetMinutes = null, planStartDate = null, planDeadlineDate = null,
                studyWeekdaysMask = 127,
            ))
        }
    }

    // --- Boss Skill Cross-Reference Operations ---
    suspend fun insertBossSkill(bossSkill: BossSkillEntity) {
        dao.insertBossSkill(bossSkill)
    }

    suspend fun deleteBossSkillsForBoss(bossId: Int) {
        dao.deleteBossSkillsForBoss(bossId)
    }

    fun getSkillsForBoss(bossId: Int): Flow<List<SkillEntity>> {
        return dao.getSkillsForBoss(bossId)
    }

    // --- Profile Operations ---
    suspend fun getProfileSync(): UserProfileEntity? {
        return dao.getProfileSync()
    }

    suspend fun insertOrUpdateProfile(profile: UserProfileEntity) {
        dao.insertOrUpdateProfile(profile)
    }

    // --- Reward Operations ---
    suspend fun insertReward(reward: RewardItemEntity): Long {
        return dao.insertReward(reward)
    }

    suspend fun deleteReward(reward: RewardItemEntity) {
        dao.deleteReward(reward)
    }

    suspend fun getBalanceByName(name: String): RewardBalanceEntity? {
        return dao.getBalanceByName(name)
    }

    suspend fun insertOrUpdateBalance(balance: RewardBalanceEntity) {
        dao.insertOrUpdateBalance(balance)
    }

    internal suspend fun purchaseStreakFreeze(today: LocalDate): Boolean = database.withTransaction {
        val profile = dao.getProfileSync() ?: return@withTransaction false
        if (!profile.canBuyFreeze(today)) return@withTransaction false
        dao.insertOrUpdateProfile(
            profile.copy(gold = profile.gold - STREAK_FREEZE_COST, streakFreezePurchasedOn = today.toString()),
        )
        true
    }

    suspend fun purchaseReward(reward: RewardItemEntity): RewardPurchaseStatus =
        database.withTransaction {
            val profile = dao.getProfileSync() ?: return@withTransaction RewardPurchaseStatus.MissingProfile
            if (profile.gold < reward.cost) {
                return@withTransaction RewardPurchaseStatus.InsufficientGold
            }

            val currentBalance = dao.getBalanceByName(reward.name)
                ?: RewardBalanceEntity(rewardName = reward.name)
            val purchasedAmount = if (reward.rewardType == "Time-Based") {
                reward.rewardValue.toFloat()
            } else {
                1f
            }

            dao.insertOrUpdateProfile(profile.copy(gold = profile.gold - reward.cost))
            dao.insertOrUpdateBalance(
                currentBalance.copy(
                    availableHours = currentBalance.availableHours + purchasedAmount,
                    purchaseCount = currentBalance.purchaseCount + 1,
                ),
            )
            RewardPurchaseStatus.Purchased
        }

    suspend fun useReward(rewardName: String, amountToUse: Float): Boolean =
        database.withTransaction {
            if (!amountToUse.isFinite() || amountToUse <= 0f) {
                return@withTransaction false
            }
            val currentBalance = dao.getBalanceByName(rewardName)
                ?: return@withTransaction false
            if (currentBalance.availableHours < amountToUse) {
                return@withTransaction false
            }

            dao.insertOrUpdateBalance(
                currentBalance.copy(
                    availableHours = currentBalance.availableHours - amountToUse,
                ),
            )
            true
        }

    suspend fun insertSession(session: StudySessionEntity): Long {
        return dao.insertSession(session)
    }

    internal suspend fun getRecordedBossStudySeconds(bossId: Int): Long =
        dao.getRecordedBossStudySeconds(bossId)

    suspend fun updateSessionNote(sessionId: Long, note: String): Boolean {
        if (sessionId <= 0L) return false
        return dao.updateSessionNote(
            sessionId = sessionId,
            note = SessionNotePolicy.normalize(note),
        ) == 1
    }

    // --- Skills CRUD ---
    suspend fun getSkillById(id: Int): SkillEntity? {
        return dao.getSkillById(id)
    }

    suspend fun insertSkill(skill: SkillEntity): Long {
        return dao.insertSkill(skill)
    }

    suspend fun updateSkill(skill: SkillEntity) {
        dao.updateSkill(skill)
    }

    suspend fun deleteSkill(skill: SkillEntity) {
        dao.deleteSkill(skill)
    }

    // --- Daily Quest Operations ---
    suspend fun getDailyQuestById(id: Int): DailyQuestEntity? {
        return dao.getDailyQuestById(id)
    }

    suspend fun insertDailyQuest(quest: DailyQuestEntity): Long {
        return dao.insertDailyQuest(quest)
    }

    suspend fun updateDailyQuest(quest: DailyQuestEntity) {
        dao.updateDailyQuest(quest)
    }

    suspend fun deleteDailyQuest(quest: DailyQuestEntity) {
        dao.deleteDailyQuest(quest)
    }

    suspend fun insertDailyQuestIfAbsent(quest: DailyQuestEntity): Boolean {
        return dao.insertDailyQuestIfAbsent(quest) != -1L
    }

    suspend fun getActiveRecurringQuests(): List<RecurringQuestEntity> {
        return dao.getActiveRecurringQuests()
    }

    suspend fun insertRecurringQuest(quest: RecurringQuestEntity): Long {
        return dao.insertRecurringQuest(quest)
    }

    suspend fun updateRecurringQuest(quest: RecurringQuestEntity) {
        dao.updateRecurringQuest(quest)
    }

    suspend fun deleteRecurringQuest(quest: RecurringQuestEntity) {
        dao.deleteRecurringQuest(quest)
    }

    suspend fun completeDailyQuest(id: Int, completedAt: Long): Boolean {
        val quest = dao.getDailyQuestById(id) ?: return false
        if (quest.isCompleted) return true
        dao.updateDailyQuest(quest.copy(isCompleted = true, completedAt = completedAt))
        return true
    }

    suspend fun <T> runInTransaction(
        block: suspend SoloStudyingRepository.() -> T,
    ): T = database.withTransaction {
        this@SoloStudyingRepository.block()
    }
}
