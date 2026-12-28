package com.amkumirab.solostudying.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.amkumirab.solostudying.domain.insights.YearlyStudyReport
import com.amkumirab.solostudying.domain.insights.consistency
import com.amkumirab.solostudying.ui.theme.TextMuted
import com.amkumirab.solostudying.ui.theme.TextWhite
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun YearlyStudyReportContent(
    report: YearlyStudyReport,
    weekdayTargets: List<Int>,
    onSelectYear: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selected = report.selected
    val period = selected.period
    val year = period.year
    val currentYear = period.today.year
    val locale = LocalLocale.current.platformLocale
    val dates = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val months = remember(locale) { DateTimeFormatter.ofPattern("LLL", locale) }
    val scroll = key(year) { rememberScrollState() }
    Column(
        modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StudyPeriodNavigationRow(
            label = if (year == currentYear) "This year" else year.toString(),
            previousLabel = "Previous year",
            nextLabel = "Next year",
            previous = if (year > selected.earliestYear) ({ onSelectYear(year - 1) }) else null,
            next = if (year == currentYear) null else ({
                onSelectYear((year + 1).takeUnless { it == currentYear })
            }),
        )
        StudyReportTotal(
            label = "Selected year",
            range = studyDateRange(period.firstDay, period.lastInspectableDay, dates),
            seconds = selected.studySeconds,
            activeDays = selected.activeDays,
            modifier = Modifier.testTag("yearly_study_selected_total"),
            highlighted = true,
        )
        report.previous?.let { prior ->
            StudyReportTotal(
                label = "Previous year",
                range = studyDateRange(prior.period.firstDay, prior.period.lastInspectableDay, dates),
                seconds = prior.studySeconds,
                activeDays = prior.activeDays,
                modifier = Modifier.testTag("yearly_study_previous_total"),
            )
        }
        val difference = report.changeSeconds
        val comparison = when {
            difference == null -> "No study recorded for the same dates in ${year - 1}."
            difference > 0L -> "${formatRecordedStudyDuration(difference)} more than the previous year"
            difference < 0L -> "${formatRecordedStudyDuration(-difference)} less than the previous year"
            else -> "Same study time as the previous year"
        }
        Text(comparison, color = TextWhite, style = MaterialTheme.typography.bodyMedium)
        report.excludedDate?.let { date ->
            val extra = formatRecordedStudyDuration(report.excludedSeconds)
            Text(
                "Totals include $extra on ${date.format(dates)}. The comparison skips this date.",
                color = TextMuted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("yearly_study_leap_note"),
            )
        }

        HorizontalDivider()
        val consistency = remember(report, weekdayTargets) { report.consistency(weekdayTargets) }
        StudyConsistencyContent(consistency, dates)
        HorizontalDivider()
        Text("Monthly breakdown", color = TextWhite, style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() })
        StudyReportDayRow("Month", year.toString(), (year - 1).toString(), header = true)
        report.months.forEach { row ->
            StudyReportDayRow(
                day = row.month.format(months),
                selected = formatRecordedStudyDuration(row.studySeconds),
                previous = row.priorStudySeconds?.let(::formatRecordedStudyDuration) ?: "—",
                modifier = Modifier.testTag("yearly_study_month_${row.month.monthValue}"),
            )
        }
    }
}
