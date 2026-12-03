package edu.virginia.cs4720.sgw5ne.finalproject.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class AvailabilityCalculatorTest {
    private val zone = ZoneId.of("America/New_York")
    private val day = LocalDate.of(2026, 12, 7) // a Monday
    private fun at(hour: Int, minute: Int = 0, date: LocalDate = day) =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
    private val from = at(0)
    private val to = at(0, date = day.plusDays(14))

    private fun event(id: String, start: Long, end: Long, groupId: String? = null, shared: List<String> = emptyList()) =
        Event(id, "Event $id", "", "", "", "", groupId = groupId, startMillis = start, endMillis = end, sharedGroupIds = shared)

    @Test
    fun eventsAreBusyAndHideTitlesFromOtherGroups() {
        val result = AvailabilityCalculator.publishedIntervals(
            listOf(event("a", at(9), at(10)), event("b", at(11), at(12), groupId = "g1"), event("c", at(13), at(14), shared = listOf("g1"))),
            emptyList(), "g1", from, to, zone
        )
        assertEquals(3, result.size)
        assertTrue(result.all { it.level == AvailabilityLevel.BUSY })
        assertNull(result[0].title)
        assertEquals("Event b", result[1].title)
        assertEquals("Event c", result[2].title)
    }

    @Test
    fun blocksOverrideEventsAndStricterBlockWins() {
        val events = listOf(event("a", at(9), at(12)))
        val blocks = listOf(
            AvailabilityBlock("x", at(10), at(11), AvailabilityLevel.AVAILABLE),
            AvailabilityBlock("y", at(10, 30), at(13), AvailabilityLevel.FLEXIBLE),
        )
        val result = AvailabilityCalculator.publishedIntervals(events, blocks, "g", from, to, zone)
        assertEquals(
            listOf(
                BusyInterval(at(9), at(10), AvailabilityLevel.BUSY),
                BusyInterval(at(10), at(10, 30), AvailabilityLevel.AVAILABLE),
                BusyInterval(at(10, 30), at(13), AvailabilityLevel.FLEXIBLE),
            ),
            result
        )
    }

    @Test
    fun weeklyBlocksRepeatInsideWindowOnly() {
        val block = AvailabilityBlock("w", at(9, date = day.minusWeeks(3)), at(10, date = day.minusWeeks(3)), AvailabilityLevel.BUSY, repeatWeekly = true)
        val occurrences = AvailabilityCalculator.occurrences(block, from, to, zone)
        assertEquals(listOf(at(9), at(9, date = day.plusWeeks(1))), occurrences.map { it.first })
    }

    @Test
    fun suggestsTimeWhenMostAreFree() {
        fun member(uid: String, vararg busy: Pair<Long, Long>) = MemberAvailability(
            uid, busy.map { BusyInterval(it.first, it.second, AvailabilityLevel.BUSY) }, from, to, 0L
        )
        val schedules = listOf(
            member("a", at(8) to at(12)),
            member("b", at(8) to at(11)),
            member("c"),
        )
        val best = AvailabilityCalculator.suggestTimes(schedules, listOf(day), 60, now = from, zone = zone).first()
        assertEquals(at(12), best.startMillis)
        assertEquals(3, best.freeCount)
        assertEquals(3, best.knownCount)
    }
}
