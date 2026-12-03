package edu.virginia.cs4720.sgw5ne.finalproject.data

/**
 * What the UI needs to show an event. Built from the Firestore `events` collection
 * by [EventRepository]; date/time are already formatted for display.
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
    /** Start time in epoch millis, for sorting. */
    val startMillis: Long = 0L,
    /** How many people are going (the event's memberIds). */
    val goingCount: Int = 0,
    /** The current user is going (in memberIds). */
    val isGoing: Boolean = false,
    /** The current user created this event. */
    val isOrganizer: Boolean = false,
)
