package com.amkumirab.solostudying.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amkumirab.solostudying.data.entity.UserProfileEntity
import com.amkumirab.solostudying.domain.insights.InsightBucket
import com.amkumirab.solostudying.domain.insights.InsightRange
import com.amkumirab.solostudying.domain.insights.StudyInsights
import com.amkumirab.solostudying.domain.insights.StudyPatterns
import com.amkumirab.solostudying.ui.theme.DarkCardBorder
import com.amkumirab.solostudying.ui.theme.DarkFantasySurface
import com.amkumirab.solostudying.ui.theme.NeonBlueAccent
import com.amkumirab.solostudying.ui.theme.RpgEmerald
import com.amkumirab.solostudying.ui.theme.RpgGold
import com.amkumirab.solostudying.ui.theme.TextMuted
import com.amkumirab.solostudying.ui.theme.TextWhite
import com.amkumirab.solostudying.ui.viewmodel.StatusViewModel
import kotlinx.coroutines.flow.Flow

private enum class StudyInsightsDetail { Calendar, Report }

@Composable
internal fun StudyInsightsSection(
    profile: UserProfileEntity,
    status: StatusViewModel,
) {
    var detail by rememberSaveable { mutableStateOf<StudyInsightsDetail?>(null) }
    var progressRange by rememberSaveable { mutableStateOf<InsightRange?>(null) }
    val targets = remember(profile.scheduleWeekdayMinutes, profile.scheduleMinutesPerDay) {
        profile.scheduleWeekdayMinutes.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .takeIf { it.size == 7 }
            ?: List(7) { profile.scheduleMinutesPerDay }
    }
    StudyInsightsCard(
        onOpenCalendar = { detail = StudyInsightsDetail.Calendar },
        onOpenReport = { detail = StudyInsightsDetail.Report },
        loadPatterns = status::studyPatterns,
        onOpenProgress = { progressRange = it },
    ) { range ->
        val source = remember(status, range, targets) { status.studyInsights(range, targets) }
        key(source) { source.collectAsStateWithLifecycle(initialValue = null).value }
    }
    progressRange?.let { range ->
        StudyProgressDialog(
            range = range,
            loadSubjects = status::subjectProgress,
            loadSkills = status::skillProgress,
            onClose = { progressRange = null },
        )
    }
    when (detail) {
        StudyInsightsDetail.Calendar -> StudyCalendarDialog(status, onClose = { detail = null })
        StudyInsightsDetail.Report -> StudyReportDialog(
            weekdayTargets = targets,
            loadWeek = status::weeklyStudyReport,
            loadMonth = status::monthlyStudyReport,
            loadYear = status::yearlyStudyReport,
            onClose = { detail = null },
        )
        null -> Unit
    }
}

