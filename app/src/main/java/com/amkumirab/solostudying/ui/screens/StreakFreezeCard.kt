package com.amkumirab.solostudying.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.amkumirab.solostudying.data.entity.UserProfileEntity
import com.amkumirab.solostudying.domain.streak.*
import com.amkumirab.solostudying.ui.theme.*
import java.time.LocalDate

@Composable
internal fun StreakFreezeCard(
    profile: UserProfileEntity,
    today: LocalDate,
    onPurchase: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val owned = profile.streakFreezePurchasedOn != null
    val available = profile.freezeAvailableOn()
    val canBuy = profile.canBuyFreeze(today)
    var confirming by remember(today, canBuy) { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.large
    Surface(modifier.fillMaxWidth(), shape = shape, border = BorderStroke(1.dp, NeonBlueAccent.copy(alpha = 0.45f))) {
        Column(
            Modifier.background(Brush.horizontalGradient(listOf(InfoContainer, DarkFantasySurface))).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IceShield()
                Column(Modifier.weight(1f)) {
                    Text("Streak Freeze", Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium, color = TextWhite)
                    val hint = when {
                        profile.dateToProtect(today) != null -> "Finish a session today to protect yesterday."
                        owned -> "1 / 1 ready"
                        available != null && today < available -> "Available again on $available"
                        !canBuy -> "Need ${STREAK_FREEZE_COST - profile.gold.toLong()} more Gold"
                        else -> "Keep your streak after one missed day."
                    }
                    Text(hint, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                }
            }
            if (!owned && (available == null || today >= available)) {
                Button(
                    onClick = { confirming = true },
                    enabled = canBuy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("streak_freeze_offer"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonBlueAccent, contentColor = OnAccent,
                        disabledContainerColor = SurfaceInteractive, disabledContentColor = TextMuted,
                    ),
                    shape = MaterialTheme.shapes.medium,
                ) { Text("Buy freeze · $STREAK_FREEZE_COST Gold") }
            }
        }
    }

    if (confirming && canBuy) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            containerColor = DarkFantasySurface,
            icon = { IceShield() },
            title = { Text("Buy a Streak Freeze?", color = TextWhite) },
            text = {
                Text(
                    "Miss one day, then finish a session the next day to keep your streak. " +
                        "The missed day adds no study time or rewards. Longer gaps reset the streak but keep the freeze.\n\n" +
                        "Hold one at a time. Restock $FREEZE_COOLDOWN_DAYS days after the protected date.\n\n" +
                        "Gold remaining: ${profile.gold - STREAK_FREEZE_COST}",
                    Modifier.verticalScroll(rememberScrollState()), color = TextMuted,
                )
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel", color = TextMuted) } },
            confirmButton = {
                Button(
                    onClick = {
                        confirming = false
                        onPurchase()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RpgGold, contentColor = OnAccent),
                ) { Text("Spend $STREAK_FREEZE_COST Gold") }
            },
        )
    }
}

@Composable
private fun IceShield(modifier: Modifier = Modifier) {
    Box(modifier.size(44.dp), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.fillMaxSize(), tint = NeonBlueAccent)
        Icon(Icons.Default.AcUnit, contentDescription = null, modifier = Modifier.size(22.dp).offset(y = (-2).dp),
            tint = OnAccent)
    }
}
