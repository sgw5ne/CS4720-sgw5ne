package edu.virginia.cs4720.sgw5ne.finalproject.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** An invitation for the current user to join a group. */
data class Invite(
    val id: String,
    val groupId: String,
    val groupName: String,
    val inviterName: String,
)

/**
 * Reads and writes the Firestore `invites` collection. Groups are invite-only, so this
 * is the only way into a group you didn't create.
 *
 * Document shape (invites/{groupId}_{inviteeId}, so a person has at most one invite per group):
 *   groupId, groupName, inviteeId, inviterId, inviterName, createdAt
 */
class InviteRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val invites get() = db.collection(INVITES)

    /** Live list of invites sent to the current user, newest first. */
    fun observeMyInvites(): Flow<List<Invite>> = callbackFlow {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val registration = invites
            .whereEqualTo("inviteeId", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val result = snapshot?.documents.orEmpty()
                    // Sorted here rather than in the query, so Firestore doesn't need a composite index.
                    .sortedByDescending { it.getTimestamp("createdAt")?.seconds ?: Long.MAX_VALUE }
                    .mapNotNull { it.toInvite() }
                trySend(result)
            }
        awaitClose { registration.remove() }
    }

    /** Invites [invitee] to [group]. Inviting someone again just refreshes the existing invite. */
    suspend fun invite(group: Group, invitee: UserSummary) {
        val uid = auth.currentUser?.uid ?: error("Must be signed in to invite someone")
        val myName = db.collection(AuthRepository.USERS).document(uid).get().await().getString("username")
            ?: error("Your profile has no username")
        invites.document(inviteId(group.id, invitee.uid)).set(
            mapOf(
                "groupId" to group.id,
                // Copied onto the invite: the invitee can't read the group until they've joined.
                "groupName" to group.name,
                "inviteeId" to invitee.uid,
                "inviterId" to uid,
                "inviterName" to myName,
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    /** Joins the group and removes the invite, both or neither. */
    suspend fun accept(invite: Invite) {
        val uid = auth.currentUser?.uid ?: error("Must be signed in")
        db.batch()
            .update(
                db.collection(GroupRepository.GROUPS).document(invite.groupId),
                "memberIds", FieldValue.arrayUnion(uid)
            )
            .delete(invites.document(invite.id))
            .commit()
            .await()
    }

    suspend fun decline(invite: Invite) {
        invites.document(invite.id).delete().await()
    }

    private fun DocumentSnapshot.toInvite(): Invite? = Invite(
        id = id,
        groupId = getString("groupId") ?: return null,
        groupName = getString("groupName").orEmpty(),
        inviterName = getString("inviterName").orEmpty(),
    )

    companion object {
        const val INVITES = "invites"

        fun inviteId(groupId: String, inviteeId: String) = "${groupId}_$inviteeId"
    }
}
