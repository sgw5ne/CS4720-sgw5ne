package edu.virginia.cs4720.sgw5ne.finalproject.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Other people's personal events that they've shared with you through their categories:
 * from friends (events with sharedWithFriends) and from your groups (groups/{id}/sharedEvents).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SharedCalendarRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val friendRepository: FriendRepository = FriendRepository(auth, db),
    private val groupRepository: GroupRepository = GroupRepository(auth, db),
) {
    /** Everything shared with you, soonest first, live. One person's event appears once. */
    fun observeSharedWithMe(): Flow<List<Event>> {
        val me = auth.currentUser?.uid ?: return flowOf(emptyList())
        return combine(fromFriends(me), fromGroups(me)) { friends, groups ->
            (friends + groups).distinctBy { it.id }.sortedBy { it.startMillis }
        }
    }

    /** One listener per friend, for their events shared with friends. */
    private fun fromFriends(me: String): Flow<List<Event>> =
        friendRepository.observeFriends()
            .catch { emit(emptyList()) }
            .distinctUntilChanged()
            .flatMapLatest { friends ->
                if (friends.isEmpty()) flowOf(emptyList())
                else combine(friends.map { friend ->
                    val query = db.collection(EventRepository.EVENTS)
                        .whereEqualTo("proposerId", friend.uid)
                        .whereEqualTo("sharedWithFriends", true)
                    observe(query) { doc ->
                        EventRepository.eventFrom(doc, me)?.copy(isShared = true, ownerName = friend.username)
                    }
                }) { lists -> lists.flatMap { it } }
            }

    /** One listener per group you're in, for events members shared with it. */
    private fun fromGroups(me: String): Flow<List<Event>> =
        groupRepository.observeMyGroups()
            .catch { emit(emptyList()) }
            .map { groups -> groups.map { it.id to it.name } }
            .distinctUntilChanged()
            .flatMapLatest { groups ->
                if (groups.isEmpty()) flowOf(emptyList())
                else combine(groups.map { (groupId, groupName) ->
                    val query = db.collection(GroupRepository.GROUPS).document(groupId)
                        .collection(EventRepository.SHARED_EVENTS)
                    observe(query) { doc ->
                        // Your own copies come back here too; they're already on your calendar.
                        if (doc.getString("ownerId") == me) null
                        else EventRepository.eventFrom(doc, me, isShared = true)?.copy(groupName = groupName)
                    }
                }) { lists -> lists.flatMap { it } }
            }

    /** Live list from [query]; a listener that fails (e.g. access lost) just goes empty. */
    private fun observe(query: Query, map: (DocumentSnapshot) -> Event?): Flow<List<Event>> = callbackFlow {
        val registration = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            trySend(snapshot?.documents.orEmpty().mapNotNull(map))
        }
        awaitClose { registration.remove() }
    }
}
