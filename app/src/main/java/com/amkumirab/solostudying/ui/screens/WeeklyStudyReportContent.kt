package com.amkumirab.solostudying.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.amkumirab.solostudying.domain.insights.WeeklyStudyReport
import com.amkumirab.solostudying.ui.theme.NeonBlueAccent
import com.amkumirab.solostudying.ui.theme.TextMuted
import com.amkumirab.solostudying.ui.theme.TextWhite
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

@Composable
internal fun WeeklyStudyReportContent(
    report: WeeklyStudyReport,
    onSelectWeek: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val period = report.period
    val week = period.weekStart
    val isCurrentWeek = week == period.currentWeek
    val locale = LocalLocale.current.platformLocale
    val dateFormatter = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    Column(
        modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StudyPeriodNavigationRow(
            label = if (isCurrentWeek) "This week" else "Week of ${week.format(dateFormatter)}",
            previousLabel = "Previous week",
            nextLabel = "Next week",
            previous = if (week > period.earliestWeek) ({ onSelectWeek(week.minusWeeks(1)) }) else null,
            next = if (isCurrentWeek) null else ({
                onSelectWeek(week.plusWeeks(1).takeUnless { it == period.currentWeek })
            }),
        )
        StudyReportTotal(
            label = "Selected week",
            range = studyDateRange(week, period.throughDay, dateFormatter),
            seconds = report.studySeconds,
            activeDays = report.activeDays,
            highlighted = true,
            modifier = Modifier.testTag("weekly_study_selected_total"),
        )
        StudyReportTotal(
            label = "Previous week",
            range = studyDateRange(period.priorWeekStart, period.priorThroughDay, dateFormatter),
            seconds = report.priorStudySeconds,
            activeDays = report.priorActiveDays,
            modifier = Modifier.testTag("weekly_study_previous_total"),
        )
        val difference = report.changeSeconds
        val comparison = when {
            report.studySeconds == 0L && report.priorStudySeconds == 0L -> "No study recorded in either period."
            difference > 0L -> "${formatRecordedStudyDuration(difference)} more than the previous week"
            difference < 0L -> "${formatRecordedStudyDuration(-difference)} less than the previous week"
            else -> "Same study time as the previous week"
        }
        Text(comparison, color = TextWhite, style = MaterialTheme.typography.bodyMedium)
        if (isCurrentWeek) {
            Text("Both totals cover the same weekdays. Today's time may still grow.",
                color = TextMuted, style = MaterialTheme.typography.bodySmall)
        }
        HorizontalDivider()
        Text("Daily breakdown", color = TextWhite, style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() })
        StudyReportDayRow("Day", "Selected", "Previous", header = true)
        report.days.forEach { day ->
            StudyReportDayRow(
                day = day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
                selected = formatRecordedStudyDuration(day.studySeconds),
                previous = formatRecordedStudyDuration(day.priorStudySeconds),
                modifier = Modifier.testTag("weekly_study_day_${day.date}"),
            )
        }
    }
}

@Composable
internal fun StudyReportTotal(
    label: String,
    range: String,
    seconds: Long,
    activeDays: Int,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    val unit = if (activeDays == 1) "active day" else "active days"
    Column {
        Text(label, color = TextWhite, style = MaterialTheme.typography.titleSmall)
        Text(range, color = TextMuted, style = MaterialTheme.typography.bodySmall)
        Text("${formatRecordedStudyDuration(seconds)} · $activeDays $unit",
            color = if (highlighted) NeonBlueAccent else TextWhite,
            style = MaterialTheme.typography.bodyMedium, modifier = modifier)
    }
}

@Composable
internal fun StudyReportDayRow(
    day: String,
    selected: String,
    previous: String,
    modifier: Modifier = Modifier,
    header: Boolean = false,
) {
    val style = if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodySmall
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(day, modifier = Modifier.weight(0.8f), color = TextMuted, style = style)
        Text(selected, modifier = Modifier.weight(1f), color = TextWhite, style = style, textAlign = TextAlign.End)
        Text(previous, modifier = Modifier.weight(1f), color = TextMuted, style = style, textAlign = TextAlign.End)
    }
}

internal fun studyDateRange(start: LocalDate, end: LocalDate, formatter: DateTimeFormatter): String =
    if (start == end) start.format(formatter) else "${start.format(formatter)} – ${end.format(formatter)}"
