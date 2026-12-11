package com.amkumirab.solostudying.focus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal data class DistractionSettingsUiState(
    val settings: DistractionSettings,
    val hasUsageAccess: Boolean = false,
    val notificationsAvailable: Boolean = false,
    val apps: List<SelectableDistractionApp>? = null,
    val message: String? = null,
    val supportsOverlay: Boolean = false,
    val hasOverlayAccess: Boolean = false,
    val history: DistractionHistoryView? = null,
)

@Composable
internal fun DistractionSettingsScreen(
    state: DistractionSettingsUiState,
    onBack: () -> Unit,
    onEnabled: (Boolean) -> Unit,
    onSelected: (String, Boolean) -> Unit,
    onUsageAccess: () -> Unit,
    onNotificationSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onShowPopup: (Boolean) -> Unit = {},
    onOverlayAccess: () -> Unit = {},
    onDelay: (DistractionDelay) -> Unit = {},
    onFeedback: (DistractionFeedback) -> Unit = {},
    onRecordHistory: (Boolean) -> Unit = {},
    onHistory: () -> Unit = {},
    onCloseHistory: () -> Unit = {},
    onClearHistory: () -> Unit = {},
) {
    var search by rememberSaveable { mutableStateOf("") }
    var preferencesOpen by rememberSaveable { mutableStateOf(false) }
    val packages = state.settings.selectedPackages
    val apps = state.apps?.filter { it.label.contains(search.trim(), ignoreCase = true) }
    Scaffold(modifier) { insets ->
        LazyColumn(
            Modifier.fillMaxSize().padding(insets).testTag("distraction_settings_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                TextButton(onClick = onBack) { Text("Back to settings") }
                Text("Distraction alerts", style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() })
                TextButton(onClick = { preferencesOpen = true }) { Text("Warning and history settings") }
            }
            item {
                DistractionAccessControls(state, onEnabled, onUsageAccess, onNotificationSettings)
            }
            if (state.settings.enabled && state.supportsOverlay) {
                item { DistractionPopupControls(state, onShowPopup, onOverlayAccess) }
            }
            item {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose apps", style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() })
                    val visibleSelection = state.apps?.count { it.packageName in packages } ?: 0
                    Text(if (visibleSelection == 0) "Select at least one app." else "$visibleSelection selected")
                    OutlinedTextField(
                        value = search, onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Search installed apps") },
                        singleLine = true,
                    )
                }
            }
            if (apps == null) {
                item { Text("Loading installed apps…") }
            } else if (apps.isEmpty()) {
                item { Text(if (search.isBlank()) "No launchable apps found." else "No matching apps.") }
            } else {
                items(apps, key = { it.packageName }) { app ->
                    val selected = app.packageName in packages
                    Row(
                        Modifier.fillMaxWidth()
                            .testTag("distraction_app_${app.packageName}")
                            .toggleable(selected, role = Role.Checkbox,
                                onValueChange = { onSelected(app.packageName, it) })
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Checkbox(checked = selected, onCheckedChange = null)
                        Text(app.label)
                    }
                }
            }
        }
    }
    if (preferencesOpen && state.history == null) {
        DistractionOptionsDialog(
            state.settings, onDelay, onFeedback, onRecordHistory, onHistory,
            onClose = { preferencesOpen = false },
        )
    }
    state.history?.let { DistractionHistoryDialog(it, onClearHistory, onCloseHistory) }
}

@Composable
private fun DistractionPopupControls(
    state: DistractionSettingsUiState,
    onShowPopup: (Boolean) -> Unit,
    onOverlayAccess: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().testTag("distraction_popup_switch")
                .toggleable(state.settings.showPopup, role = Role.Switch, onValueChange = onShowPopup)
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Show a centered warning", Modifier.weight(1f))
            Switch(checked = state.settings.showPopup, onCheckedChange = null)
        }
        Text(
            "Show a popup over selected apps while the study timer runs. If it can't appear, you'll get a notification.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.settings.showPopup && !state.hasOverlayAccess) {
            OutlinedButton(onClick = onOverlayAccess) { Text("Allow display over other apps") }
        }
    }
}

@Composable
private fun DistractionAccessControls(
    state: DistractionSettingsUiState,
    onEnabled: (Boolean) -> Unit,
    onUsageAccess: () -> Unit,
    onNotificationSettings: () -> Unit,
) {
    val enabled = state.settings.enabled
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Get a reminder if you stay in a selected app during a running study timer. No apps are blocked.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            Modifier.fillMaxWidth().testTag("distraction_alerts_switch")
                .toggleable(enabled, role = Role.Switch, onValueChange = onEnabled)
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Enable distraction alerts", Modifier.weight(1f))
            Switch(checked = enabled, onCheckedChange = null)
        }
        if (enabled && !state.hasUsageAccess) {
            Text("Usage Access lets Solo Studying see which app is open while you study. No app content is read or sent. Recording distraction statistics is optional.")
            OutlinedButton(onClick = onUsageAccess) { Text("Open Usage Access settings") }
        }
        if (enabled && !state.notificationsAvailable) {
            Text("Allow notifications and both focus alert channels to receive warnings.")
            OutlinedButton(onClick = onNotificationSettings) { Text("Open notification settings") }
        }
        state.message?.let {
            Text(it, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}
