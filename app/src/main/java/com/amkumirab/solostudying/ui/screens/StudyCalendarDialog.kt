package com.amkumirab.solostudying.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amkumirab.solostudying.data.entity.StudySessionEntity
import com.amkumirab.solostudying.domain.insights.StudyCalendar
import com.amkumirab.solostudying.ui.theme.DarkFantasySurface
import com.amkumirab.solostudying.ui.theme.TextMuted
import com.amkumirab.solostudying.ui.theme.TextWhite
import com.amkumirab.solostudying.ui.viewmodel.StatusViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

@Composable
internal fun StudyCalendarDialog(status: StatusViewModel, onClose: () -> Unit) {
    var requestedYear by rememberSaveable { mutableStateOf<Int?>(null) }
    var selectedEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    val source = remember(status, requestedYear, retry) { status.studyCalendar(requestedYear) }
    val calendar = collectStudyReportResult(source)

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Study calendar") },
        text = {
            when {
                calendar == null -> Text("Loading study calendar…")
                calendar.isFailure -> Column {
                    Text("The study calendar could not be loaded.")
                    TextButton(onClick = { retry++ }) { Text("Retry") }
                }
                else -> {
                    val loaded = calendar.getOrThrow()
                    val period = loaded.period
                    val selected = selectedEpochDay?.let(LocalDate::ofEpochDay)
                        ?.takeIf(period::canInspect) ?: period.lastInspectableDay
                    val days = remember(status, period, selected, retry) {
                        status.studyCalendarSessions(period, selected)
                    }
                    StudyCalendarContent(
                        calendar = loaded,
                        selectedDay = selected,
                        sessions = collectStudyReportResult(days),
                        onSelectDay = { selectedEpochDay = it.toEpochDay() },
                        onSelectYear = {
                            selectedEpochDay = null
                            requestedYear = it
                        },
                        onRetry = { retry++ },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } },
        modifier = Modifier.testTag("study_calendar_dialog"),
        containerColor = DarkFantasySurface,
        titleContentColor = TextWhite,
        textContentColor = TextMuted,
    )
}

@Composable
internal fun <T> collectStudyReportResult(source: Flow<T>): Result<T>? {
    val results = remember(source) { source.map { Result.success(it) }.catch { emit(Result.failure(it)) } }
    return key(results) { results.collectAsStateWithLifecycle(initialValue = null).value }
}

@Composable
internal fun StudyCalendarContent(
    calendar: StudyCalendar,
    selectedDay: LocalDate,
    sessions: Result<List<StudySessionEntity>>?,
    onSelectDay: (LocalDate) -> Unit,
    onSelectYear: (Int) -> Unit,
    onRetry: () -> Unit = {},
) {
    val period = calendar.period
    val year = period.year
    val locale = LocalLocale.current.platformLocale
    val dateFormatter = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 540.dp).testTag("study_calendar_content"),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        item("year") {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                StudyPeriodNavigationRow(
                    label = year.toString(),
                    previousLabel = "Previous year",
                    nextLabel = "Next year",
                    previous = if (year > calendar.earliestYear) ({ onSelectYear(year - 1) }) else null,
                    next = if (year < period.today.year) ({ onSelectYear(year + 1) }) else null,
                )
                val unit = if (calendar.activeDays == 1) "active day" else "active days"
                Text("${formatRecordedStudyDuration(calendar.studySeconds)} studied · ${calendar.activeDays} $unit")
            }
        }
        item("heatmap") {
            key(year) { StudyCalendarHeatmap(calendar, selectedDay, onSelectDay) }
        }
        item("day") {
            Column {
                HorizontalDivider()
                StudyPeriodNavigationRow(
                    label = selectedDay.format(dateFormatter),
                    previousLabel = "Previous day",
                    nextLabel = "Next day",
                    previous = if (selectedDay > period.firstDay) ({ onSelectDay(selectedDay.minusDays(1)) }) else null,
                    next = if (selectedDay < period.lastInspectableDay) ({ onSelectDay(selectedDay.plusDays(1)) }) else null,
                )
                val totals = calendar.day(selectedDay)
                val count = totals?.sessionCount ?: 0
                val unit = if (count == 1) "session" else "sessions"
                Text("${formatRecordedStudyDuration(totals?.studySeconds ?: 0)} studied · $count $unit",
                    modifier = Modifier.testTag("study_calendar_day_total"))
            }
        }
        when {
            sessions == null -> item { Text("Loading sessions…") }
            sessions.isFailure -> item {
                Column {
                    Text("The sessions for this day could not be loaded.")
                    TextButton(onClick = onRetry) { Text("Retry") }
                }
            }
            sessions.getOrThrow().isEmpty() -> item { Text("No sessions recorded on this day.") }
            else -> items(sessions.getOrThrow(), key = { it.id }) { session ->
                CalendarSessionRow(session, period.zoneId)
            }
        }
    }
}

@Composable
internal fun StudyPeriodNavigationRow(
    label: String,
    previousLabel: String,
    nextLabel: String,
    previous: (() -> Unit)?,
    next: (() -> Unit)?,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { previous?.invoke() }, enabled = previous != null) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = previousLabel)
        }
        Text(label, color = TextWhite, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
        IconButton(onClick = { next?.invoke() }, enabled = next != null) {
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = nextLabel)
        }
    }
}

@Composable
private fun CalendarSessionRow(session: StudySessionEntity, zoneId: ZoneId) {
    val locale = LocalLocale.current.platformLocale
    val time = remember(session.timestamp, zoneId, locale) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(locale)
            .format(Instant.ofEpochMilli(session.timestamp).atZone(zoneId))
    }
    Column(Modifier.fillMaxWidth()) {
        Text(session.bossName?.takeIf { it.isNotBlank() } ?: if (session.isFreeStudy) "Free study" else "Study session",
            color = TextWhite, style = MaterialTheme.typography.bodyMedium)
        Text("$time · ${formatRecordedStudyDuration(session.durationSeconds)}",
            color = TextMuted, style = MaterialTheme.typography.bodySmall)
    }
}

internal fun formatRecordedStudyDuration(value: Long): String {
    val seconds = value.coerceAtLeast(0)
    val hours = seconds / 3_600
    val minutes = seconds / 60 % 60
    val remainder = seconds % 60
    return listOfNotNull(
        "${hours}h".takeIf { hours > 0 },
        "${minutes}m".takeIf { minutes > 0 },
        "${remainder}s".takeIf { remainder > 0 || seconds == 0L },
    ).joinToString(" ")
}
