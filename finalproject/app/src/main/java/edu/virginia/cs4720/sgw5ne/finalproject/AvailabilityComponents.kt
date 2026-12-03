package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.AvailabilityLevel
import edu.virginia.cs4720.sgw5ne.finalproject.data.BusyInterval
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * How availability looks everywhere: busy is a solid block, flexible a light striped block (so it
 * reads without color too), available a soft green with an outline.
 */
object AvailabilityColors {
    val available = Color(0xFF2E7D32)

    @Composable
    fun busy() = MaterialTheme.colorScheme.primary

    @Composable
    fun track() = MaterialTheme.colorScheme.surfaceVariant
}

@StringRes
fun AvailabilityLevel.labelRes() = when (this) {
    AvailabilityLevel.BUSY -> R.string.availability_level_busy
    AvailabilityLevel.FLEXIBLE -> R.string.availability_level_flexible
    AvailabilityLevel.AVAILABLE -> R.string.availability_level_available
}

@StringRes
fun AvailabilityLevel.descriptionRes() = when (this) {
    AvailabilityLevel.BUSY -> R.string.availability_level_busy_body
    AvailabilityLevel.FLEXIBLE -> R.string.availability_level_flexible_body
    AvailabilityLevel.AVAILABLE -> R.string.availability_level_available_body
}

/** Fills a rectangle in the style for [level]. */
private fun DrawScope.drawLevel(
    level: AvailabilityLevel,
    topLeft: Offset,
    size: Size,
    busy: Color,
) {
    when (level) {
        AvailabilityLevel.BUSY -> drawRect(busy, topLeft, size)
        AvailabilityLevel.FLEXIBLE -> {
            drawRect(busy.copy(alpha = 0.22f), topLeft, size)
            // Diagonal stripes, clipped to the block.
            clipRect(topLeft.x, topLeft.y, topLeft.x + size.width, topLeft.y + size.height) {
                val step = 6.dp.toPx()
                var x = topLeft.x - size.height
                while (x < topLeft.x + size.width) {
                    drawLine(
                        busy.copy(alpha = 0.55f),
                        Offset(x, topLeft.y + size.height),
                        Offset(x + size.height, topLeft.y),
                        strokeWidth = 1.5.dp.toPx()
                    )
                    x += step
                }
            }
        }
        AvailabilityLevel.AVAILABLE -> {
            drawRect(AvailabilityColors.available.copy(alpha = 0.25f), topLeft, size)
            drawRect(
                AvailabilityColors.available,
                topLeft,
                size,
                style = Stroke(width = 1.dp.toPx())
            )
        }
    }
}

/** A small square showing [level]'s style, for lists and the legend. */
@Composable
fun LevelSwatch(level: AvailabilityLevel, modifier: Modifier = Modifier, size: Dp = 16.dp) {
    val busy = AvailabilityColors.busy()
    Canvas(modifier = modifier.size(size).clip(MaterialTheme.shapes.extraSmall)) {
        drawLevel(level, Offset.Zero, this.size, busy)
    }
}

/** Busy / Flexible / Available with their swatches. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AvailabilityLegend(modifier: Modifier = Modifier) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
    ) {
        AvailabilityLevel.entries.forEach { level ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                LevelSwatch(level)
                Text(
                    text = stringResource(level.labelRes()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.offset(x = 6.dp)
                )
            }
        }
    }
}

/**
 * One person's day as a horizontal bar from [dayStart] to [dayEnd] (epoch millis): empty track
 * is free time. Purely visual; callers describe it for screen readers.
 */
@Composable
fun AvailabilityBar(
    intervals: List<BusyInterval>,
    dayStart: Long,
    dayEnd: Long,
    modifier: Modifier = Modifier,
    height: Dp = 22.dp,
) {
    val busy = AvailabilityColors.busy()
    val track = AvailabilityColors.track()
    val gridLine = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier = modifier.fillMaxWidth().height(height).clip(MaterialTheme.shapes.extraSmall)) {
        drawRect(track)
        val span = (dayEnd - dayStart).toFloat()
        // Faint line every 3 hours, matching the axis labels.
        val hours = ((dayEnd - dayStart) / HOUR).toInt()
        for (h in 3 until hours step 3) {
            val x = size.width * (h * HOUR) / span
            drawLine(gridLine, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
        }
        intervals.forEach { interval ->
            val s = interval.startMillis.coerceAtLeast(dayStart)
            val e = interval.endMillis.coerceAtMost(dayEnd)
            if (e <= s) return@forEach
            val left = size.width * (s - dayStart) / span
            val right = size.width * (e - dayStart) / span
            drawLevel(interval.level, Offset(left, 0f), Size(right - left, size.height), busy)
        }
    }
}

/**
 * The "Everyone" row: darker green where more of the group is free (flexible counts half).
 * [freeShare] gives 0..1 for a time; it's sampled every 15 minutes.
 */
@Composable
fun GroupFreeBar(
    dayStart: Long,
    dayEnd: Long,
    freeShare: (Long) -> Float?,
    modifier: Modifier = Modifier,
    height: Dp = 22.dp,
) {
    val track = AvailabilityColors.track()
    val slots = remember(dayStart, dayEnd, freeShare) {
        (dayStart until dayEnd step QUARTER_HOUR).map { freeShare(it) }
    }
    Canvas(modifier = modifier.fillMaxWidth().height(height).clip(MaterialTheme.shapes.extraSmall)) {
        drawRect(track)
        val w = size.width / slots.size
        slots.forEachIndexed { i, share ->
            if (share != null && share > 0f) {
                drawRect(
                    AvailabilityColors.available.copy(alpha = 0.15f + 0.75f * share),
                    Offset(i * w, 0f),
                    Size(w + 0.5f, size.height)
                )
            }
        }
    }
}

/** Hour labels under the bars: every 3 hours from [startHour] to [endHour]. */
@Composable
fun HourAxis(startHour: Int, endHour: Int, modifier: Modifier = Modifier) {
    val format = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    BoxWithConstraints(modifier = modifier.fillMaxWidth().height(18.dp)) {
        val span = endHour - startHour
        for (h in startHour until endHour step 3) {
            Box(modifier = Modifier.offset(x = maxWidth * ((h - startHour).toFloat() / span))) {
                Text(
                    // "9 AM" rather than "9:00 AM" to fit.
                    text = LocalTime.of(h % 24, 0).format(format).replace(":00", ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** A row label + bar, used for each member and for "Everyone". */
@Composable
fun TimelineRow(
    label: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    bar: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (supporting != null) {
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        bar()
    }
}

private const val HOUR = 60L * 60 * 1000
private const val QUARTER_HOUR = 15L * 60 * 1000
