package com.amkumirab.solostudying.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.amkumirab.solostudying.domain.insights.DistractionPeriodTotal
import com.amkumirab.solostudying.domain.insights.DistractionTrend
import com.amkumirab.solostudying.domain.session.DistractionTally
import com.amkumirab.solostudying.focus.DistractionHistoryStore
import com.amkumirab.solostudying.ui.theme.NeonBlueAccent
import com.amkumirab.solostudying.ui.theme.TextMuted
import com.amkumirab.solostudying.ui.theme.TextWhite
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs

internal enum class DistractionInterval(val label: String, val match: String) {
    Week("week", "weekday"), Month("month", "date"),
}

@Composable
internal fun DistractionTrendContent(
    report: DistractionTrend,
    interval: DistractionInterval,
    periodStart: LocalDate,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Distraction activity", color = TextWhite, style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() })
        if (report.selected == null && report.previous == null) {
            Text("No saved distraction data for these dates.", color = TextMuted, style = MaterialTheme.typography.bodyMedium)
            Text("History covers up to ${DistractionHistoryStore.RETENTION_DAYS} days. To start recording, open Distraction alerts in Settings.",
                color = TextMuted, style = MaterialTheme.typography.bodySmall)
        } else {
            DistractionPeriodLine("Selected ${interval.label}", report.selected)
            DistractionPeriodLine("Previous ${interval.label}", report.previous)
            val change = report.change
            if (change == null) {
                Text("Not enough data on matching ${interval.match}s to compare.",
                    color = TextMuted, style = MaterialTheme.typography.bodySmall)
            } else {
                val unit = if (change.observedDays == 1) interval.match else "${interval.match}s"
                Text("Compared on ${change.observedDays} matching $unit",
                    color = TextMuted, style = MaterialTheme.typography.bodySmall)
                val visits = change.visitChange
                val count = abs(visits)
                val visitSummary = if (visits == 0) "Same number of detected visits" else
                    "$count ${if (visits > 0) "more" else "fewer"} detected ${visitUnit(count)}"
                val millis = change.estimatedMillisChange
                val timeSummary = if (millis == 0L) "Same estimated time" else
                    "${distractionTime(abs(millis))} ${if (millis > 0L) "more" else "less"} estimated time"
                Text(visitSummary, color = TextWhite, style = MaterialTheme.typography.bodyMedium)
                Text(timeSummary, color = TextWhite, style = MaterialTheme.typography.bodyMedium)
            }
            Text("Only selected apps during monitored sessions. History covers up to ${DistractionHistoryStore.RETENTION_DAYS} days.",
                color = TextMuted, style = MaterialTheme.typography.bodySmall)
            var expanded by rememberSaveable(periodStart.toEpochDay()) { mutableStateOf(false) }
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Hide daily distractions" else "Show daily distractions")
            }
            if (expanded) DistractionDays(report)
        }
    }
}

@Composable
private fun DistractionDays(report: DistractionTrend) {
    val locale = LocalLocale.current.platformLocale
    val dates = remember(locale) { DateTimeFormatter.ofPattern("EEE, d MMM", locale) }
    val label = MaterialTheme.typography.labelMedium
    Text("Days with data in either period. Only pairs with data on both sides count toward the change.",
        color = TextMuted, style = MaterialTheme.typography.bodySmall)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Selected", Modifier.weight(1f), color = NeonBlueAccent, style = label)
        Text("Previous", Modifier.weight(1f), color = TextMuted, style = label)
    }
    report.days.forEach { day ->
        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DistractionDayCell(day.date, day.selected, dates, Modifier.weight(1f))
            DistractionDayCell(day.previousDate, day.previous, dates, Modifier.weight(1f))
        }
    }
}

@Composable
private fun DistractionDayCell(
    date: LocalDate?,
    tally: DistractionTally?,
    dates: DateTimeFormatter,
    modifier: Modifier = Modifier,
) {
    val detail = MaterialTheme.typography.bodySmall
    if (date == null) {
        Text("No matching date", modifier, color = TextMuted, style = detail)
        return
    }
    val summary = if (tally == null) "No data" else
        "${tally.visits} ${visitUnit(tally.visits)} · ${distractionTime(tally.estimatedMillis)}"
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(date.format(dates), color = TextMuted, style = MaterialTheme.typography.labelMedium)
        Text(summary, Modifier.testTag("distraction_day_$date"), color = TextWhite, style = detail)
    }
}

@Composable
private fun DistractionPeriodLine(label: String, period: DistractionPeriodTotal?) {
    val details = if (period == null) "no saved data" else {
        val unit = if (period.observedDays == 1) "day" else "days"
        "${visitCount(period.tally.visits)} · ${distractionTime(period.tally.estimatedMillis)} estimated · ${period.observedDays} $unit with data"
    }
    Text("$label: $details", color = TextWhite, style = MaterialTheme.typography.bodySmall)
}

private fun visitCount(count: Int) = "$count detected ${visitUnit(count)}"

private fun visitUnit(count: Int) = if (count == 1) "visit" else "visits"

private fun distractionTime(millis: Long) =
    if (millis in 1L..999L) "<1s" else formatRecordedStudyDuration(millis / 1_000)
