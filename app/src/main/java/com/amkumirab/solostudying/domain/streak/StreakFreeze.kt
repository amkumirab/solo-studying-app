package com.amkumirab.solostudying.domain.streak

import com.amkumirab.solostudying.data.entity.UserProfileEntity
import java.time.LocalDate

internal const val STREAK_FREEZE_COST = 120
internal const val FREEZE_COOLDOWN_DAYS = 7L

internal fun UserProfileEntity.freezeAvailableOn(): LocalDate? =
    lastProtectedDate?.let { LocalDate.parse(it).plusDays(FREEZE_COOLDOWN_DAYS) }

internal fun UserProfileEntity.canBuyFreeze(today: LocalDate): Boolean =
    streakFreezePurchasedOn == null && gold >= STREAK_FREEZE_COST &&
        freezeAvailableOn()?.isAfter(today) != true

// Keep the item until the returning session completes. Opening the app is not a study day.
internal fun UserProfileEntity.dateToProtect(today: LocalDate): LocalDate? {
    val purchase = streakFreezePurchasedOn ?: return null
    if (currentStreak <= 0 || lastStudyDate != today.minusDays(2).toString()) return null
    val purchasedOn = runCatching { LocalDate.parse(purchase) }.getOrNull() ?: return null
    if (purchasedOn >= today || freezeAvailableOn()?.isAfter(purchasedOn) == true) return null
    return today.minusDays(1)
}
