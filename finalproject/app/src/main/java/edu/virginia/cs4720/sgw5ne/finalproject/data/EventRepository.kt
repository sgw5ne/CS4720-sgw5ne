package edu.virginia.cs4720.sgw5ne.finalproject.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.time.Instant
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
 * Personal events also carry their category and its sharing, copied from users/{uid}/categories:
 *   categoryId: String?, categoryName: String, categoryColor: Int,
 *   sharedWithFriends: Boolean, sharedGroupIds: [groupId]
 * and a copy in groups/{groupId}/sharedEvents/{eventId} for each shared group (see [mirrorData]),
 * because security rules can only let group members read what sits under the group.
 */
class EventRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val events get() = db.collection(EVENTS)
    private val uid get() = auth.currentUser?.uid

    /** Events the current user is going to (personal and group) that haven't ended yet. */
    fun observeMySchedule(): Flow<List<Event>> =
        observe(uid?.let { events.whereArrayContains("memberIds", it) }, upcomingOnly = true)

    /** Every event the current user is going to, past ones included: their calendar. */
    fun observeMyCalendar(): Flow<List<Event>> =
        observe(uid?.let { events.whereArrayContains("memberIds", it) }, upcomingOnly = false)

    /**
     * Events in one group, whether or not the current user is going: ones that haven't ended
     * yet, or with [upcomingOnly] false, past ones too.
     */
    fun observeGroupEvents(groupId: String, upcomingOnly: Boolean = true): Flow<List<Event>> =
        observe(events.whereEqualTo("groupId", groupId), upcomingOnly)

    /** One event, live. Emits null if it doesn't exist (e.g. it was deleted). */
    fun observeEvent(eventId: String): Flow<Event?> = callbackFlow {
        val registration = events.document(eventId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend(snapshot?.takeIf { it.exists() }?.let { eventFrom(it, uid) })
        }
        awaitClose { registration.remove() }
    }

    /**
     * Creates an event with the current user as organizer and first person going.
     * [group] null = a personal event, optionally in [category] (which decides who it's shared with).
     */
    suspend fun createEvent(
        title: String,
        location: String,
        start: Instant,
        end: Instant,
        group: Group?,
        category: Category? = null,
    ) {
        val uid = uid ?: error("Must be signed in to add an event")
        val ref = events.document()
        val startAt = start.toTimestamp()
        val endAt = end.toTimestamp()
        val data = mutableMapOf<String, Any?>(
            "title" to title,
            "location" to location,
            "startAt" to startAt,
            "endAt" to endAt,
            "groupId" to group?.id,
            // Copied onto the event so lists can show it without loading every group.
            "groupName" to group?.name,
            "proposerId" to uid,
            "memberIds" to listOf(uid),
            "createdAt" to FieldValue.serverTimestamp(),
        )
        val batch = db.batch()
        if (group == null) {
            data += categoryFields(category)
            val sharedGroupIds = category?.sharedGroupIds.orEmpty()
            if (sharedGroupIds.isNotEmpty()) {
                val ownerName = myUsername(uid)
                sharedGroupIds.forEach { groupId ->
                    batch.set(
                        sharedEventRef(groupId, ref.id),
                        mirrorData(uid, ownerName, title, location, startAt, endAt, category)
                    )
                }
            }
        }
        batch.set(ref, data)
        batch.commit().await()
    }

    /**
     * The organizer changes an event's details. Personal events also take [category] (null =
     * none), which decides who it's shared with: copies in groups no longer shared with are
     * removed, and the rest are rewritten. A group event's group can't change.
     */
    suspend fun updateEvent(
        eventId: String,
        title: String,
        location: String,
        start: Instant,
        end: Instant,
        category: Category?,
    ) {
        val uid = uid ?: error("Must be signed in")
        val ref = events.document(eventId)
        val snapshot = ref.get().await()
        val startAt = start.toTimestamp()
        val endAt = end.toTimestamp()
        val details = mutableMapOf<String, Any?>(
            "title" to title,
            "location" to location,
            "startAt" to startAt,
            "endAt" to endAt,
        )
        val batch = db.batch()
        if (snapshot.getString("groupId") == null) {
            details += categoryFields(category)
            val oldGroups = (snapshot.get("sharedGroupIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            val newGroups = category?.sharedGroupIds.orEmpty()
            (oldGroups - newGroups.toSet()).forEach { batch.delete(sharedEventRef(it, eventId)) }
            if (newGroups.isNotEmpty()) {
                val ownerName = myUsername(uid)
                newGroups.forEach { groupId ->
                    batch.set(
                        sharedEventRef(groupId, eventId),
                        mirrorData(uid, ownerName, title, location, startAt, endAt, category)
                    )
                }
            }
        }
        batch.update(ref, details)
        batch.commit().await()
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

    /** Deletes the event and the copies of it shared to groups. */
    suspend fun delete(eventId: String) {
        val ref = events.document(eventId)
        val snapshot = ref.get().await()
        @Suppress("UNCHECKED_CAST")
        val sharedGroupIds = snapshot.get("sharedGroupIds") as? List<String> ?: emptyList()
        // Group events can have photos: they go in the batch with the event (while the rules can still see it).
        val mediaDocs = if (snapshot.getString("groupId") != null) EventMediaRepository(auth, db).allPhotoDocs(eventId)
        else emptyList()
        val batch = db.batch()
        mediaDocs.forEach { batch.delete(it) }
        sharedGroupIds.forEach { batch.delete(sharedEventRef(it, eventId)) }
        batch.delete(ref)
        batch.commit().await()
    }

    private suspend fun myUsername(uid: String): String =
        db.collection(AuthRepository.USERS).document(uid).get().await().getString("username").orEmpty()

    private fun sharedEventRef(groupId: String, eventId: String) =
        db.collection(GroupRepository.GROUPS).document(groupId).collection(SHARED_EVENTS).document(eventId)

    /**
     * Live events matching [query], soonest first ([upcomingOnly]: only ones that haven't ended).
     * The cut-off is checked when Firestore sends an update; screens that stay open use
     * [hasEnded] with [minuteTicker] to drop events as they end.
     * Filtering and sorting happen here rather than in the query, so Firestore doesn't
     * need composite indexes.
     */
    private fun observe(query: Query?, upcomingOnly: Boolean): Flow<List<Event>> = callbackFlow {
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
            val now = System.currentTimeMillis()
            val result = snapshot?.documents.orEmpty()
                .mapNotNull { eventFrom(it, uid) }
                .filter { !upcomingOnly || !it.hasEnded(now) }
                .sortedBy { it.startMillis }
            trySend(result)
        }
        awaitClose { registration.remove() }
    }

    companion object {
        /** Emits the time now, then again every minute, so lists can drop events as they end. */
        fun minuteTicker(): Flow<Long> = flow {
            while (true) {
                emit(System.currentTimeMillis())
                delay(60_000)
            }
        }

        const val EVENTS = "events"
        /** groups/{groupId}/sharedEvents/{eventId}: copies of personal events shared with a group. */
        const val SHARED_EVENTS = "sharedEvents"
        const val MAX_TITLE_LENGTH = 60
        const val MAX_LOCATION_LENGTH = 80

        /** The category fields stored on a personal event. [category] null = uncategorized, private. */
        fun categoryFields(category: Category?): Map<String, Any?> = mapOf(
            "categoryId" to category?.id,
            "categoryName" to category?.name.orEmpty(),
            "categoryColor" to (category?.colorIndex ?: 0),
            "sharedWithFriends" to (category?.shareWithFriends ?: false),
            "sharedGroupIds" to category?.sharedGroupIds.orEmpty(),
        )

        /** The copy of a personal event stored under each group it's shared with. */
        fun mirrorData(
            ownerId: String,
            ownerName: String,
            title: String,
            location: String,
            startAt: Timestamp,
            endAt: Timestamp,
            category: Category?,
        ): Map<String, Any> = mapOf(
            "ownerId" to ownerId,
            "ownerName" to ownerName,
            "title" to title,
            "location" to location,
            "startAt" to startAt,
            "endAt" to endAt,
            "categoryName" to category?.name.orEmpty(),
            "categoryColor" to (category?.colorIndex ?: 0),
        )

        /**
         * Builds an [Event] from an `events` document, or from a shared copy under a group
         * ([isShared] = true, where the owner is in `ownerId`/`ownerName`).
         */
        fun eventFrom(doc: DocumentSnapshot, myUid: String?, isShared: Boolean = false): Event? {
            val title = doc.getString("title") ?: return null
            val startInstant = doc.getTimestamp("startAt")?.toInstant() ?: return null
            val endInstant = doc.getTimestamp("endAt")?.toInstant()
            val start = startInstant.atZone(ZoneId.systemDefault())
            val end = endInstant?.atZone(ZoneId.systemDefault())
            val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) // 12h/24h per the phone's locale
            @Suppress("UNCHECKED_CAST")
            val memberIds = doc.get("memberIds") as? List<String> ?: emptyList()
            val groupId = doc.getString("groupId")
            val categoryName = doc.getString("categoryName").orEmpty()
            val hasCategory = if (isShared) categoryName.isNotEmpty() else doc.getString("categoryId") != null
            return Event(
                id = doc.id,
                title = title,
                groupName = doc.getString("groupName").orEmpty(),
                location = doc.getString("location").orEmpty(),
                date = start.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())),
                time = start.format(timeFormat),
                endTime = end?.format(timeFormat).orEmpty(),
                isPersonal = groupId == null,
                groupId = groupId,
                startMillis = startInstant.toEpochMilli(),
                endMillis = endInstant?.toEpochMilli() ?: startInstant.toEpochMilli(),
                goingCount = memberIds.size,
                isGoing = myUid in memberIds,
                isOrganizer = doc.getString(if (isShared) "ownerId" else "proposerId") == myUid,
                categoryId = doc.getString("categoryId"),
                categoryName = categoryName,
                colorIndex = if (hasCategory) doc.getLong("categoryColor")?.toInt() ?: 0 else null,
                isShared = isShared,
                ownerName = doc.getString("ownerName").orEmpty(),
                sharedGroupIds = (doc.get("sharedGroupIds") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            )
        }

        private fun Instant.toTimestamp() = Timestamp(epochSecond, nano)
        private fun Timestamp.toInstant(): Instant = Instant.ofEpochSecond(seconds, nanoseconds.toLong())
    }
}
