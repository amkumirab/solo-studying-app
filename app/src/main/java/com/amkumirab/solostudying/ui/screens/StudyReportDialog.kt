package com.amkumirab.solostudying.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.unit.dp
import com.amkumirab.solostudying.domain.insights.MonthlyStudyReport
import com.amkumirab.solostudying.domain.insights.WeeklyStudyReport
import com.amkumirab.solostudying.ui.theme.DarkFantasySurface
import com.amkumirab.solostudying.ui.theme.TextMuted
import com.amkumirab.solostudying.ui.theme.TextWhite
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow

@Composable
internal fun StudyReportDialog(
    loadWeek: (LocalDate?) -> Flow<WeeklyStudyReport>,
    loadMonth: (YearMonth?) -> Flow<MonthlyStudyReport>,
    onClose: () -> Unit,
) {
    var monthSelected by rememberSaveable { mutableStateOf(false) }
    var requestedWeek by rememberSaveable { mutableStateOf<Long?>(null) }
    var requestedMonth by rememberSaveable { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Study report") },
        text = {
            Column {
                Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !monthSelected,
                        onClick = { monthSelected = false },
                        label = { Text("Week") },
                        modifier = Modifier.testTag("study_report_week"),
                    )
                    FilterChip(
                        selected = monthSelected,
                        onClick = { monthSelected = true },
                        label = { Text("Month") },
                        modifier = Modifier.testTag("study_report_month"),
                    )
                }
                if (monthSelected) {
                    val source = remember(loadMonth, requestedMonth, retry) {
                        loadMonth(requestedMonth?.let(YearMonth::parse))
                    }
                    StudyReportResult(source, onRetry = { retry++ }) { report ->
                        MonthlyStudyReportContent(report, onSelectMonth = { requestedMonth = it?.toString() })
                    }
                } else {
                    val source = remember(loadWeek, requestedWeek, retry) {
                        loadWeek(requestedWeek?.let(LocalDate::ofEpochDay))
                    }
                    StudyReportResult(source, onRetry = { retry++ }) { report ->
                        WeeklyStudyReportContent(report, onSelectWeek = { requestedWeek = it?.toEpochDay() })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } },
        modifier = Modifier.testTag("study_report_dialog"),
        containerColor = DarkFantasySurface,
        titleContentColor = TextWhite,
        textContentColor = TextMuted,
    )
}

@Composable
private fun <T> StudyReportResult(source: Flow<T>, onRetry: () -> Unit, content: @Composable (T) -> Unit) {
    val report = collectStudyReportResult(source)
    when {
        report == null -> Text("Loading study report…")
        report.isFailure -> Column {
            Text("The study report could not be loaded.")
            TextButton(onClick = onRetry) { Text("Retry") }
        }
        else -> content(report.getOrThrow())
    }
}
