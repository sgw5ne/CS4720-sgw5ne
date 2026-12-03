package edu.virginia.cs4720.sgw5ne.finalproject

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.AvailabilityLevel
import edu.virginia.cs4720.sgw5ne.finalproject.data.BusyInterval
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The hours each day's bars cover. */
private const val FIRST_HOUR = 6
private const val LAST_HOUR = 24

/**
 * When's everyone free: one day at a time, a bar per member (solid = busy, striped = flexible,
 * green = marked available, empty = free) and an "Everyone" bar that's greener where more
 * people are free. Tap a member for their times that day. Only levels are shown, never what
 * someone's doing, except events already shared with this group.
 */
@Composable
fun GroupAvailabilityScreen(
    uiState: GroupAvailabilityUiState,
    onBackClick: () -> Unit,
    onShowDate: (LocalDate) -> Unit,
    onEditMineClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val zone = remember { ZoneId.systemDefault() }
    val date = uiState.date
    val dayStart = date.atTime(FIRST_HOUR, 0).atZone(zone).toInstant().toEpochMilli()
    val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    var detailsFor by rememberSaveable { mutableStateOf<String?>(null) }

    val known = uiState.members.mapNotNull { it.schedule }
    val freeShare: (Long) -> Float? = remember(known, dayStart) {
        { t ->
            val end = t + 15 * 60 * 1000L
            val covering = known.filter { t >= it.fromMillis && end <= it.toMillis }
            if (covering.isEmpty()) null
            else covering.sumOf { schedule ->
                val levels = schedule.intervals.filter { it.startMillis < end && it.endMillis > t }.map { it.level }
                when {
                    AvailabilityLevel.BUSY in levels -> 0.0
                    AvailabilityLevel.FLEXIBLE in levels -> 0.5
                    else -> 1.0
                }
            }.toFloat() / covering.size
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 16.dp)) {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.group_availability_title),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = uiState.groupName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        item(key = "day") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { onShowDate(date.minusDays(1)) }, enabled = date.isAfter(LocalDate.now())) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.group_availability_previous_day)
                    )
                }
                Text(
                    text = date.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (date != LocalDate.now()) {
                    TextButton(onClick = { onShowDate(LocalDate.now()) }) { Text(stringResource(R.string.calendar_today)) }
                }
                IconButton(onClick = { onShowDate(date.plusDays(1)) }) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.group_availability_next_day)
                    )
                }
            }
        }

        item(key = "legend") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AvailabilityLegend()
                Text(
                    text = stringResource(R.string.group_availability_privacy),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when {
            uiState.isLoading -> item(key = "loading") {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(32.dp)) {
                    CircularProgressIndicator()
                }
            }
            uiState.errorRes != null -> item(key = "error") {
                Text(stringResource(uiState.errorRes), color = MaterialTheme.colorScheme.error)
            }
            else -> {
                item(key = "everyone") {
                    TimelineRow(
                        label = stringResource(R.string.group_availability_everyone),
                        supporting = stringResource(R.string.group_availability_everyone_hint)
                    ) {
                        GroupFreeBar(dayStart, dayEnd, freeShare)
                    }
                }
                item(key = "axis") { HourAxis(FIRST_HOUR, LAST_HOUR) }
                items(uiState.members, key = { it.uid }) { member ->
                    val name = if (member.isMe) stringResource(R.string.group_availability_you, member.username)
                    else member.username.ifBlank { stringResource(R.string.event_media_someone) }
                    val schedule = member.schedule
                    if (schedule == null || dayEnd <= schedule.fromMillis || dayStart >= schedule.toMillis) {
                        TimelineRow(label = name, supporting = stringResource(R.string.group_availability_not_shared)) {
                            AvailabilityBar(emptyList(), dayStart, dayEnd, height = 6.dp)
                        }
                    } else {
                        TimelineRow(
                            label = name,
                            supporting = updatedText(schedule.updatedMillis),
                            modifier = Modifier.clickable(
                                onClickLabel = stringResource(R.string.group_availability_show_times)
                            ) { detailsFor = member.uid }
                        ) {
                            AvailabilityBar(schedule.intervals, dayStart, dayEnd)
                        }
                    }
                }
                item(key = "edit-mine") {
                    OutlinedButton(onClick = onEditMineClick, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text(stringResource(R.string.group_availability_edit_mine))
                    }
                }
            }
        }
    }

    uiState.members.firstOrNull { it.uid == detailsFor }?.let { member ->
        MemberDaySheet(
            name = member.username,
            intervals = member.schedule?.intervals.orEmpty(),
            dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli(),
            dayEnd = dayEnd,
            onDismiss = { detailsFor = null }
        )
    }
}

/** "Updated 3 days ago" only when it's getting old enough to matter. */
@Composable
private fun updatedText(updatedMillis: Long): String? {
    val age = System.currentTimeMillis() - updatedMillis
    return if (age < DateUtils.DAY_IN_MILLIS) null
    else stringResource(R.string.group_availability_updated, DateUtils.getRelativeTimeSpanString(updatedMillis).toString())
}

/** A member's busy, flexible and available times for the whole day, as text. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MemberDaySheet(
    name: String,
    intervals: List<BusyInterval>,
    dayStart: Long,
    dayEnd: Long,
    onDismiss: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val time = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    val today = intervals.filter { it.endMillis > dayStart && it.startMillis < dayEnd }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp).semantics { heading() }
            )
            if (today.isEmpty()) {
                Text(
                    text = stringResource(R.string.group_availability_free_all_day),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(24.dp)
                )
            }
            today.forEach { interval ->
                val s = Instant.ofEpochMilli(interval.startMillis.coerceAtLeast(dayStart)).atZone(zone).format(time)
                val e = Instant.ofEpochMilli(interval.endMillis.coerceAtMost(dayEnd)).atZone(zone).format(time)
                val level = stringResource(interval.level.labelRes())
                ListItem(
                    leadingContent = { LevelSwatch(interval.level, size = 20.dp) },
                    headlineContent = { Text(stringResource(R.string.profile_time_range, s, e)) },
                    supportingContent = { Text(if (interval.title != null) "$level · ${interval.title}" else level) }
                )
            }
        }
    }
}
