package edu.virginia.cs4720.sgw5ne.finalproject.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * The current user's calendar categories (users/{uid}/categories/{id}).
 *
 * A category's sharing is copied onto each of its events, and each event gets a copy under
 * every group it's shared with. So saving or deleting a category also rewrites its events
 * and those copies, keeping who-can-see-what in step with the category.
 */
class CategoryRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val uid get() = auth.currentUser?.uid

    private fun categories(uid: String) =
        db.collection(AuthRepository.USERS).document(uid).collection(CATEGORIES)

    /** Your categories, alphabetically, live. */
    fun observeCategories(): Flow<List<Category>> = callbackFlow {
        val me = uid
        if (me == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val registration = categories(me).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend(snapshot?.documents.orEmpty().mapNotNull { it.toCategory() }.sortedBy { it.name.lowercase() })
        }
        awaitClose { registration.remove() }
    }

    /**
     * Creates ([category] id blank) or updates a category, then brings its events' sharing
     * up to date. Returns the category's id.
     */
    suspend fun save(category: Category): String {
        val me = uid ?: error("Must be signed in")
        val ref = if (category.id.isBlank()) categories(me).document() else categories(me).document(category.id)
        val saved = category.copy(id = ref.id)
        ref.set(
            mapOf(
                "name" to saved.name,
                "colorIndex" to saved.colorIndex,
                "shareWithFriends" to saved.shareWithFriends,
                "sharedGroupIds" to saved.sharedGroupIds,
            )
        ).await()
        if (category.id.isNotBlank()) syncEvents(me, saved.id, saved)
        return saved.id
    }

    /** Deletes a category. Its events stay on your calendar, uncategorized and private again. */
    suspend fun delete(category: Category) {
        val me = uid ?: error("Must be signed in")
        syncEvents(me, category.id, null)
        categories(me).document(category.id).delete().await()
    }

    /**
     * Rewrites every personal event in category [categoryId] to match [category]
     * (null = the category is gone): its copied fields, and its copies under groups.
     */
    private suspend fun syncEvents(me: String, categoryId: String, category: Category?) {
        val events = db.collection(EventRepository.EVENTS)
            .whereArrayContains("memberIds", me)
            .get().await().documents
            .filter { it.getString("proposerId") == me && it.getString("groupId") == null }
            .filter { it.getString("categoryId") == categoryId }
        if (events.isEmpty()) return

        val newGroupIds = category?.sharedGroupIds.orEmpty()
        val ownerName = if (newGroupIds.isEmpty()) "" else
            db.collection(AuthRepository.USERS).document(me).get().await().getString("username").orEmpty()

        val writes = mutableListOf<(WriteBatch) -> Unit>()
        events.forEach { event ->
            @Suppress("UNCHECKED_CAST")
            val oldGroupIds = event.get("sharedGroupIds") as? List<String> ?: emptyList()
            // Groups no longer shared with lose their copy (before the event stops listing them).
            (oldGroupIds - newGroupIds.toSet()).forEach { groupId ->
                writes += { it.delete(sharedEventRef(groupId, event.id)) }
            }
            writes += { it.update(event.reference, EventRepository.categoryFields(category)) }
            // Groups still or newly shared with get a fresh copy (name or color may have changed).
            newGroupIds.forEach { groupId ->
                val data = mirrorOf(event, me, ownerName, category) ?: return@forEach
                writes += { it.set(sharedEventRef(groupId, event.id), data) }
            }
        }
        // Firestore allows at most 500 writes per batch.
        writes.chunked(MAX_BATCH_WRITES).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { it(batch) }
            batch.commit().await()
        }
    }

    private fun mirrorOf(event: DocumentSnapshot, me: String, ownerName: String, category: Category?): Map<String, Any>? {
        val startAt: Timestamp = event.getTimestamp("startAt") ?: return null
        val endAt: Timestamp = event.getTimestamp("endAt") ?: return null
        return EventRepository.mirrorData(
            ownerId = me,
            ownerName = ownerName,
            title = event.getString("title").orEmpty(),
            location = event.getString("location").orEmpty(),
            startAt = startAt,
            endAt = endAt,
            category = category,
        )
    }

    private fun sharedEventRef(groupId: String, eventId: String): DocumentReference =
        db.collection(GroupRepository.GROUPS).document(groupId)
            .collection(EventRepository.SHARED_EVENTS).document(eventId)

    private fun DocumentSnapshot.toCategory(): Category? {
        val name = getString("name") ?: return null
        @Suppress("UNCHECKED_CAST")
        return Category(
            id = id,
            name = name,
            colorIndex = getLong("colorIndex")?.toInt() ?: 0,
            shareWithFriends = getBoolean("shareWithFriends") ?: false,
            sharedGroupIds = get("sharedGroupIds") as? List<String> ?: emptyList(),
        )
    }

    companion object {
        const val CATEGORIES = "categories"
        const val MAX_NAME_LENGTH = 30
        const val MAX_SHARED_GROUPS = 10
        private const val MAX_BATCH_WRITES = 450
    }
}
