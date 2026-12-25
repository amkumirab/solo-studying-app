package com.amkumirab.solostudying.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.amkumirab.solostudying.domain.insights.InsightRange
import com.amkumirab.solostudying.domain.insights.StudyPatterns
import com.amkumirab.solostudying.ui.theme.DarkCardBorder
import com.amkumirab.solostudying.ui.theme.DarkFantasySurface
import com.amkumirab.solostudying.ui.theme.NeonBlueAccent
import com.amkumirab.solostudying.ui.theme.RpgGold
import com.amkumirab.solostudying.ui.theme.TextMuted
import com.amkumirab.solostudying.ui.theme.TextWhite
import java.time.format.TextStyle
import kotlinx.coroutines.flow.Flow

@Composable
internal fun StudyPatternsDialog(
    range: InsightRange,
    load: (InsightRange) -> Flow<StudyPatterns>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var retry by remember { mutableIntStateOf(0) }
    var showHours by rememberSaveable { mutableStateOf(false) }
    val source = remember(range, load, retry) { load(range) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Study patterns") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(range.dayCount?.let { "Last $it days" } ?: "All time",
                    style = MaterialTheme.typography.labelLarge, color = NeonBlueAccent)
                StudyReportResult(source, onRetry = { retry++ }) { patterns ->
                    if (patterns.sessionCount == 0) {
                        Text("No study time recorded in this range.")
                    } else {
                        PatternHighlights(patterns)
                        PatternBreakdown(patterns, showHours, onSelectHours = { showHours = it })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } },
        modifier = modifier.testTag("study_patterns_dialog"),
        containerColor = DarkFantasySurface,
        titleContentColor = TextWhite,
        textContentColor = TextMuted,
    )
}

@Composable
private fun PatternHighlights(patterns: StudyPatterns) {
    val locale = LocalLocale.current.platformLocale
    val duration = formatRecordedStudyDuration(patterns.maxSeconds)
    val day = patterns.topWeekdays.singleOrNull()
    val hour = patterns.topHours.singleOrNull()
    val count = sessionCountLabel(patterns.maxSaves)
    Column {
        Text("Most time logged", style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
        Text(
            if (day != null) "${day.getDisplayName(TextStyle.FULL, locale)} · $duration"
            else "${patterns.topWeekdays.size} weekdays tied · $duration each",
            color = TextWhite, style = MaterialTheme.typography.titleMedium,
        )
    }
    Column {
        Text("Most sessions saved", style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
        Text(
            if (hour != null) "${hourLabel(hour)} · $count"
            else "${patterns.topHours.size} hours tied · $count each",
            color = TextWhite, style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun PatternBreakdown(patterns: StudyPatterns, hours: Boolean, onSelectHours: (Boolean) -> Unit) {
    val locale = LocalLocale.current.platformLocale
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !hours, onClick = { onSelectHours(false) }, label = { Text("Weekdays") })
        FilterChip(selected = hours, onClick = { onSelectHours(true) }, label = { Text("Hours") })
    }
    if (hours) {
        Text("Local time when sessions were saved, not the hours spent studying.",
            style = MaterialTheme.typography.bodySmall)
        patterns.hourlySaves.forEachIndexed { hour, count ->
            if (count > 0) {
                PatternBar(
                    hourLabel(hour), sessionCountLabel(count), count.toFloat() / patterns.maxSaves,
                    count == patterns.maxSaves, Modifier.testTag("pattern_hour_$hour"),
                )
            }
        }
    } else {
        Text("Study time grouped by the day each session was saved.",
            style = MaterialTheme.typography.bodySmall)
        patterns.weekdaySeconds.forEach { (day, seconds) ->
            PatternBar(
                day.getDisplayName(TextStyle.SHORT, locale), formatRecordedStudyDuration(seconds),
                seconds.toFloat() / patterns.maxSeconds, seconds == patterns.maxSeconds,
                Modifier.testTag("pattern_day_${day.value}"),
            )
        }
    }
}

@Composable
private fun PatternBar(label: String, value: String, fraction: Float, peak: Boolean, modifier: Modifier = Modifier) {
    val tint = if (peak) RpgGold else NeonBlueAccent
    Column(
        modifier.semantics(mergeDescendants = true) { if (peak) stateDescription = "Highest" },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, color = if (peak) tint else TextWhite, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f))
            Text(value, textAlign = TextAlign.End, color = TextWhite, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth().height(4.dp).background(DarkCardBorder, MaterialTheme.shapes.small)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(tint, MaterialTheme.shapes.small))
        }
    }
}

private fun hourLabel(hour: Int): String {
    val number = hour.toString().padStart(2, '0')
    return "$number:00–$number:59"
}

private fun sessionCountLabel(count: Int) = if (count == 1) "1 session" else "$count sessions"
