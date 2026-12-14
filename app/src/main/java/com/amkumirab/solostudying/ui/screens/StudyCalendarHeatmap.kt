package com.amkumirab.solostudying.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.amkumirab.solostudying.domain.insights.StudyCalendar
import com.amkumirab.solostudying.domain.insights.studyCalendarLevel
import com.amkumirab.solostudying.ui.theme.InfoContainer
import com.amkumirab.solostudying.ui.theme.NeonBlueAccent
import com.amkumirab.solostudying.ui.theme.SurfaceInteractive
import com.amkumirab.solostudying.ui.theme.TextMuted
import com.amkumirab.solostudying.ui.theme.TextWhite
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

private val cellSize = 26.dp
private val cellGap = 3.dp
private val monthHeight = 24.dp
private val cellShape = RoundedCornerShape(5.dp)

@Composable
internal fun StudyCalendarHeatmap(
    calendar: StudyCalendar,
    selectedDay: LocalDate,
    onSelectDay: (LocalDate) -> Unit,
) {
    val period = calendar.period
    val selectedWeek = period.weekIndex(selectedDay)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (selectedWeek - 2).coerceAtLeast(0))
    val locale = LocalLocale.current.platformLocale
    val dateFormatter = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }

    LaunchedEffect(selectedWeek) {
        val layout = listState.layoutInfo
        val fullyVisible = layout.visibleItemsInfo.any {
            it.index == selectedWeek && it.offset >= layout.viewportStartOffset &&
                it.offset + it.size <= layout.viewportEndOffset
        }
        if (!fullyVisible) listState.scrollToItem((selectedWeek - 2).coerceAtLeast(0))
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Swipe across weeks. Select a day to see its sessions.",
            style = MaterialTheme.typography.bodySmall, color = TextMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(cellGap)) {
                Box(Modifier.height(monthHeight))
                DayOfWeek.entries.forEach { weekday ->
                    Box(Modifier.width(32.dp).height(cellSize), contentAlignment = Alignment.CenterStart) {
                        if (weekday.value % 2 == 1 && weekday != DayOfWeek.SUNDAY) {
                            Text(weekday.getDisplayName(TextStyle.SHORT, locale),
                                maxLines = 1, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                    }
                }
            }
            LazyRow(
                modifier = Modifier.weight(1f).testTag("study_calendar_heatmap"),
                state = listState,
                horizontalArrangement = Arrangement.spacedBy(cellGap),
            ) {
                itemsIndexed(period.weeks, key = { index, _ -> index }) { _, week ->
                    Column(verticalArrangement = Arrangement.spacedBy(cellGap), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.width(cellSize).height(monthHeight), contentAlignment = Alignment.Center) {
                            val monthStart = week.firstOrNull { it?.dayOfMonth == 1 }
                            if (monthStart != null) {
                                Text(monthStart.month.getDisplayName(TextStyle.SHORT, locale),
                                    maxLines = 1, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                        }
                        week.forEach { date ->
                            val base = Modifier.size(cellSize).clip(cellShape)
                            if (date == null || !period.canInspect(date)) {
                                Box(if (date == null) base else base.border(1.dp, SurfaceInteractive, cellShape))
                            } else {
                                val time = calendar.day(date)?.studySeconds ?: 0L
                                Box(
                                    base
                                        .background(calendarLevelColor(studyCalendarLevel(time)))
                                        .then(if (date == selectedDay) Modifier.border(2.dp, TextWhite, cellShape) else Modifier)
                                        .selectable(selected = date == selectedDay, role = Role.Button, onClick = { onSelectDay(date) })
                                        .testTag("study_calendar_day_$date")
                                        .semantics { contentDescription = "${date.format(dateFormatter)}, ${formatRecordedStudyDuration(time)} studied" },
                                )
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf("0", "<30m", "30m+", "1h+", "2h+").forEachIndexed { index, label ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.size(12.dp).background(calendarLevelColor(index), cellShape))
                    Text(label, color = TextMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
    }
}

private fun calendarLevelColor(level: Int): Color = when (level) {
    4 -> NeonBlueAccent
    3 -> lerp(InfoContainer, NeonBlueAccent, 0.62f)
    2 -> lerp(InfoContainer, NeonBlueAccent, 0.39f)
    1 -> lerp(InfoContainer, NeonBlueAccent, 0.2f)
    else -> SurfaceInteractive
}
