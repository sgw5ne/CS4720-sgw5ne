package edu.virginia.cs4720.sgw5ne.finalproject.data

/**
 * What the UI needs to show an event. Built from the Firestore `events` collection
 * by [EventRepository] (or from another user's shared calendar by [SharedCalendarRepository]);
 * date/time are already formatted for display.
 */
data class Event(
    val id: String,
    val title: String,
    val groupName: String,
    val location: String,
    val date: String,
    val time: String,
    val endTime: String = "",
    /** e.g. "Public" or "Private - approval required". */
    val visibility: String = "",
    /** True while the current user's request to join is waiting on the organizer. */
    val isPendingApproval: Boolean = false,
    /** A personal event (no group), only on the creator's own schedule. */
    val isPersonal: Boolean = false,
    val groupId: String? = null,
    /** Start time in epoch millis, for sorting and placing on the calendar. */
    val startMillis: Long = 0L,
    /** End time in epoch millis. */
    val endMillis: Long = 0L,
    /** How many people are going (the event's memberIds). */
    val goingCount: Int = 0,
    /** The current user is going (in memberIds). */
    val isGoing: Boolean = false,
    /** The current user created this event. */
    val isOrganizer: Boolean = false,
    /** Personal events: the owner's category, if any. */
    val categoryId: String? = null,
    val categoryName: String = "",
    /** Category color (palette index); null = no category. */
    val colorIndex: Int? = null,
    /** Someone else's event that they shared with you through a category. */
    val isShared: Boolean = false,
    /** For shared events: whose calendar it's from. */
    val ownerName: String = "",
    /** Personal events: groups its category shares it with. */
    val sharedGroupIds: List<String> = emptyList(),
) {
    /** Over: its end time has passed (an event without an end time is over once it starts). */
    fun hasEnded(now: Long = System.currentTimeMillis()) = maxOf(endMillis, startMillis) <= now
}
