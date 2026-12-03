package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.Event

/**
 * Category colors. Mid-tone so they read as dots and bars on both light and dark surfaces;
 * the category name is always shown in text too, so color is never the only cue.
 * Stored by index (users/{uid}/categories colorIndex); the rules allow 0 until [size] - 1.
 */
object CategoryColors {
    val all = listOf(
        Color(0xFF1E88E5), // blue
        Color(0xFF43A047), // green
        Color(0xFFE53935), // red
        Color(0xFFFB8C00), // orange
        Color(0xFF8E24AA), // purple
        Color(0xFF00897B), // teal
        Color(0xFFD81B60), // pink
        Color(0xFF6D4C41), // brown
    )

    fun of(index: Int): Color = all[index.mod(all.size)]
}

/**
 * The color an event is marked with on the calendar: its category's color, or the theme's
 * primary color for group events, or a neutral outline for uncategorized personal events.
 */
@Composable
fun eventColor(event: Event): Color = when {
    event.colorIndex != null -> CategoryColors.of(event.colorIndex)
    !event.isPersonal -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.outline
}

/** A small filled circle in [color]. Decorative: the row it's in names the category. */
@Composable
fun ColorDot(color: Color, modifier: Modifier = Modifier, size: Int = 8) {
    Box(modifier = modifier.size(size.dp).clip(CircleShape).background(color))
}

/**
 * One event on a calendar day: a color bar, the title, the time range, and a line saying
 * where it's from (category, group, or whose shared calendar). [onClick] null = not tappable.
 */
@Composable
fun CalendarEventRow(event: Event, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val content: @Composable () -> Unit = {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .fillMaxHeight()
                    .background(eventColor(event), RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp))
            )
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (event.endTime.isBlank()) event.time
                        else stringResource(R.string.profile_time_range, event.time, event.endTime),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val source = eventSourceText(event)
                val details = listOfNotNull(source.ifBlank { null }, event.location.ifBlank { null })
                    .joinToString(" · ")
                if (details.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = details,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    if (onClick != null) {
        Card(onClick = onClick, colors = colors, modifier = modifier.fillMaxWidth()) { content() }
    } else {
        Card(colors = colors, modifier = modifier.fillMaxWidth()) { content() }
    }
}

/** "Work", "Fun Group 1", "Personal", or "@alex · Gym" for someone else's shared event. */
@Composable
private fun eventSourceText(event: Event): String {
    val label = when {
        event.categoryName.isNotBlank() -> event.categoryName
        !event.isPersonal || (event.isShared && event.groupName.isNotBlank()) -> event.groupName
        event.isShared -> ""
        else -> stringResource(R.string.event_personal)
    }
    return if (event.isShared && event.ownerName.isNotBlank()) {
        listOf(stringResource(R.string.profile_handle, event.ownerName), label)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
    } else {
        label
    }
}

/** Space between event rows in day lists. */
val CalendarRowSpacing = Arrangement.spacedBy(8.dp)
