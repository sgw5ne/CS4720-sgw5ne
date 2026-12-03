package edu.virginia.cs4720.sgw5ne.finalproject.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Reads and writes the Firestore `events` collection.
 *
 * Document shape (events/{eventId}):
 *   title: String, location: String, startAt: Timestamp, endAt: Timestamp,
 *   groupId: String? and groupName: String? (both null = personal event),
 *   proposerId: uid, memberIds: [uid] (who's going), createdAt: Timestamp
 */
class EventRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val events get() = db.collection(EVENTS)
    private val uid get() = auth.currentUser?.uid

    /** Upcoming events the current user is going to (personal and group): the Profile schedule. */
    fun observeMySchedule(): Flow<List<Event>> =
        observeUpcoming(uid?.let { events.whereArrayContains("memberIds", it) })

    /** Upcoming events in one group, whether or not the current user is going. */
    fun observeGroupEvents(groupId: String): Flow<List<Event>> =
        observeUpcoming(events.whereEqualTo("groupId", groupId))

    /** One event, live. Emits null if it doesn't exist (e.g. it was deleted). */
    fun observeEvent(eventId: String): Flow<Event?> = callbackFlow {
        val registration = events.document(eventId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend(snapshot?.takeIf { it.exists() }?.toEvent())
        }
        awaitClose { registration.remove() }
    }

    /**
     * Creates an event with the current user as organizer and first person going.
     * [group] null = a personal event.
     */
    suspend fun createEvent(title: String, location: String, start: Instant, end: Instant, group: Group?) {
        val uid = uid ?: error("Must be signed in to add an event")
        events.add(
            mapOf(
                "title" to title,
                "location" to location,
                "startAt" to start.toTimestamp(),
                "endAt" to end.toTimestamp(),
                "groupId" to group?.id,
                // Copied onto the event so lists can show it without loading every group.
                "groupName" to group?.name,
                "proposerId" to uid,
                "memberIds" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    /** Adds the current user to the event's going list. */
    suspend fun join(eventId: String) {
        val uid = uid ?: error("Must be signed in")
        events.document(eventId).update("memberIds", FieldValue.arrayUnion(uid)).await()
    }

    /** Removes the current user from the event's going list. */
    suspend fun leave(eventId: String) {
        val uid = uid ?: error("Must be signed in")
        events.document(eventId).update("memberIds", FieldValue.arrayRemove(uid)).await()
    }

    suspend fun delete(eventId: String) {
        events.document(eventId).delete().await()
    }

    /**
     * Live, upcoming (today onward), soonest-first events matching [query].
     * Filtering and sorting happen here rather than in the query, so Firestore doesn't
     * need composite indexes.
     */
    private fun observeUpcoming(query: Query?): Flow<List<Event>> = callbackFlow {
        if (query == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val registration = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            val startOfToday = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val result = snapshot?.documents.orEmpty()
                .mapNotNull { it.toEvent() }
                .filter { it.startMillis >= startOfToday }
                .sortedBy { it.startMillis }
            trySend(result)
        }
        awaitClose { registration.remove() }
    }

    private fun DocumentSnapshot.toEvent(): Event? {
        val title = getString("title") ?: return null
        val startInstant = getTimestamp("startAt")?.toInstant() ?: return null
        val start = startInstant.atZone(ZoneId.systemDefault())
        val end = getTimestamp("endAt")?.toInstant()?.atZone(ZoneId.systemDefault())
        val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) // 12h/24h per the phone's locale
        @Suppress("UNCHECKED_CAST")
        val memberIds = get("memberIds") as? List<String> ?: emptyList()
        val groupId = getString("groupId")
        return Event(
            id = id,
            title = title,
            groupName = getString("groupName").orEmpty(),
            location = getString("location").orEmpty(),
            date = start.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())),
            time = start.format(timeFormat),
            endTime = end?.format(timeFormat).orEmpty(),
            isPersonal = groupId == null,
            groupId = groupId,
            startMillis = startInstant.toEpochMilli(),
            goingCount = memberIds.size,
            isGoing = uid in memberIds,
            isOrganizer = getString("proposerId") == uid,
        )
    }

    private fun Instant.toTimestamp() = Timestamp(epochSecond, nano)
    private fun Timestamp.toInstant(): Instant = Instant.ofEpochSecond(seconds, nanoseconds.toLong())

    companion object {
        const val EVENTS = "events"
        const val MAX_TITLE_LENGTH = 60
        const val MAX_LOCATION_LENGTH = 80
    }
}
