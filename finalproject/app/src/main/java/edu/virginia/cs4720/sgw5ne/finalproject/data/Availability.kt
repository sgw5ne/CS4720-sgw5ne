package edu.virginia.cs4720.sgw5ne.finalproject.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * How available someone is for a stretch of time. Groupmates see the level, never what's behind it
 * (unless it's an event already shared with that group).
 */
enum class AvailabilityLevel(val firestoreValue: String) {
    /** Can't be scheduled: a solid block. Calendar events count as this. */
    BUSY("busy"),
    /** Would rather not, but could move things: a light, striped block. */
    FLEXIBLE("flexible"),
    /** Explicitly free, even over calendar events. */
    AVAILABLE("available");

    companion object {
        fun from(value: String?): AvailabilityLevel? = entries.firstOrNull { it.firestoreValue == value }
    }
}

/**
 * A stretch of time you marked yourself (users/{uid}/blocks/{id}). [note] is private to you.
 * [repeatWeekly]: also the same time every week after [startMillis].
 */
data class AvailabilityBlock(
    val id: String,
    val startMillis: Long,
    val endMillis: Long,
    val level: AvailabilityLevel,
    val repeatWeekly: Boolean = false,
    val note: String = "",
)

/** One non-free stretch in someone's published schedule. [title]: only for events shared with that group. */
data class BusyInterval(
    val startMillis: Long,
    val endMillis: Long,
    val level: AvailabilityLevel,
    val title: String? = null,
)

/** A group member's published schedule (groups/{groupId}/availability/{uid}). */
data class MemberAvailability(
    val uid: String,
    val intervals: List<BusyInterval>,
    /** The published schedule covers this window; outside it, nothing is known. */
    val fromMillis: Long,
    val toMillis: Long,
    val updatedMillis: Long,
)

/** A suggested time for a group event, and how many members are free then. */
data class TimeSuggestion(
    val startMillis: Long,
    val endMillis: Long,
    /** Members with nothing at all then. */
    val freeCount: Int,
    /** Members only "flexible" then: they could make it. */
    val flexibleCount: Int,
    /** Members whose schedules were known for this time. */
    val knownCount: Int,
)

object AvailabilityCalculator {

    /** How far ahead schedules are published. */
    const val WINDOW_DAYS = 56L

    /**
     * Every occurrence of [block] overlapping [from, to): once, or weekly from its start.
     * Weekly repeats keep the same local time across daylight-saving changes.
     */
    fun occurrences(block: AvailabilityBlock, from: Long, to: Long, zone: ZoneId): List<LongRange> {
        if (!block.repeatWeekly) {
            return if (block.endMillis > from && block.startMillis < to) listOf(block.startMillis until block.endMillis)
            else emptyList()
        }
        val start = Instant.ofEpochMilli(block.startMillis).atZone(zone)
        val end = Instant.ofEpochMilli(block.endMillis).atZone(zone)
        // Skip whole weeks before the window instead of walking through them.
        val weeksToSkip = ((from - block.endMillis) / WEEK_MILLIS).coerceAtLeast(0)
        val result = mutableListOf<LongRange>()
        var week = weeksToSkip
        while (true) {
            val s = start.plusWeeks(week).toInstant().toEpochMilli()
            if (s >= to) break
            val e = end.plusWeeks(week).toInstant().toEpochMilli()
            if (e > from) result += s until e
            week++
        }
        return result
    }

    /**
     * What a group sees of you: your [events] (all busy) overlaid by your own [blocks], which win.
     * Where blocks overlap, the stricter one wins (busy, then flexible, then available).
     * An event's title is kept only when that event is already visible to [groupId].
     */
    fun publishedIntervals(
        events: List<Event>,
        blocks: List<AvailabilityBlock>,
        groupId: String,
        from: Long,
        to: Long,
        zone: ZoneId,
    ): List<BusyInterval> {
        data class Piece(val range: LongRange, val level: AvailabilityLevel?, val title: String?)

        val eventPieces = events
            .filter { it.endMillis > it.startMillis && it.endMillis > from && it.startMillis < to }
            .map { event ->
                val visible = event.groupId == groupId || groupId in event.sharedGroupIds
                Piece(event.startMillis until event.endMillis, null, if (visible) event.title else null)
            }
        val blockPieces = blocks.flatMap { block ->
            occurrences(block, from, to, zone).map { Piece(it, block.level, null) }
        }
        val all = eventPieces + blockPieces
        if (all.isEmpty()) return emptyList()

        // Cut the window at every edge, then decide each slice on its own.
        val edges = (all.flatMap { listOf(it.range.first, it.range.last + 1) } + from + to)
            .filter { it in from..to }
            .distinct()
            .sorted()
        val result = mutableListOf<BusyInterval>()
        for (i in 0 until edges.size - 1) {
            val s = edges[i]
            val e = edges[i + 1]
            val covering = all.filter { it.range.first <= s && it.range.last + 1 >= e }
            val blockLevels = covering.mapNotNull { it.level }
            val (level, title) = when {
                AvailabilityLevel.BUSY in blockLevels -> AvailabilityLevel.BUSY to null
                AvailabilityLevel.FLEXIBLE in blockLevels -> AvailabilityLevel.FLEXIBLE to null
                AvailabilityLevel.AVAILABLE in blockLevels -> AvailabilityLevel.AVAILABLE to null
                covering.isNotEmpty() -> AvailabilityLevel.BUSY to
                    covering.mapNotNull { it.title }.distinct().joinToString(", ").ifEmpty { null }
                else -> continue
            }
            val last = result.lastOrNull()
            if (last != null && last.endMillis == s && last.level == level && last.title == title) {
                result[result.lastIndex] = last.copy(endMillis = e)
            } else {
                result += BusyInterval(s, e, level, title)
            }
        }
        return result
    }

    /**
     * Times for a [durationMinutes] event on [dates] when most of the group is free, best first.
     * Tries every half hour between [earliestMinute] and [latestMinute] (minutes after local
     * midnight), skipping anything before [now]. Busy counts against a time; flexible counts
     * half. Suggestions don't overlap each other.
     */
    fun suggestTimes(
        schedules: List<MemberAvailability>,
        dates: List<LocalDate>,
        durationMinutes: Int,
        now: Long,
        zone: ZoneId,
        earliestMinute: Int = 8 * 60,
        latestMinute: Int = 22 * 60,
        stepMinutes: Int = 30,
        limit: Int = 4,
    ): List<TimeSuggestion> {
        if (schedules.isEmpty() || durationMinutes <= 0) return emptyList()
        val candidates = mutableListOf<TimeSuggestion>()
        for (date in dates) {
            var minute = earliestMinute
            while (minute + durationMinutes <= latestMinute) {
                val start = date.atTime(LocalTime.of(minute / 60, minute % 60)).atZone(zone).toInstant().toEpochMilli()
                val end = start + durationMinutes * 60_000L
                minute += stepMinutes
                if (start < now) continue
                var free = 0
                var flexible = 0
                var known = 0
                for (schedule in schedules) {
                    if (start < schedule.fromMillis || end > schedule.toMillis) continue
                    known++
                    val overlapping = schedule.intervals.filter { it.startMillis < end && it.endMillis > start }
                    when {
                        overlapping.any { it.level == AvailabilityLevel.BUSY } -> Unit
                        overlapping.any { it.level == AvailabilityLevel.FLEXIBLE } -> flexible++
                        else -> free++
                    }
                }
                if (known > 0) candidates += TimeSuggestion(start, end, free, flexible, known)
            }
        }
        val ranked = candidates.sortedWith(
            compareByDescending<TimeSuggestion> { it.freeCount * 2 + it.flexibleCount }
                .thenByDescending { it.freeCount }
                .thenBy { it.startMillis }
        )
        val picked = mutableListOf<TimeSuggestion>()
        for (candidate in ranked) {
            if (picked.size == limit) break
            if (candidate.freeCount == 0 && candidate.flexibleCount == 0) break
            if (picked.none { it.startMillis < candidate.endMillis && it.endMillis > candidate.startMillis }) {
                picked += candidate
            }
        }
        return picked
    }

    private const val WEEK_MILLIS = 7L * 24 * 60 * 60 * 1000
}
