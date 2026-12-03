package edu.virginia.cs4720.sgw5ne.finalproject.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Reads and writes the Firestore `groups` collection.
 *
 * Document shape (groups/{groupId}):
 *   name: String, nameLower: String, isPublic: Boolean,
 *   ownerId: uid, adminIds: [uid], memberIds: [uid], createdAt: Timestamp
 */
class GroupRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val groups get() = db.collection(GROUPS)

    /**
     * Live list of groups the current user belongs to. Emits again whenever any of
     * them change in Firestore (including changes made by other users).
     */
    fun observeMyGroups(): Flow<List<Group>> = callbackFlow {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val registration = groups
            .whereArrayContains("memberIds", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val result = snapshot?.documents.orEmpty()
                    .mapNotNull { it.toGroup() }
                    // Sorted here rather than in the query, so Firestore doesn't need a composite index.
                    .sortedBy { it.name.lowercase() }
                trySend(result)
            }
        awaitClose { registration.remove() }
    }

    /** One group, live. Emits null if it doesn't exist (or was deleted). */
    fun observeGroup(groupId: String): Flow<Group?> = callbackFlow {
        val registration = groups.document(groupId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend(snapshot?.takeIf { it.exists() }?.toGroup())
        }
        awaitClose { registration.remove() }
    }

    /** Creates a group with the current user as its owner, only admin and only member. */
    suspend fun createGroup(name: String, isPublic: Boolean): String {
        val uid = auth.currentUser?.uid ?: error("Must be signed in to create a group")
        val doc = groups.add(
            mapOf(
                "name" to name,
                "nameLower" to name.lowercase(),
                "isPublic" to isPublic,
                "ownerId" to uid,
                "adminIds" to listOf(uid),
                "memberIds" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        return doc.id
    }

    private fun DocumentSnapshot.toGroup(): Group? {
        val name = getString("name") ?: return null
        @Suppress("UNCHECKED_CAST")
        val memberIds = get("memberIds") as? List<String> ?: emptyList()
        @Suppress("UNCHECKED_CAST")
        val adminIds = get("adminIds") as? List<String> ?: emptyList()
        return Group(
            id = id,
            name = name,
            memberCount = memberIds.size,
            isPublic = getBoolean("isPublic") ?: false,
            ownerId = getString("ownerId").orEmpty(),
            adminIds = adminIds,
            memberIds = memberIds,
        )
    }

    companion object {
        const val GROUPS = "groups"
        const val MAX_NAME_LENGTH = 40
    }
}
