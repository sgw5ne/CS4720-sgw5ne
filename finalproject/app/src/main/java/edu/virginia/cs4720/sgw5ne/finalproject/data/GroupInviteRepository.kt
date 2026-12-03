package edu.virginia.cs4720.sgw5ne.finalproject.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.tasks.await

/** Where a group invite is in its two-step approval. */
enum class InviteStatus(val firestoreValue: String) {
    /** The group requires admin approval and no admin has approved it yet. */
    AWAITING_ADMIN("awaitingAdmin"),

    /** Waiting for the invited person to accept or decline. */
    AWAITING_INVITEE("awaitingInvitee");

    companion object {
        fun from(value: String?) = entries.firstOrNull { it.firestoreValue == value }
    }
}

data class GroupInvite(
    val id: String,
    val groupId: String,
    val groupName: String,
    val invitee: UserSummary,
    val inviter: UserSummary,
    val status: InviteStatus,
)

/**
 * Invites to join a group. Nobody is put in a group without saying yes:
 *  1. A member invites one of their friends.
 *  2. If the group requires admin approval and the inviter isn't an admin, an admin approves it first.
 *  3. The invited person accepts (joins) or declines.
 *
 * Document shape (groupInvites/{groupId}_{inviteeId}, so one invite per person per group):
 *   groupId, groupName, inviteeId, inviterId, status ("awaitingAdmin" | "awaitingInvitee"), createdAt
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GroupInviteRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val userRepository: UserRepository = UserRepository(db),
    private val groupRepository: GroupRepository = GroupRepository(auth, db),
) {
    private val invites get() = db.collection(GROUP_INVITES)
    private val uid get() = auth.currentUser?.uid

    /** Invites waiting for the current user to accept or decline. */
    fun observeInvitesForMe(): Flow<List<GroupInvite>> =
        observe(uid?.let { invites.whereEqualTo("inviteeId", it) })
            .map { list -> list.filter { it.status == InviteStatus.AWAITING_INVITEE } }

    /** Invites to groups the current user is an admin of that are waiting for an admin's approval. */
    fun observeInvitesToApprove(): Flow<List<GroupInvite>> {
        val me = uid ?: return flowOf(emptyList())
        return groupRepository.observeMyGroups()
            .map { groups -> groups.filter { me in it.adminIds }.map { it.id } }
            .distinctUntilChanged()
            .flatMapLatest { groupIds ->
                if (groupIds.isEmpty()) flowOf(emptyList())
                // One listener per group: a single-field query the rules can check per group.
                else combine(groupIds.map { observe(invites.whereEqualTo("groupId", it)) }) { lists ->
                    lists.flatMap { it }.filter { it.status == InviteStatus.AWAITING_ADMIN }
                }
            }
    }

    /** Invites the current user sent for [groupId] that are still pending. */
    fun observeMySentInvites(groupId: String): Flow<List<GroupInvite>> =
        observe(uid?.let { invites.whereEqualTo("inviterId", it) })
            .map { list -> list.filter { it.groupId == groupId } }

    /**
     * Invites [invitee] (a friend) to [group]. Goes straight to them if you're an admin or the
     * group doesn't require approval; otherwise it waits for an admin. Returns which happened.
     */
    suspend fun invite(group: Group, invitee: UserSummary): InviteStatus {
        val me = uid ?: error("Must be signed in")
        val status = if (group.requireAdminApproval && me !in group.adminIds) {
            InviteStatus.AWAITING_ADMIN
        } else {
            InviteStatus.AWAITING_INVITEE
        }
        invites.document(inviteId(group.id, invitee.uid)).set(
            mapOf(
                "groupId" to group.id,
                // Copied onto the invite: the invitee can't read the group until they've joined.
                "groupName" to group.name,
                "inviteeId" to invitee.uid,
                "inviterId" to me,
                "status" to status.firestoreValue,
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        return status
    }

    /** Admins: lets an invite through to the invited person. */
    suspend fun approve(invite: GroupInvite) {
        invites.document(invite.id).update("status", InviteStatus.AWAITING_INVITEE.firestoreValue).await()
    }

    /** The invited person joins the group; the invite is removed at the same time. */
    suspend fun accept(invite: GroupInvite) {
        val me = uid ?: error("Must be signed in")
        db.batch()
            .update(
                db.collection(GroupRepository.GROUPS).document(invite.groupId),
                "memberIds", FieldValue.arrayUnion(me)
            )
            .delete(invites.document(invite.id))
            .commit()
            .await()
    }

    /** Declined by the invited person, rejected by an admin, or cancelled by whoever sent it. */
    suspend fun delete(invite: GroupInvite) {
        invites.document(invite.id).delete().await()
    }

    /** Live invites matching [query], with usernames filled in. [query] null emits an empty list. */
    private fun observe(query: Query?): Flow<List<GroupInvite>> = callbackFlow {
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
            trySend(snapshot?.documents.orEmpty().mapNotNull { it.toRawInvite() })
        }
        awaitClose { registration.remove() }
    }.mapLatest { raw ->
        val names = if (raw.isEmpty()) emptyMap()
        else userRepository.usernames(raw.flatMap { listOf(it.inviteeId, it.inviterId) })
        raw.map { r ->
            GroupInvite(
                id = r.id,
                groupId = r.groupId,
                groupName = r.groupName,
                invitee = UserSummary(r.inviteeId, names[r.inviteeId].orEmpty()),
                inviter = UserSummary(r.inviterId, names[r.inviterId].orEmpty()),
                status = r.status,
            )
        }
    }

    private class RawInvite(
        val id: String,
        val groupId: String,
        val groupName: String,
        val inviteeId: String,
        val inviterId: String,
        val status: InviteStatus,
    )

    private fun DocumentSnapshot.toRawInvite(): RawInvite? = RawInvite(
        id = id,
        groupId = getString("groupId") ?: return null,
        groupName = getString("groupName").orEmpty(),
        inviteeId = getString("inviteeId") ?: return null,
        inviterId = getString("inviterId") ?: return null,
        status = InviteStatus.from(getString("status")) ?: return null,
    )

    companion object {
        const val GROUP_INVITES = "groupInvites"

        fun inviteId(groupId: String, inviteeId: String) = "${groupId}_$inviteeId"
    }
}
