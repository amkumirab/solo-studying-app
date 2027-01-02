package com.amkumirab.solostudying.ui.viewmodel

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import com.amkumirab.solostudying.data.entity.StudySessionEntity
import com.amkumirab.solostudying.data.entity.UserProfileEntity
import com.amkumirab.solostudying.data.repository.SoloStudyingRepository
import com.amkumirab.solostudying.domain.insights.InsightRange
import com.amkumirab.solostudying.domain.insights.RecentInsightPeriod
import com.amkumirab.solostudying.domain.insights.StudyInsights
import com.amkumirab.solostudying.domain.insights.StudyCalendarPeriod
import com.amkumirab.solostudying.domain.insights.WeeklyStudySchedule
import com.amkumirab.solostudying.domain.insights.calculateLifetimeStudyInsights
import com.amkumirab.solostudying.domain.insights.calculateRecentStudyInsights
import com.amkumirab.solostudying.domain.insights.skillProgress
import com.amkumirab.solostudying.domain.session.SessionReadPeriod
import com.amkumirab.solostudying.domain.streak.dateToProtect
import com.amkumirab.solostudying.focus.DistractionHistoryStore
import com.amkumirab.solostudying.notification.NotificationHelper
import com.amkumirab.solostudying.notification.NotificationReceiver
import com.amkumirab.solostudying.notification.ReminderSettings
import com.amkumirab.solostudying.notification.ReminderSettingsStore
import com.amkumirab.solostudying.planner.StudyPlannerStore
import com.amkumirab.solostudying.sound.RpgSoundManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

internal data class MissedDayUpdate(
    val profile: UserProfileEntity,
    val message: String,
)

internal data class WeekSessionHistory(
    val period: SessionReadPeriod,
    val sessions: List<StudySessionEntity>,
)

internal fun calculateMissedDayUpdate(
    profile: UserProfileEntity,
    today: LocalDate,
): MissedDayUpdate? {
    val lastStudyDate = profile.lastStudyDate
        ?.let { date -> runCatching { LocalDate.parse(date) }.getOrNull() }
        ?: return null
    val missedDays = ChronoUnit.DAYS.between(lastStudyDate, today)
    if (missedDays <= 1L || profile.dateToProtect(today) != null) return null

    val redDungeonLevel = missedDays.coerceIn(1L, 3L).toInt()
    val updatedRedDungeonLevel = maxOf(profile.redDungeonDays, redDungeonLevel)
    val shouldApplyGoldPenalty = profile.currentStreak > 0

    if (!shouldApplyGoldPenalty && updatedRedDungeonLevel == profile.redDungeonDays) {
        return null
    }

    val penaltyGold = if (shouldApplyGoldPenalty) 25 else 0
    val updatedProfile = profile.copy(
        currentStreak = 0,
        gold = (profile.gold - penaltyGold).coerceAtLeast(0),
        redDungeonDays = updatedRedDungeonLevel,
    )
    val message = if (shouldApplyGoldPenalty) {
        "Streak Broken! You missed $missedDays days of studying. Streak reset to 0. " +
            "Lost $penaltyGold Gold. RED GATES ACTIVE: Level $updatedRedDungeonLevel " +
            "breach detected. Purification required!"
    } else {
        "The Red Dungeon expanded to Level $updatedRedDungeonLevel after $missedDays " +
            "days away. Return to studying to reduce it."
    }

    return MissedDayUpdate(profile = updatedProfile, message = message)
}

