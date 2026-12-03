package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.Event
import edu.virginia.cs4720.sgw5ne.finalproject.ui.theme.FinalprojectTheme
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/**
 * Full calendar, opened from the calendar card on Profile: a month grid (dots mark days with
 * events, in their category colors), filters for your events and events shared with you,
 * and the selected day's events below. "Categories" manages categories and their sharing.
 */
@Composable
fun CalendarScreen(
    uiState: CalendarUiState,
    onBackClick: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onShowMonth: (YearMonth) -> Unit,
    onTodayClick: () -> Unit,
    onShowMineChange: (Boolean) -> Unit,
    onShowSharedChange: (Boolean) -> Unit,
    onCategoriesClick: () -> Unit,
    onAvailabilityClick: () -> Unit,
    onAddEventClick: () -> Unit,
    onEventClick: (Event) -> Unit,
    modifier: Modifier = Modifier
) {
    val eventsByDay = uiState.eventsByDay
    val dayEvents = eventsByDay[uiState.selectedDate].orEmpty()

    Scaffold(
        modifier = modifier,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddEventClick,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) }, // label says it
                text = { Text(stringResource(R.string.profile_add_event)) },
                modifier = Modifier.fabLabel(stringResource(R.string.profile_add_event)),
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary
            )
        },
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        LazyColumn(
            // Extra bottom padding so the last event can scroll clear of the FAB.
            contentPadding = PaddingValues(bottom = 96.dp),
            modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
            item(key = "header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 16.dp)
                ) {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                    Text(
                        text = stringResource(R.string.calendar_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f).semantics { heading() }
                    )
                    TextButton(onClick = onAvailabilityClick) {
                        Text(stringResource(R.string.calendar_availability))
                    }
                    TextButton(onClick = onCategoriesClick) {
                        Text(stringResource(R.string.calendar_categories))
                    }
                }
            }

            item(key = "filters") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    FilterToggle(stringResource(R.string.calendar_filter_mine), uiState.showMine, onShowMineChange)
                    FilterToggle(stringResource(R.string.calendar_filter_shared), uiState.showShared, onShowSharedChange)
                }
            }

            item(key = "month") {
                MonthGrid(
                    month = uiState.month,
                    selectedDate = uiState.selectedDate,
                    eventsByDay = eventsByDay,
                    onSelectDate = onSelectDate,
                    onShowMonth = onShowMonth,
                    onTodayClick = onTodayClick,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            item(key = "day-header") {
                Text(
                    text = uiState.selectedDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 8.dp)
                        .semantics { heading() }
                )
            }

            if (uiState.errorRes != null) {
                item(key = "error") {
                    Text(
                        text = stringResource(uiState.errorRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            } else if (dayEvents.isEmpty() && !uiState.isLoading) {
                item(key = "day-empty") {
                    Text(
                        text = stringResource(R.string.calendar_nothing_this_day),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            }

            items(dayEvents, key = { "event-${it.id}" }) { event ->
                CalendarEventRow(
                    event = event,
                    // Someone else's shared event has no detail page you can open.
                    onClick = if (event.isShared) null else ({ onEventClick(event) }),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun FilterToggle(label: String, selected: Boolean, onChange: (Boolean) -> Unit) {
    FilterChip(
        selected = selected,
        onClick = { onChange(!selected) },
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.width(FilterChipDefaults.IconSize)) }
        } else null
    )
}

/** Month header with previous / next, weekday labels, and the days of [month]. */
@Composable
private fun MonthGrid(
    month: YearMonth,
    selectedDate: LocalDate,
    eventsByDay: Map<LocalDate, List<Event>>,
    onSelectDate: (LocalDate) -> Unit,
    onShowMonth: (YearMonth) -> Unit,
    onTodayClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Settings → Week starts on (the region's usual day unless changed).
    val weekStart = LocalUserSettings.current.weekStart
    val locale = Locale.getDefault()
    val firstDayOfWeek = remember(weekStart, locale) { weekStart.firstDay(locale) }
    val today = LocalDate.now()

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onShowMonth(month.minusMonths(1)) }) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.calendar_previous_month)
                    )
                }
                Text(
                    text = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                if (month != YearMonth.from(today) || selectedDate != today) {
                    TextButton(onClick = onTodayClick) { Text(stringResource(R.string.calendar_today)) }
                }
                IconButton(onClick = { onShowMonth(month.plusMonths(1)) }) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.calendar_next_month)
                    )
                }
            }

            // Weekday labels, starting on the locale's first day of the week.
            Row(modifier = Modifier.fillMaxWidth()) {
                (0 until 7).forEach { offset ->
                    val day = firstDayOfWeek.plus(offset.toLong())
                    Text(
                        text = day.getDisplayName(TextStyle.NARROW, locale),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))

            // Blank cells before the 1st, then each day, in rows of seven.
            val leadingBlanks = (month.atDay(1).dayOfWeek.value - firstDayOfWeek.value + 7) % 7
            val cells: List<LocalDate?> = List(leadingBlanks) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
            cells.chunked(7).forEach { week ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    week.forEach { date ->
                        Box(modifier = Modifier.weight(1f)) {
                            if (date != null) {
                                DayCell(
                                    date = date,
                                    events = eventsByDay[date].orEmpty(),
                                    isSelected = date == selectedDate,
                                    isToday = date == today,
                                    onClick = { onSelectDate(date) }
                                )
                            }
                        }
                    }
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** One day: its number (filled circle when selected, ring for today) and up to three event dots. */
@Composable
private fun DayCell(
    date: LocalDate,
    events: List<Event>,
    isSelected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit
) {
    val description = buildString {
        append(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)))
        if (events.isNotEmpty()) append(", ").append(
            pluralStringResource(R.plurals.calendar_event_count, events.size, events.size)
        )
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                selected = isSelected
            }
            .padding(top = 4.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(32.dp)
                .aspectRatio(1f)
                .clip(CircleShape)
                .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                .then(
                    if (isToday && !isSelected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    else Modifier
                )
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(3.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            events.take(MAX_DOTS).forEach { ColorDot(eventColor(it), size = 6) }
        }
    }
}

private const val MAX_DOTS = 3

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun CalendarScreenPreview() {
    val today = LocalDate.now()
    val zone = java.time.ZoneId.systemDefault()
    fun at(day: LocalDate, hour: Int) = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
    FinalprojectTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            CalendarScreen(
                uiState = CalendarUiState(
                    myEvents = listOf(
                        Event("1", "Gym", "", "Rec center", "", "7:00 AM", "8:00 AM", isPersonal = true,
                            startMillis = at(today, 7), categoryName = "Fitness", colorIndex = 1),
                        Event("2", "Board game night", "Fun Group 1", "Newcomb Hall", "", "7:00 PM", "9:00 PM",
                            startMillis = at(today, 19)),
                    ),
                    sharedEvents = listOf(
                        Event("3", "Study session", "", "Library", "", "2:00 PM", "4:00 PM", isPersonal = true,
                            startMillis = at(today.plusDays(2), 14), categoryName = "School", colorIndex = 0,
                            isShared = true, ownerName = "alex"),
                    ),
                    isLoading = false,
                ),
                onBackClick = {},
                onSelectDate = {},
                onShowMonth = {},
                onTodayClick = {},
                onShowMineChange = {},
                onShowSharedChange = {},
                onCategoriesClick = {},
                onAvailabilityClick = {},
                onAddEventClick = {},
                onEventClick = {}
            )
        }
    }
}
