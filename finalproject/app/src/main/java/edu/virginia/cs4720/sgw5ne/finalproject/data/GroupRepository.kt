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
 *   name: String, nameLower: String,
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

    /**
     * Creates an invite-only group with the current user as its owner, only admin and only member.
     * Members invite their friends from the group page (see [GroupInviteRepository]).
     * New groups let members invite without admin approval; admins can change that in settings.
     */
    suspend fun createGroup(name: String): String {
        val uid = auth.currentUser?.uid ?: error("Must be signed in to create a group")
        val doc = groups.add(
            mapOf(
                "name" to name,
                "nameLower" to name.lowercase(),
                "requireAdminApproval" to false,
                "ownerId" to uid,
                "adminIds" to listOf(uid),
                "memberIds" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        return doc.id
    }

    /** Admins only: whether invites from non-admin members need an admin's approval. */
    suspend fun setRequireAdminApproval(groupId: String, required: Boolean) {
        groups.document(groupId).update("requireAdminApproval", required).await()
    }

    /**
     * Admins: renames the group, then updates the name copied onto its events and pending
     * invites (the group first, so the rules can check the copies against the new name).
     */
    suspend fun rename(groupId: String, name: String) {
        groups.document(groupId).update(mapOf("name" to name, "nameLower" to name.lowercase())).await()
        val copies = db.collection(EventRepository.EVENTS).whereEqualTo("groupId", groupId).get().await().documents +
            db.collection(GroupInviteRepository.GROUP_INVITES).whereEqualTo("groupId", groupId).get().await().documents
        copies.filter { it.getString("groupName") != name }.chunked(450).forEach { chunk ->
            db.batch().apply { chunk.forEach { update(it.reference, "groupName", name) } }.commit().await()
        }
    }

    /** Leaves the group (not for the owner, who hands ownership on first). */
    suspend fun leave(groupId: String) {
        val uid = auth.currentUser?.uid ?: error("Must be signed in")
        groups.document(groupId).update(
            mapOf("memberIds" to FieldValue.arrayRemove(uid), "adminIds" to FieldValue.arrayRemove(uid))
        ).await()
    }

    /** Admins: removes [uid] from the group (only the owner can remove another admin). */
    suspend fun removeMember(groupId: String, uid: String) {
        groups.document(groupId).update(
            mapOf("memberIds" to FieldValue.arrayRemove(uid), "adminIds" to FieldValue.arrayRemove(uid))
        ).await()
    }

    /** Admins make a member an admin; only the owner takes it away. */
    suspend fun setAdmin(groupId: String, uid: String, admin: Boolean) {
        groups.document(groupId).update(
            "adminIds", if (admin) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid)
        ).await()
    }

    /** Owner: hands the group to another member, who also becomes an admin. You stay an admin. */
    suspend fun transferOwnership(groupId: String, newOwnerId: String) {
        groups.document(groupId).update(
            mapOf("ownerId" to newOwnerId, "adminIds" to FieldValue.arrayUnion(newOwnerId))
        ).await()
    }

    /**
     * Owner: deletes the group and everything in it. Its events go first (with their photos),
     * then its invites, chat (with its photos and voice notes), shared calendars and availability, and the group itself
     * last, because the rules check the group to allow each of the earlier deletes.
     */
    suspend fun deleteGroup(groupId: String) {
        val group = groups.document(groupId)
        val eventRepository = EventRepository(auth, db)
        db.collection(EventRepository.EVENTS).whereEqualTo("groupId", groupId).get().await().documents
            .forEach { eventRepository.delete(it.id) }
        val invites = db.collection(GroupInviteRepository.GROUP_INVITES).whereEqualTo("groupId", groupId)
            .get().await().documents
        val inside = listOf(
            ChatRepository.MESSAGES, ChatRepository.PHOTOS, ChatRepository.AUDIO,
            AvailabilityRepository.AVAILABILITY, EventRepository.SHARED_EVENTS
        ).flatMap { group.collection(it).get().await().documents }
        (invites + inside).map { it.reference }.chunked(450).forEach { chunk ->
            db.batch().apply { chunk.forEach { delete(it) } }.commit().await()
        }
        group.delete().await()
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
            // Groups made before this setting existed don't require approval.
            requireAdminApproval = getBoolean("requireAdminApproval") ?: false,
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
