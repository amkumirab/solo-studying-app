package com.amkumirab.solostudying.focus

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.amkumirab.solostudying.ui.theme.SoloStudyingTheme
import com.amkumirab.solostudying.ui.theme.enableSoloStudyingEdgeToEdge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class DistractionSettingsActivity : ComponentActivity() {
    private val store by lazy { DistractionSettingsStore(this) }
    private var state by mutableStateOf(DistractionSettingsUiState(DistractionSettings(false, emptySet())))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableSoloStudyingEdgeToEdge()
        setContent {
            SoloStudyingTheme {
                DistractionSettingsScreen(
                    state = state,
                    onBack = ::finish,
                    onEnabled = { store.setEnabled(it); refresh() },
                    onSelected = { name, selected ->
                        if (state.apps?.any { it.packageName == name } == true) {
                            store.setSelected(name, selected)
                            refresh()
                        }
                    },
                    onUsageAccess = { openSettings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
                    onNotificationSettings = { openSettings(notificationSettingsIntent()) },
                    onShowPopup = { store.setShowPopup(it); refresh() },
                    onOverlayAccess = {
                        openSettings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", packageName, null)))
                    },
                )
            }
        }
        lifecycleScope.launch {
            val apps = withContext(Dispatchers.IO) { listDistractionApps(applicationContext) }
            state = state.copy(apps = apps)
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val settings = store.read()
        DistractionNotifications.createChannels(this, settings.feedback)
        state = state.copy(
            settings = settings,
            hasUsageAccess = hasDistractionUsageAccess(this),
            notificationsAvailable = DistractionNotifications.canWarn(this, settings.feedback),
            supportsOverlay = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
            hasOverlayAccess = DistractionPopup.hasAccess(this),
            message = null,
        )
        DistractionMonitorService.startIfEligible(this, FocusSessionStore(this).read())
    }

    private fun notificationSettingsIntent(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
        }

    private fun openSettings(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            state = state.copy(message = "Open Android Settings to manage access for Solo Studying.")
        } catch (_: SecurityException) {
            state = state.copy(message = "Open Android Settings to manage access for Solo Studying.")
        }
    }
}
