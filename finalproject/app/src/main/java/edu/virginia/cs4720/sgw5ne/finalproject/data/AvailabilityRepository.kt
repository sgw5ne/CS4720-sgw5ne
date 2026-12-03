package edu.virginia.cs4720.sgw5ne.finalproject.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Date

/**
 * Availability: blocks you mark yourself, and the busy/free schedule each member publishes to
 * their groups.
 *
 *   users/{uid}/blocks/{blockId}: startAt, endAt (Timestamps), level ("busy" | "flexible" |
 *       "available"), repeatWeekly (Boolean), note (String, private). Only you can read them.
 *   groups/{groupId}/availability/{uid}: from, to (epoch millis: the window it covers),
 *       blocks: [{s, e (epoch millis), l (level), t (title, only for events shared with this
 *       group)}], updatedAt. Group members can read it; only you write yours.
 *
 * The published schedule is worked out on your phone (see AvailabilitySyncViewModel), because
 * groupmates can't read your personal events, only what you choose to publish from them.
 */
class AvailabilityRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    private val uid get() = auth.currentUser?.uid

    private fun blocks(uid: String) = db.collection(AuthRepository.USERS).document(uid).collection(BLOCKS)

    private fun published(groupId: String) =
        db.collection(GroupRepository.GROUPS).document(groupId).collection(AVAILABILITY)

    /** Your own blocks, soonest first. */
    fun observeBlocks(): Flow<List<AvailabilityBlock>> = callbackFlow {
        val me = uid
        if (me == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val registration = blocks(me).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend(snapshot?.documents.orEmpty().mapNotNull { doc ->
                AvailabilityBlock(
                    id = doc.id,
                    startMillis = doc.getTimestamp("startAt")?.toDate()?.time ?: return@mapNotNull null,
                    endMillis = doc.getTimestamp("endAt")?.toDate()?.time ?: return@mapNotNull null,
                    level = AvailabilityLevel.from(doc.getString("level")) ?: return@mapNotNull null,
                    repeatWeekly = doc.getBoolean("repeatWeekly") ?: false,
                    note = doc.getString("note").orEmpty(),
                )
            }.sortedBy { it.startMillis })
        }
        awaitClose { registration.remove() }
    }

    /** Creates [block] (blank id) or replaces it. */
    suspend fun saveBlock(block: AvailabilityBlock) {
        val me = uid ?: error("Must be signed in")
        val collection = blocks(me)
        val doc = if (block.id.isBlank()) collection.document() else collection.document(block.id)
        doc.set(
            mapOf(
                "startAt" to Timestamp(Date(block.startMillis)),
                "endAt" to Timestamp(Date(block.endMillis)),
                "level" to block.level.firestoreValue,
                "repeatWeekly" to block.repeatWeekly,
                "note" to block.note,
            )
        ).await()
    }

    suspend fun deleteBlock(blockId: String) {
        val me = uid ?: error("Must be signed in")
        blocks(me).document(blockId).delete().await()
    }

    /** Every member's published schedule in [groupId] (including members who have since left). */
    fun observeGroupSchedules(groupId: String): Flow<List<MemberAvailability>> = callbackFlow {
        val registration = published(groupId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend(snapshot?.documents.orEmpty().map { doc ->
                @Suppress("UNCHECKED_CAST")
                val raw = doc.get("blocks") as? List<Map<String, Any?>> ?: emptyList()
                MemberAvailability(
                    uid = doc.id,
                    intervals = raw.mapNotNull { item ->
                        BusyInterval(
                            startMillis = (item["s"] as? Number)?.toLong() ?: return@mapNotNull null,
                            endMillis = (item["e"] as? Number)?.toLong() ?: return@mapNotNull null,
                            level = AvailabilityLevel.from(item["l"] as? String) ?: return@mapNotNull null,
                            title = item["t"] as? String,
                        )
                    },
                    fromMillis = doc.getLong("from") ?: 0L,
                    toMillis = doc.getLong("to") ?: 0L,
                    updatedMillis = doc.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis(),
                )
            })
        }
        awaitClose { registration.remove() }
    }

    /** Publishes your schedule for [from, to) to [groupId]. */
    suspend fun publish(groupId: String, intervals: List<BusyInterval>, from: Long, to: Long) {
        val me = uid ?: error("Must be signed in")
        published(groupId).document(me).set(
            mapOf(
                "from" to from,
                "to" to to,
                "blocks" to intervals.take(MAX_PUBLISHED).map { interval ->
                    buildMap {
                        put("s", interval.startMillis)
                        put("e", interval.endMillis)
                        put("l", interval.level.firestoreValue)
                        interval.title?.let { put("t", it) }
                    }
                },
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    /** Takes your schedule out of a group you've left. */
    suspend fun unpublish(groupId: String) {
        val me = uid ?: return
        published(groupId).document(me).delete().await()
    }

    companion object {
        const val BLOCKS = "blocks"
        const val AVAILABILITY = "availability"
        const val MAX_NOTE_LENGTH = 40
        /** Keep in step with firestore.rules. */
        const val MAX_PUBLISHED = 1000
    }
}
