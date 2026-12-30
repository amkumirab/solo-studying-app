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
import com.amkumirab.solostudying.domain.insights.MonthlyStudyReport
import com.amkumirab.solostudying.domain.insights.consistency
import com.amkumirab.solostudying.ui.theme.TextMuted
import com.amkumirab.solostudying.ui.theme.TextWhite
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun MonthlyStudyReportContent(
    report: MonthlyStudyReport,
    weekdayTargets: List<Int>,
    onSelectMonth: (YearMonth?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val period = report.period
    val month = period.month
    val isCurrentMonth = month == period.currentMonth
    val hasUnmatchedDates = period.comparableDays < period.throughDay.dayOfMonth
    val locale = LocalLocale.current.platformLocale
    val dates = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val months = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }
    val dayNumbers = remember(locale) { DateTimeFormatter.ofPattern("d", locale) }
    val scroll = key(month) { rememberScrollState() }
    Column(
        modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StudyPeriodNavigationRow(
            label = if (isCurrentMonth) "This month" else month.format(months),
            previousLabel = "Previous month",
            nextLabel = "Next month",
            previous = if (month > period.earliestMonth) ({ onSelectMonth(month.minusMonths(1)) }) else null,
            next = if (isCurrentMonth) null else ({
                onSelectMonth(month.plusMonths(1).takeUnless { it == period.currentMonth })
            }),
        )
        StudyReportTotal(
            label = "Selected month",
            range = studyDateRange(month.atDay(1), period.throughDay, dates),
            seconds = report.studySeconds,
            activeDays = report.activeDays,
            modifier = Modifier.testTag("monthly_study_selected_total"),
            highlighted = true,
        )
        if (hasUnmatchedDates) {
            StudyReportTotal(
                label = "Selected month · comparison range",
                range = studyDateRange(month.atDay(1), month.atDay(period.comparableDays), dates),
                seconds = report.comparableStudySeconds,
                activeDays = report.comparableActiveDays,
                modifier = Modifier.testTag("monthly_study_matched_total"),
            )
        }
        StudyReportTotal(
            label = "Previous month",
            range = studyDateRange(period.priorMonth.atDay(1), period.priorThroughDay, dates),
            seconds = report.priorStudySeconds,
            activeDays = report.priorActiveDays,
            modifier = Modifier.testTag("monthly_study_previous_total"),
        )
        val difference = report.changeSeconds
        val comparison = when {
            report.comparableStudySeconds == 0L && report.priorStudySeconds == 0L ->
                "No study recorded in either comparison range."
            difference > 0L -> "${formatRecordedStudyDuration(difference)} more than the previous month"
            difference < 0L -> "${formatRecordedStudyDuration(-difference)} less than the previous month"
            else -> "Same study time as the previous month"
        }
        Text(comparison, color = TextWhite, style = MaterialTheme.typography.bodyMedium)
        val rangeNote = if (period.comparableDays == 1) "Comparison uses the first day of each month."
            else "Comparison uses the first ${period.comparableDays} days of each month."
        Text(rangeNote, color = TextMuted, style = MaterialTheme.typography.bodySmall)

        HorizontalDivider()
        val consistency = remember(report, weekdayTargets) { report.consistency(weekdayTargets) }
        StudyConsistencyContent(consistency, dates)
        HorizontalDivider()
        DistractionTrendContent(report.distractions, DistractionInterval.Month, month.atDay(1))
        HorizontalDivider()
        Text("Daily breakdown", color = TextWhite, style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() })
        if (hasUnmatchedDates) {
            Text("A dash marks a date that does not exist in the previous month.",
                color = TextMuted, style = MaterialTheme.typography.bodySmall)
        }
        StudyReportDayRow("Day", "Selected", "Previous", header = true)
        report.days.forEach { day ->
            StudyReportDayRow(
                day = day.date.format(dayNumbers),
                selected = formatRecordedStudyDuration(day.studySeconds),
                previous = day.priorStudySeconds?.let(::formatRecordedStudyDuration) ?: "—",
                modifier = Modifier.testTag("monthly_study_day_${day.date}"),
            )
        }
    }
}