@Composable
internal fun StudyInsightsCard(
    onOpenCalendar: (() -> Unit)? = null,
    onOpenReport: (() -> Unit)? = null,
    loadPatterns: ((InsightRange) -> Flow<StudyPatterns>)? = null,
    onOpenProgress: ((InsightRange) -> Unit)? = null,
    insightsForRange: @Composable (InsightRange) -> StudyInsights?,
) {
    var selectedRange by rememberSaveable { mutableStateOf(InsightRange.Last7Days) }
    var showPatterns by rememberSaveable { mutableStateOf(false) }
    val insights = insightsForRange(selectedRange)

    if (showPatterns && loadPatterns != null) {
        StudyPatternsDialog(selectedRange, loadPatterns, onClose = { showPatterns = false })
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("study_insights_card")
            .semantics { isTraversalGroup = true },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.AutoGraph,
                contentDescription = null,
                tint = NeonBlueAccent,
            )
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    text = "STUDY INSIGHTS",
                    color = NeonBlueAccent,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = "Recorded study time and progress toward your targets",
                    color = TextMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (onOpenCalendar != null || onOpenReport != null || loadPatterns != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onOpenCalendar != null) {
                    TextButton(onClick = onOpenCalendar, modifier = Modifier.testTag("open_study_calendar")) {
                        Text("Study calendar")
                    }
                }
                if (onOpenReport != null) {
                    TextButton(onClick = onOpenReport, modifier = Modifier.testTag("open_study_report")) {
                        Text("Study report")
                    }
                }
                if (loadPatterns != null) {
                    TextButton(onClick = { showPatterns = true }, modifier = Modifier.testTag("open_study_patterns")) {
                        Text("Patterns")
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            InsightRange.entries.forEach { range ->
                val isSelected = selectedRange == range
                Button(
                    onClick = { selectedRange = range },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("insights_range_${range.name}")
                        .semantics {
                            selected = isSelected
                            stateDescription = if (isSelected) "Selected" else "Not selected"
                            contentDescription = "Show ${range.displayName.lowercase()} insights"
                        },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) NeonBlueAccent else Color(0xFF171C2A),
                        contentColor = if (isSelected) Color.Black else TextWhite,
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp),
                ) {
                    Text(range.displayName, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = DarkFantasySurface),
            border = BorderStroke(1.dp, DarkCardBorder),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                if (insights == null) {
                    Text(
                        text = "Loading study insights…",
                        color = TextMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    InsightChart(insights = insights)
                    Spacer(Modifier.height(14.dp))
                    InsightMetrics(insights = insights)

                    Spacer(Modifier.height(14.dp))
                    InsightHighlights(insights = insights)
                }
                if (onOpenProgress != null) {
                    TextButton(
                        onClick = { onOpenProgress(selectedRange) },
                        modifier = Modifier.fillMaxWidth().testTag("open_study_progress"),
                    ) {
                        Text("Subjects & skills")
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightChart(insights: StudyInsights) {
    val percent = insights.targetCompletionPercent
    val hasTarget = insights.targetSeconds > 0
    val metTarget = hasTarget && insights.totalStudySeconds >= insights.targetSeconds
    val (targetLabel, targetDescription) = when {
        !hasTarget -> "NO TARGET SET" to "No target set"
        percent == 0 && insights.totalStudySeconds > 0 ->
            "<1% OF TARGET" to "Less than 1 percent of target completed"
        percent == 100 && !metTarget ->
            ">99% OF TARGET" to "Over 99 percent of target completed"
        else -> "$percent% OF TARGET" to "$percent percent of target completed"
    }
    val chartDescription = if (insights.buckets.isEmpty()) {
        "No chart data"
    } else {
        val unit = when {
            insights.range != InsightRange.AllTime -> "days"
            insights.buckets.size == 1 -> "month"
            else -> "months"
        }
        "${insights.buckets.size} $unit of study history. $targetDescription"
    }

    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("STUDY TIME", color = TextWhite, fontWeight = FontWeight.Black, fontSize = 11.sp)
            Text(
                targetLabel,
                color = when {
                    !hasTarget -> TextMuted
                    metTarget -> RpgEmerald
                    else -> RpgGold
                },
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(142.dp)
                .testTag("insights_chart")
                .semantics { contentDescription = chartDescription },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            items(insights.buckets) { bucket ->
                InsightBar(bucket = bucket)
            }
        }
    }
}

@Composable
private fun InsightBar(bucket: InsightBucket) {
    val target = bucket.targetSeconds.coerceAtLeast(1L)
    val progress = (bucket.studySeconds.toFloat() / target).coerceIn(0f, 1f)
    val minutes = bucket.studySeconds / 60L
    val targetLabel = if (bucket.targetSeconds > 0) "${bucket.targetSeconds / 60L} minute target" else "no target"
    val metTarget = bucket.targetSeconds > 0L && bucket.studySeconds >= bucket.targetSeconds

    Column(
        modifier = Modifier
            .width(38.dp)
            .semantics {
                contentDescription = "${bucket.label}: ${formatRecordedStudyDuration(bucket.studySeconds)} studied, $targetLabel"
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = when {
                minutes > 0 -> "${minutes}m"
                bucket.studySeconds > 0 -> "${bucket.studySeconds}s"
                else -> "–"
            },
            color = if (bucket.studySeconds > 0) TextWhite else TextMuted,
            fontSize = 9.sp,
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(96.dp)
                .background(Color(0xFF0A0D15), RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(progress)
                    .background(
                        if (metTarget) RpgEmerald else NeonBlueAccent,
                        RoundedCornerShape(6.dp),
                    ),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = bucket.label,
            color = TextMuted,
            fontSize = 8.sp,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}

@Composable
private fun InsightMetrics(insights: StudyInsights) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        InsightMetric("TOTAL", formatRecordedStudyDuration(insights.totalStudySeconds), Modifier.weight(1f))
        InsightMetric("SESSIONS", insights.sessionCount.toString(), Modifier.weight(1f))
    }
    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        InsightMetric("PER SESSION", formatRecordedStudyDuration(insights.averageSessionSeconds), Modifier.weight(1f))
        InsightMetric("LOOT", "+${insights.totalXp} XP / +${insights.totalGold} G", Modifier.weight(1f))
    }
}

@Composable
private fun InsightMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(Color(0xFF171C2A), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, color = TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Text(
            value,
            color = TextWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun InsightHighlights(insights: StudyInsights) {
    val current = insights.activity
    val previous = insights.previousActivity?.takeIf { it.activeDays > 0 }
    val days = insights.range.dayCount
    val detail = MaterialTheme.typography.bodySmall
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (current.activeDays == 0) {
            if (days != null && previous != null) {
                Text("No study time recorded in the last $days days.", color = TextMuted, style = detail)
                val unit = if (previous.activeDays == 1) "active day" else "active days"
                Text("Previous $days days: ${formatRecordedStudyDuration(previous.seconds)} · ${previous.activeDays} $unit",
                    color = TextWhite, style = detail)
            } else {
                Text("No study time recorded in this range.", color = TextMuted, style = detail)
            }
            return@Column
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (days != null && previous != null) {
                Text(studyTimeChange(current.seconds - previous.seconds, insights.comparisonPercent, days),
                    color = NeonBlueAccent, style = MaterialTheme.typography.titleSmall)
            } else if (days != null) {
                Text("No study time recorded in the previous $days days.", color = TextMuted, style = detail)
            }
            val priorDays = previous?.let { " (previously ${it.activeDays})" }.orEmpty()
            Text("Active days: ${current.activeDays}$priorDays", color = TextWhite, style = detail)
            current.secondsPerActiveDay?.let { seconds ->
                val priorTime = previous?.secondsPerActiveDay?.let {
                    " (previously ${formatRecordedStudyDuration(it)})"
                }.orEmpty()
                Text("Per active day: ${formatRecordedStudyDuration(seconds)}$priorTime", color = TextMuted, style = detail)
            }
        }
        insights.bestDayLabel?.let { label ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = RpgGold)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Peak day: $label · ${formatRecordedStudyDuration(insights.bestDaySeconds)}",
                    color = TextWhite,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        insights.topSubject?.let { subject ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = NeonBlueAccent)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Top subject: $subject · ${formatRecordedStudyDuration(insights.topSubjectSeconds)}",
                    color = TextWhite,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun studyTimeChange(seconds: Long, percent: Int?, days: Int): String {
    val change = when {
        seconds > 0 -> "${formatRecordedStudyDuration(seconds)} more than"
        seconds < 0 -> "${formatRecordedStudyDuration(-seconds)} less than"
        else -> "Same study time as"
    }
    val suffix = when {
        percent == null || percent == 0 || percent == -100 -> ""
        percent > 0 -> " (+$percent%)"
        else -> " ($percent%)"
    }
    return "$change the previous $days days$suffix"
}
