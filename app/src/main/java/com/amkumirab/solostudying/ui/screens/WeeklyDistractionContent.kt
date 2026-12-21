package com.amkumirab.solostudying.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.amkumirab.solostudying.domain.insights.DistractionPeriodTotal
import com.amkumirab.solostudying.domain.insights.WeeklyDistractionReport
import com.amkumirab.solostudying.ui.theme.TextMuted
import com.amkumirab.solostudying.ui.theme.TextWhite
import kotlin.math.abs

@Composable
internal fun WeeklyDistractionContent(report: WeeklyDistractionReport, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Distraction activity", color = TextWhite, style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() })
        if (report.selected == null && report.previous == null) {
            Text("No monitored sessions in either period.", color = TextMuted, style = MaterialTheme.typography.bodyMedium)
            Text("To collect data for future sessions, enable Record distraction statistics in Distraction alerts.",
                color = TextMuted, style = MaterialTheme.typography.bodySmall)
        } else {
            DistractionPeriodLine("Selected week", report.selected)
            DistractionPeriodLine("Previous week", report.previous)
            val change = report.change
            if (change == null) {
                Text("Not enough data on matching weekdays to compare.",
                    color = TextMuted, style = MaterialTheme.typography.bodySmall)
            } else {
                val unit = if (change.observedDays == 1) "weekday" else "weekdays"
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
            Text("Estimates from selected apps during monitored study sessions only.",
                color = TextMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun DistractionPeriodLine(label: String, period: DistractionPeriodTotal?) {
    val details = if (period == null) "no monitored sessions" else {
        val unit = if (period.observedDays == 1) "day" else "days"
        "${visitCount(period.tally.visits)} · ${distractionTime(period.tally.estimatedMillis)} estimated · ${period.observedDays} $unit with data"
    }
    Text("$label: $details", color = TextWhite, style = MaterialTheme.typography.bodySmall)
}

private fun visitCount(count: Int) = "$count detected ${visitUnit(count)}"

private fun visitUnit(count: Int) = if (count == 1) "visit" else "visits"

private fun distractionTime(millis: Long) =
    if (millis in 1L..999L) "<1s" else formatRecordedStudyDuration(millis / 1_000)
