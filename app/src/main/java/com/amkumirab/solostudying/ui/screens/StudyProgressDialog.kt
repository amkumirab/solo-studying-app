package com.amkumirab.solostudying.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.amkumirab.solostudying.domain.insights.InsightRange
import com.amkumirab.solostudying.domain.insights.SkillProgress
import com.amkumirab.solostudying.domain.insights.SubjectProgress
import com.amkumirab.solostudying.domain.insights.TimeTarget
import com.amkumirab.solostudying.ui.theme.DarkCardBorder
import com.amkumirab.solostudying.ui.theme.DarkFantasySurface
import com.amkumirab.solostudying.ui.theme.NeonBlueAccent
import com.amkumirab.solostudying.ui.theme.RpgGold
import com.amkumirab.solostudying.ui.theme.TextMuted
import com.amkumirab.solostudying.ui.theme.TextWhite
import kotlinx.coroutines.flow.Flow

@Composable
internal fun StudyProgressDialog(
    range: InsightRange,
    loadSubjects: (InsightRange) -> Flow<List<SubjectProgress>>,
    loadSkills: () -> Flow<List<SkillProgress>>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showSkills by rememberSaveable { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Study progress") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !showSkills, onClick = { showSkills = false }, label = { Text("Subjects") })
                    FilterChip(selected = showSkills, onClick = { showSkills = true }, label = { Text("Skills") })
                }
                if (showSkills) {
                    val source = remember(loadSkills, retry) { loadSkills() }
                    StudyReportResult(source, onRetry = { retry++ }) { SkillList(it) }
                } else {
                    val source = remember(range, loadSubjects, retry) { loadSubjects(range) }
                    StudyReportResult(source, onRetry = { retry++ }) { SubjectList(range, it) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } },
        modifier = modifier.testTag("study_progress_dialog"),
        containerColor = DarkFantasySurface,
        titleContentColor = TextWhite,
        textContentColor = TextMuted,
    )
}

@Composable
private fun SubjectList(range: InsightRange, subjects: List<SubjectProgress>) {
    val titleCounts = remember(subjects) { subjects.groupingBy { it.name }.eachCount() }
    LazyColumn(
        Modifier.fillMaxWidth().heightIn(max = 440.dp).testTag("subject_progress_list"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("period") {
            val label = range.dayCount?.let { "Last $it days vs. previous $it days" } ?: "All time"
            Text(label, color = NeonBlueAccent, style = MaterialTheme.typography.labelLarge)
        }
        if (subjects.isEmpty()) {
            item("empty") {
                Text(if (range == InsightRange.AllTime) "No study time recorded yet." else "No study recorded in either period.")
            }
        }
        items(subjects, key = { it.key }) { subject ->
            val title = when {
                subject.isFreeStudy && !subject.name.endsWith("Free Study", ignoreCase = true) ->
                    "${subject.name} · Free study"
                subject.goalId != null && titleCounts[subject.name] != 1 -> "${subject.name} · Goal #${subject.goalId}"
                else -> subject.name
            }
            ProgressEntry(title) {
                val sessions = if (subject.sessionCount == 1) "1 session" else "${subject.sessionCount} sessions"
                Text("${formatRecordedStudyDuration(subject.seconds)} · $sessions", color = TextWhite)
                subject.previousSeconds?.let { previous ->
                    Text(subjectComparison(subject.seconds, previous), style = MaterialTheme.typography.bodySmall)
                }
                subject.target?.let { target ->
                    TargetProgress(
                        target,
                        label = "Goal",
                        status = if (target.reached) "Time target reached"
                            else "${formatRecordedStudyDuration(target.remainingSeconds)} left",
                    )
                }
            }
        }
    }
}

private fun subjectComparison(seconds: Long, previous: Long): String {
    if (previous == 0L) return "No study in the previous period"
    val change = when {
        seconds > previous -> "${formatRecordedStudyDuration(seconds - previous)} more"
        seconds < previous -> "${formatRecordedStudyDuration(previous - seconds)} less"
        else -> "No change"
    }
    return "Previous: ${formatRecordedStudyDuration(previous)} · $change"
}

@Composable
private fun SkillList(skills: List<SkillProgress>) {
    if (skills.isEmpty()) {
        Text("Add a skill in Profile → Skills to track your progress.")
        return
    }
    LazyColumn(
        Modifier.fillMaxWidth().heightIn(max = 440.dp).testTag("skill_progress_list"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("summary") {
            val mastered = skills.count { it.mastered }
            Text("All time · $mastered of ${skills.size} mastered", color = NeonBlueAccent,
                style = MaterialTheme.typography.labelLarge)
            Text("Skills closest to mastery appear first.", style = MaterialTheme.typography.bodySmall)
        }
        items(skills, key = { it.id }) { skill ->
            ProgressEntry(skill.name) {
                val status = when {
                    skill.mastered -> "Mastered"
                    skill.target.targetSeconds <= 0 -> "No target"
                    else -> "${formatRecordedStudyDuration(skill.target.remainingSeconds)} to mastery"
                }
                TargetProgress(skill.target, label = "Trained", status = status)
            }
        }
    }
}

@Composable
private fun ProgressEntry(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        HorizontalDivider(color = DarkCardBorder)
        Text(title, modifier = Modifier.semantics { heading() }, color = TextWhite,
            style = MaterialTheme.typography.titleSmall)
        content()
    }
}

@Composable
private fun TargetProgress(target: TimeTarget, label: String, status: String) {
    val total = formatRecordedStudyDuration(target.spentSeconds)
    val color = if (target.reached) RpgGold else NeonBlueAccent
    if (target.targetSeconds > 0) {
        Text("$label: $total of ${formatRecordedStudyDuration(target.targetSeconds)}",
            style = MaterialTheme.typography.bodySmall)
        LinearProgressIndicator(
            progress = { target.fraction }, modifier = Modifier.fillMaxWidth(),
            color = color, trackColor = DarkCardBorder,
        )
    } else {
        Text("$label: $total", style = MaterialTheme.typography.bodySmall)
    }
    Text(status, style = MaterialTheme.typography.labelLarge, color = color)
}
