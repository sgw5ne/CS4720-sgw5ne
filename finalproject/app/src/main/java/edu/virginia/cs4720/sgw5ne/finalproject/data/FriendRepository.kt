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
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.tasks.await

/** A pending friend request between the current user and [user]. */
data class FriendRequest(
    val id: String,
    /** The other person: who sent it if [isIncoming], otherwise who it was sent to. */
    val user: UserSummary,
    val isIncoming: Boolean,
)

/**
 * Friends ("connections"): people you can add to your groups.
 *
 * Firestore shape:
 *   friendRequests/{fromId}_{toId}: fromId, toId, createdAt
 *   friendships/{smallerUid}_{largerUid}: userIds [smallerUid, largerUid], createdAt
 * Accepting a request creates the friendship and deletes the request in one batch.
 *   friendLists/{uid}: ids [friend uids], updatedAt. A copy of your friends for your friends
 *       to see (friends of friends); kept up to date by your own app (FriendListSyncViewModel).
 * Usernames aren't copied onto these documents; they're looked up from `users`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FriendRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val userRepository: UserRepository = UserRepository(db),
) {
    private val requests get() = db.collection(FRIEND_REQUESTS)
    private val friendships get() = db.collection(FRIENDSHIPS)
    private val uid get() = auth.currentUser?.uid

    /** Your friends, alphabetically, live. */
    fun observeFriends(): Flow<List<UserSummary>> {
        val me = uid
        return observeDocumentIds(me?.let { friendships.whereArrayContains("userIds", it) }) { doc ->
            @Suppress("UNCHECKED_CAST")
            (doc.get("userIds") as? List<String>)?.firstOrNull { it != me }
        }.mapLatest { uids -> withUsernames(uids) }
    }

    /** Requests other people sent you, live. */
    fun observeIncomingRequests(): Flow<List<FriendRequest>> = observeRequests(incoming = true)

    /** Requests you sent that haven't been answered yet, live. */
    fun observeOutgoingRequests(): Flow<List<FriendRequest>> = observeRequests(incoming = false)

    private fun observeRequests(incoming: Boolean): Flow<List<FriendRequest>> {
        val query = uid?.let { requests.whereEqualTo(if (incoming) "toId" else "fromId", it) }
        // (request id, the other person's uid) for each request.
        return observeDocumentIds(query) { doc ->
            doc.getString(if (incoming) "fromId" else "toId")?.let { doc.id to it }
        }.mapLatest { pairs ->
            val users = withUsernames(pairs.map { it.second }).associateBy { it.uid }
            pairs.mapNotNull { (requestId, otherUid) ->
                users[otherUid]?.let { FriendRequest(requestId, it, isIncoming = incoming) }
            }
        }
    }

    suspend fun sendRequest(to: UserSummary) {
        val me = uid ?: error("Must be signed in")
        requests.document(requestId(me, to.uid)).set(
            mapOf(
                "fromId" to me,
                "toId" to to.uid,
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    /** Becomes friends with whoever sent [request], and removes the request: both or neither. */
    suspend fun accept(request: FriendRequest) {
        val me = uid ?: error("Must be signed in")
        val pair = listOf(me, request.user.uid).sorted()
        db.batch()
            .set(
                friendships.document(friendshipId(me, request.user.uid)),
                mapOf("userIds" to pair, "createdAt" to FieldValue.serverTimestamp())
            )
            .delete(requests.document(request.id))
            .commit()
            .await()
    }

    /**
     * [uid]'s friends, from the list they share with their friends. Empty if they haven't
     * shared one yet; fails if you aren't friends with them.
     */
    fun observeFriendsOf(uid: String): Flow<List<UserSummary>> = callbackFlow {
        val registration = db.collection(FRIEND_LISTS).document(uid).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend((snapshot?.get("ids") as? List<*>)?.filterIsInstance<String>().orEmpty())
        }
        awaitClose { registration.remove() }
    }.mapLatest { uids -> withUsernames(uids) }

    /** Shares your friend list with your friends. */
    suspend fun publishFriendList(friendIds: List<String>) {
        val me = uid ?: error("Must be signed in")
        db.collection(FRIEND_LISTS).document(me).set(
            mapOf("ids" to friendIds.sorted(), "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    /** Stops being friends with [uid] (for both of you). */
    suspend fun removeFriend(uid: String) {
        val me = this.uid ?: error("Must be signed in")
        friendships.document(friendshipId(me, uid)).delete().await()
    }

    /** Declines an incoming request or cancels an outgoing one. */
    suspend fun deleteRequest(request: FriendRequest) {
        requests.document(request.id).delete().await()
    }

    /**
     * Live list of one value per matching document ([extract] returns null to skip one).
     * [query] null (signed out) emits an empty list once.
     */
    private fun <T : Any> observeDocumentIds(
        query: Query?,
        extract: (DocumentSnapshot) -> T?
    ): Flow<List<T>> = callbackFlow {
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
            trySend(snapshot?.documents.orEmpty().mapNotNull(extract))
        }
        awaitClose { registration.remove() }
    }

    private suspend fun withUsernames(uids: List<String>): List<UserSummary> {
        if (uids.isEmpty()) return emptyList()
        val names = userRepository.usernames(uids)
        return uids.mapNotNull { id -> names[id]?.let { UserSummary(id, it) } }
            .sortedBy { it.username.lowercase() }
    }

    companion object {
        const val FRIEND_REQUESTS = "friendRequests"
        const val FRIENDSHIPS = "friendships"
        const val FRIEND_LISTS = "friendLists"

        fun requestId(fromId: String, toId: String) = "${fromId}_$toId"

        /** The same id whichever of the two asks: the smaller uid goes first. */
        fun friendshipId(a: String, b: String) = if (a < b) "${a}_$b" else "${b}_$a"
    }
}
