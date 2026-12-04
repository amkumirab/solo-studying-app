package com.amkumirab.solostudying.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

@Composable
internal fun BackupScreen(
    state: BackupScreenState,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onRecovery: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onRestart: () -> Unit,
) {
    Scaffold { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TextButton(onClick = onBack, enabled = !state.busy && !state.restartRequired) { Text("Back to settings") }
            Text("Backup & Restore", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Text("Keep an offline copy of your study history, goals, skills, quests, rewards, settings, and weekly planner.")
            Text("Backups are not encrypted. Keep them somewhere private. Active timers do not transfer.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (state.restartRequired) {
                Button(onClick = onRestart, modifier = Modifier.fillMaxWidth()) { Text("Reopen Solo Studying") }
            } else {
                val enabled = !state.busy && state.summary == null
                Button(onClick = onExport, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("backup_export")) {
                    Text("Export backup")
                }
                OutlinedButton(onClick = onImport, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("backup_import")) {
                    Text("Choose backup to restore")
                }
                if (state.recoveryAvailable) {
                    TextButton(onClick = onRecovery, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                        Text("Restore previous data")
                    }
                }
            }
            if (state.busy) Text("Working…", modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            state.message?.let { Text(it, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        }
    }

    state.summary?.let { summary ->
        AlertDialog(
            onDismissRequest = onCancel,
            title = { Text("Replace data on this device?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val date = DateFormat.getDateTimeInstance().format(Date(summary.createdAtMillis))
                    Text("Backup from $date")
                    Text("Sessions: ${summary.sessionCount} · Goals: ${summary.goalCount}")
                    Text("Restore replaces your current records and settings; it does not merge them. A local copy of your current data is kept before any replacement.")
                    state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(onClick = onConfirm, enabled = !state.busy, modifier = Modifier.testTag("backup_confirm")) {
                    Text(if (state.busy) "Restoring…" else "Replace and restore")
                }
            },
            dismissButton = { TextButton(onClick = onCancel, enabled = !state.busy) { Text("Cancel") } },
        )
    }
}
