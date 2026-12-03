package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.AvailabilityCalculator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Suggested times for a group event: when most members are free, from their published schedules.
 * Uses the chosen length (or an hour) and the chosen date (or the next week). Tapping one fills
 * in the date and times.
 */
@Composable
fun SuggestedTimes(
    uiState: AddEventUiState,
    dateUtcMillis: Long?,
    startMinute: Int?,
    endMinute: Int?,
    enabled: Boolean,
    onPick: (dateUtcMillis: Long, startMinute: Int, endMinute: Int) -> Unit,
    onSeeAvailabilityClick: () -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val duration = if (startMinute != null && endMinute != null && endMinute > startMinute) endMinute - startMinute
    else DEFAULT_MINUTES
    val pickedDate = dateUtcMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
    val today = LocalDate.now()
    val suggestions = remember(uiState.schedules, pickedDate, duration, today) {
        val dates = pickedDate?.let { listOf(it) } ?: (0L until SEARCH_DAYS).map { today.plusDays(it) }
        AvailabilityCalculator.suggestTimes(uiState.schedules, dates, duration, System.currentTimeMillis(), zone)
    }
    val time = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    val day = remember { DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.suggest_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            TextButton(onClick = onSeeAvailabilityClick) { Text(stringResource(R.string.suggest_see_all)) }
        }
        Text(
            text = if (pickedDate == null) stringResource(R.string.suggest_scope_week, duration)
            else stringResource(R.string.suggest_scope_day, duration, pickedDate.format(day)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        when {
            uiState.schedules.isEmpty() -> Note(stringResource(R.string.suggest_no_schedules))
            suggestions.isEmpty() -> Note(stringResource(R.string.suggest_none))
            else -> suggestions.forEach { suggestion ->
                val start = Instant.ofEpochMilli(suggestion.startMillis).atZone(zone)
                val end = Instant.ofEpochMilli(suggestion.endMillis).atZone(zone)
                val startMin = start.hour * 60 + start.minute
                val endMin = end.hour * 60 + end.minute
                val dateMillis = start.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                val isChosen = dateUtcMillis == dateMillis && startMinute == startMin && endMinute == endMin
                OutlinedCard(
                    onClick = { onPick(dateMillis, startMin, endMin) },
                    enabled = enabled,
                    border = if (isChosen) BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                    else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().semantics { selected = isChosen }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(start.format(day), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(R.string.profile_time_range, start.format(time), end.format(time)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                stringResource(R.string.suggest_free_count, suggestion.freeCount, suggestion.knownCount),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (suggestion.flexibleCount > 0) {
                                Text(
                                    pluralStringResource(R.plurals.suggest_flexible_count, suggestion.flexibleCount, suggestion.flexibleCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        val missing = uiState.groupMemberCount - uiState.schedules.size
        if (uiState.schedules.isNotEmpty() && missing > 0) {
            Note(pluralStringResource(R.plurals.suggest_missing, missing, missing))
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private const val DEFAULT_MINUTES = 60
private const val SEARCH_DAYS = 7L