class StatusViewModel(
    private val repository: SoloStudyingRepository,
    context: Context,
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val insightDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val applicationContext = context.applicationContext
    private val reminderSettingsStore = ReminderSettingsStore(applicationContext)
    private val studyPlannerStore by lazy { StudyPlannerStore(applicationContext) }
    private val distractionHistory by lazy { DistractionHistoryStore(applicationContext) }

    val userProfile: StateFlow<UserProfileEntity?> = repository.userProfile.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    internal val historyPages = Pager(
        config = PagingConfig(
            pageSize = 30,
            initialLoadSize = 30,
            prefetchDistance = 5,
            enablePlaceholders = false,
            maxSize = 150,
        ),
        pagingSourceFactory = repository::sessionHistoryPagingSource,
    ).flow.cachedIn(viewModelScope)

    private val sessionPeriod = MutableStateFlow(SessionReadPeriod.current())
    internal val currentPeriod = sessionPeriod.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    internal val weekSessions: StateFlow<WeekSessionHistory> = sessionPeriod.flatMapLatest { period ->
        repository.sessionsBetween(period.weekMillis, period.nextWeekMillis)
            .map { sessions -> WeekSessionHistory(period, sessions) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeekSessionHistory(sessionPeriod.value, emptyList()))

    @OptIn(ExperimentalCoroutinesApi::class)
    internal val campaignSessions: Flow<List<StudySessionEntity>> = sessionPeriod
        .map { it.todayMillis }
        .distinctUntilChanged()
        .flatMapLatest(repository::sessionsSince)

    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun studyInsights(range: InsightRange, targets: List<Int>): Flow<StudyInsights> =
        sessionPeriod.flatMapLatest { period ->
            if (range == InsightRange.AllTime) {
                repository.lifetimeInsightHistory(period.todayMillis, period.zoneId).map { history ->
                    calculateLifetimeStudyInsights(history, targets)
                }
            } else {
                val recent = RecentInsightPeriod(range, period.today, period.zoneId)
                repository.recentInsightGroups(recent).map { groups ->
                    calculateRecentStudyInsights(recent, groups, targets)
                }
            }
        }.flowOn(insightDispatcher)

    internal fun refreshSessionPeriod() {
        sessionPeriod.value = SessionReadPeriod.current()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun studyPatterns(range: InsightRange) = sessionPeriod.flatMapLatest { period ->
        repository.studyPatterns(range, period)
    }.flowOn(insightDispatcher)

    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun subjectProgress(range: InsightRange) = sessionPeriod.flatMapLatest { period ->
        val names = withContext(Dispatchers.IO) {
            studyPlannerStore.readData().subjects.associate { it.bossId to it.name }
        }
        repository.subjectProgress(range, period, names)
    }.flowOn(insightDispatcher)

    internal fun skillProgress() = repository.allSkills.map { skillProgress(it) }.flowOn(insightDispatcher)

    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun studyCalendar(year: Int?) = sessionPeriod.flatMapLatest { period ->
        repository.studyCalendar(year, period.today, period.zoneId)
    }.flowOn(insightDispatcher)

    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun weeklyStudyReport(week: LocalDate?) = sessionPeriod.flatMapLatest { period ->
        val savedPlan = withContext(Dispatchers.IO) { studyPlannerStore.read() }
        val schedule = WeeklyStudySchedule.from(savedPlan.plan?.blocks.orEmpty(), readFailed = savedPlan.error != null)
        repository.weeklyStudyReport(week, period.today, period.zoneId, schedule)
            .combine(distractionHistory.observeSavedDays()) { report, _ ->
                report.copy(distractions = distractionHistory.weeklyReport(report.period, period.today))
            }
    }.distinctUntilChanged().flowOn(insightDispatcher)

    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun monthlyStudyReport(month: YearMonth?) = sessionPeriod.flatMapLatest { period ->
        repository.monthlyStudyReport(month, period.today, period.zoneId)
            .combine(distractionHistory.observeSavedDays()) { report, _ ->
                report.copy(distractions = distractionHistory.monthlyReport(report.period, period.today))
            }
    }.distinctUntilChanged().flowOn(insightDispatcher)

    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun yearlyStudyReport(year: Int?) = sessionPeriod.flatMapLatest { period ->
        repository.yearlyStudyReport(year, period.today, period.zoneId)
    }.flowOn(insightDispatcher)

    internal fun studyCalendarSessions(period: StudyCalendarPeriod, day: LocalDate): Flow<List<StudySessionEntity>> {
        val (start, end) = period.dayBounds(day)
        return repository.sessionsBetween(start, end)
    }

    val reminderSettings: StateFlow<ReminderSettings> = reminderSettingsStore.settings

    // Notification states for RPG-like banners
    var showStreakResetToast by mutableStateOf<String?>(null)
    var showLevelUpToast by mutableStateOf<Pair<Int, Int>?>(null) // Pair(oldLevel, newLevel)
    var showPenaltyToast by mutableStateOf<String?>(null)

    init {
        viewModelScope.launch {
            val message = repository.runInTransaction {
                val profile = getProfileSync()
                if (profile == null) {
                    insertOrUpdateProfile(UserProfileEntity())
                    return@runInTransaction null
                }
                val update = calculateMissedDayUpdate(profile, todayProvider()) ?: return@runInTransaction null
                insertOrUpdateProfile(update.profile)
                update.message
            }
            if (message != null) showStreakResetToast = message
        }
    }

    fun finishOnboarding(
        name: String,
        hunterClass: String,
        mainGoal: String,
        learningPath: String,
        scheduleDays: String,
        scheduleMinutes: Int,
        scheduleFlexibility: String,
        weekdayMinutes: String
    ) {
        viewModelScope.launch {
            val current = repository.getProfileSync() ?: UserProfileEntity()
            val updated = current.copy(
                name = name,
                hunterClass = hunterClass,
                mainGoal = mainGoal,
                learningPath = learningPath,
                scheduleDays = scheduleDays,
                scheduleMinutesPerDay = scheduleMinutes,
                scheduleFlexibility = scheduleFlexibility,
                scheduleWeekdayMinutes = weekdayMinutes,
                hasCompletedOnboarding = true,
                gold = 100,
                xp = 0,
                level = 1,
                currentStreak = 1,
                lastStudyDate = todayProvider().toString()
            )
            repository.insertOrUpdateProfile(updated)
        }
    }

    fun finishOnboardingLegacy(name: String) {
        viewModelScope.launch {
            val current = repository.getProfileSync() ?: UserProfileEntity()
            val updated = current.copy(
                name = name,
                hasCompletedOnboarding = true,
                currentStreak = 1,
                lastStudyDate = todayProvider().toString()
            )
            repository.insertOrUpdateProfile(updated)
        }
    }

    fun updateScheduleWithWeekdays(days: String, mins: Int, flexibility: String, weekdayMins: String) {
        viewModelScope.launch {
            val profile = repository.getProfileSync() ?: return@launch
            val updated = profile.copy(
                scheduleDays = days,
                scheduleMinutesPerDay = mins,
                scheduleFlexibility = flexibility,
                scheduleWeekdayMinutes = weekdayMins
            )
            repository.insertOrUpdateProfile(updated)
        }
    }

    fun clearNotifications() {
        showStreakResetToast = null
        showLevelUpToast = null
        showPenaltyToast = null
    }

    fun simulateCompanionNotification(action: String) {
        viewModelScope.launch {
            val intent = android.content.Intent(applicationContext, NotificationReceiver::class.java).apply {
                this.action = action
            }
            applicationContext.sendBroadcast(intent)
        }
    }

    fun updateReminderSettings(settings: ReminderSettings) {
        reminderSettingsStore.save(settings)
        NotificationHelper.scheduleDailyAlarms(applicationContext, settings)
    }

    fun updateSessionNote(sessionId: Long, note: String) {
        viewModelScope.launch {
            repository.updateSessionNote(sessionId, note)
        }
    }

    // Basic XP/Gold modification interface for VM communication
    fun awardRewards(xpGained: Int, goldGained: Int) {
        viewModelScope.launch {
            val profile = repository.getProfileSync() ?: return@launch
            var newXp = profile.xp + xpGained
            var newLevel = profile.level
            var nextLevelXp = newLevel * 150
            
            while (newXp >= nextLevelXp) {
                newXp -= nextLevelXp
                newLevel++
                nextLevelXp = newLevel * 150
                showLevelUpToast = Pair(profile.level, newLevel)
                RpgSoundManager.playLevelUpSound()
            }

            val updatedProfile = profile.copy(
                xp = newXp,
                level = newLevel,
                gold = profile.gold + goldGained,
                totalGoldEarned = profile.totalGoldEarned + goldGained,
                totalXpEarned = profile.totalXpEarned + xpGained
            )
            repository.insertOrUpdateProfile(updatedProfile)
        }
    }

    fun resetProfileData() {
        viewModelScope.launch {
            repository.insertOrUpdateProfile(UserProfileEntity(id = 1))
        }
    }
}
