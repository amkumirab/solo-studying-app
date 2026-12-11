package com.amkumirab.solostudying.focus

import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.amkumirab.solostudying.domain.session.DistractionReport
import com.amkumirab.solostudying.ui.screens.formatStudyTimeShort

@Composable
internal fun DistractionOptionsDialog(
    settings: DistractionSettings,
    onDelay: (DistractionDelay) -> Unit,
    onFeedback: (DistractionFeedback) -> Unit,
    onRecordHistory: (Boolean) -> Unit,
    onHistory: () -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Distraction preferences") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DistractionChoice("Warning delay", settings.delay, DistractionDelay.entries, { it.label }, onDelay)
                Text("Timing is approximate. It starts when an app is detected.")
                DistractionChoice("Warning feedback", settings.feedback, DistractionFeedback.entries, { it.label }, onFeedback)
                Text("Default keeps popups quiet. Optional feedback uses a notification and follows Android sound settings.")
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("record_distraction_history")
                        .toggleable(settings.recordHistory, role = Role.Switch, onValueChange = onRecordHistory),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Record distraction statistics", Modifier.weight(1f))
                    Switch(settings.recordHistory, onCheckedChange = null)
                }
                Text("Keeps selected-app counts and estimated time on this device only. You can clear them at any time.")
                OutlinedButton(onClick = onHistory) { Text("Distraction history") }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } },
    )
}

@Composable
private fun <T> DistractionChoice(
    label: String,
    value: T,
    choices: List<T>,
    display: (T) -> String,
    onChange: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text("$label: ${display(value)}") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            choices.forEach {
                DropdownMenuItem(text = { Text(display(it)) }, onClick = {
                    expanded = false
                    onChange(it)
                })
            }
        }
    }
}

internal data class DistractionHistoryView(
    val lastWeek: DistractionReport,
    val lastMonth: DistractionReport,
    val canClear: Boolean,
)

@Composable
internal fun DistractionHistoryDialog(
    history: DistractionHistoryView,
    onClear: () -> Unit,
    onClose: () -> Unit,
) {
    var month by rememberSaveable { mutableStateOf(false) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Distraction history") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !month, onClick = { month = false }, label = { Text("7 days") })
                    FilterChip(selected = month, onClick = { month = true }, label = { Text("30 days") })
                }
                val report = if (month) history.lastMonth else history.lastWeek
                if (report.byPackage.isEmpty()) Text("No recorded distractions in this period.")
                else DistractionReportContent(report)
            }
        },
        dismissButton = {
            if (history.canClear) TextButton(onClick = { confirmClear = true }) { Text("Clear history") }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } },
    )
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear distraction history?") },
            text = { Text("This removes all recorded distraction statistics, including the current session’s. Study records and rewards stay intact.") },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClear() }) { Text("Clear history") }
            },
        )
    }
}

@Composable
internal fun DistractionReportContent(report: DistractionReport) {
    val manager = LocalContext.current.packageManager
    val ranked = remember(report) { report.topApps }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val total = report.total
        val unit = if (total.visits == 1) "visit" else "visits"
        Text("${total.visits} detected $unit · ${estimateLabel(total.estimatedMillis)} estimated",
            style = MaterialTheme.typography.bodyMedium)
        if (ranked.isNotEmpty()) {
            Text("Most detected apps", style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() })
        }
        ranked.forEach { (name, value) ->
            val label = remember(manager, name) { appLabel(manager, name) }
            Text("$label: ${value.visits} · ${estimateLabel(value.estimatedMillis)}",
                style = MaterialTheme.typography.bodySmall)
        }
        Text("Estimates from selected apps only. They do not measure concentration.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

private fun estimateLabel(millis: Long): String =
    if (millis in 1..999) "<1s" else formatStudyTimeShort(millis / 1_000L)

@Suppress("DEPRECATION")
private fun appLabel(manager: PackageManager, packageName: String): String = try {
    manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0)).toString()
        .lineSequence().first().trim().take(80).ifBlank { packageName }
} catch (_: PackageManager.NameNotFoundException) {
    packageName
}
