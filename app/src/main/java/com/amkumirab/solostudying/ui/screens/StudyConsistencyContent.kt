package com.amkumirab.solostudying.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.amkumirab.solostudying.domain.insights.ConsistencyTotals
import com.amkumirab.solostudying.domain.insights.StudyConsistency
import com.amkumirab.solostudying.ui.theme.NeonBlueAccent
import com.amkumirab.solostudying.ui.theme.TextMuted
import com.amkumirab.solostudying.ui.theme.TextWhite
import java.time.format.DateTimeFormatter

@Composable
internal fun StudyConsistencyContent(
    trend: StudyConsistency,
    dates: DateTimeFormatter,
    modifier: Modifier = Modifier,
) {
    val selected = trend.selected
    val detail = MaterialTheme.typography.bodySmall
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Study consistency", color = TextWhite, style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() })
        if (selected.days == 0) {
            Text("No study history for this period.", color = TextMuted, style = detail)
            return@Column
        }
        trend.partialStart?.let {
            Text("Since your first session on ${it.format(dates)}", color = TextMuted, style = detail)
        }
        Text("Active days: ${selected.activeDays} of ${selected.days} · ${selected.activeRate()}",
            color = TextWhite, style = MaterialTheme.typography.bodyMedium)
        if (selected.goalDays == 0) {
            Text("No daily targets in this period.", color = TextMuted, style = detail)
        } else {
            Text("Daily goals met: ${selected.goalsMet} of ${selected.goalDays} · ${selected.goalRate()}",
                color = NeonBlueAccent, style = MaterialTheme.typography.bodyMedium)
            Text("Uses your current daily targets. Days with a zero target don't count toward goals.",
                color = TextMuted, style = detail)
        }

        val matched = trend.matched
        val prior = trend.previous
        if (matched.days > 0) {
            var expanded by rememberSaveable { mutableStateOf(false) }
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Hide comparison" else "Compare periods")
            }
            if (expanded) {
                val unit = if (matched.days == 1) "day" else "days"
                Text("${matched.days} matching $unit · Previous → Selected", color = TextMuted, style = detail)
                Text("Active days: ${prior.activeRate()} → ${matched.activeRate()}", color = TextWhite, style = detail)
                if (prior.goalDays > 0 || matched.goalDays > 0) {
                    Text("Daily goals: ${prior.goalSummary()} → ${matched.goalSummary()}", color = TextWhite, style = detail)
                }
            }
        }
    }
}

private fun ConsistencyTotals.activeRate() = rateLabel(activeDays, days, activePercent)

private fun ConsistencyTotals.goalRate() = rateLabel(goalsMet, goalDays, goalPercent)

private fun ConsistencyTotals.goalSummary() =
    if (goalDays == 0) "No targets" else "$goalsMet/$goalDays (${goalRate()})"

private fun rateLabel(count: Int, total: Int, percent: Int?): String = when {
    percent == null -> "No targets"
    percent == 0 && count > 0 -> "<1%"
    percent == 100 && count < total -> ">99%"
    else -> "$percent%"
}
