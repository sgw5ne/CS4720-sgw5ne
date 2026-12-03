package edu.virginia.cs4720.sgw5ne.finalproject.data

import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/** You own groups that still have other members; hand them over (or delete them) first. */
class OwnsGroupsException(val groupNames: List<String>) : Exception()

/**
 * Deleting your account, and everything of yours with it.
 *
 * Kept: messages you sent in group chats and accepted direct chats (they're part of other
 * people's conversations; your name no longer shows on them).
 */
class AccountRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    /** For accounts with a password: confirms with [password], then deletes (see [deleteAccount]). */
    suspend fun deleteAccount(password: String) {
        val email = auth.currentUser?.email ?: error("Account has no email")
        deleteAccount(EmailAuthProvider.getCredential(email, password))
    }

    /** For Google accounts: confirms with a fresh Google ID token, then deletes (see [deleteAccount]). */
    suspend fun deleteGoogleAccount(idToken: String) {
        deleteAccount(GoogleAuthProvider.getCredential(idToken, null))
    }

    /**
     * Confirms it's you with [credential] (Firebase only deletes accounts that signed in
     * recently), then removes,
     * in an order the security rules allow:
     *  1. photos you added to group events, and events you organize (with their media);
     *     events you only joined drop you from their going list;
     *  2. groups: ones only you are in are deleted, others you leave;
     *  3. friendships, friend requests, group invites and message requests;
     *  4. your categories, busy/free blocks and chat read markers, and your profile picture;
     *  5. your username, profile and shared friend list, then the sign-in account itself.
     * @throws OwnsGroupsException before deleting anything, if you own groups with other members
     */
    private suspend fun deleteAccount(credential: AuthCredential) {
        val user = auth.currentUser ?: error("Must be signed in")
        user.reauthenticate(credential).await()
        val me = user.uid

        val groups = db.collection(GroupRepository.GROUPS).whereArrayContains("memberIds", me).get().await().documents
        val blocking = groups.filter { it.getString("ownerId") == me && memberIds(it).size > 1 }
        if (blocking.isNotEmpty()) throw OwnsGroupsException(blocking.map { it.getString("name").orEmpty() })

        // 1. Events. Done while you're still in your groups, since the rules check membership.
        val eventRepository = EventRepository(auth, db)
        groups.forEach { group -> deleteMyUploads(group.id, me) }
        db.collection(EventRepository.EVENTS).whereArrayContains("memberIds", me).get().await().documents
            .forEach { event ->
                if (event.getString("proposerId") == me) eventRepository.delete(event.id)
                else eventRepository.leave(event.id)
            }

        // 2. Groups.
        val groupRepository = GroupRepository(auth, db)
        groups.forEach { group ->
            if (group.getString("ownerId") == me) {
                groupRepository.deleteGroup(group.id)
            } else {
                runCatching {
                    group.reference.collection(AvailabilityRepository.AVAILABILITY).document(me).delete().await()
                }
                groupRepository.leave(group.id)
            }
        }

        // 3. Connections.
        val friendships = db.collection(FriendRepository.FRIENDSHIPS).whereArrayContains("userIds", me)
        val requests = db.collection(FriendRepository.FRIEND_REQUESTS)
        val invites = db.collection(GroupInviteRepository.GROUP_INVITES)
        deleteAll(
            listOf(
                friendships,
                requests.whereEqualTo("fromId", me),
                requests.whereEqualTo("toId", me),
                invites.whereEqualTo("inviteeId", me),
                invites.whereEqualTo("inviterId", me),
            ).flatMap { it.get().await().documents.map { doc -> doc.reference } }
        )
        val chatRepository = ChatRepository()
        db.collection(ChatRepository.DIRECT_CHATS).whereArrayContains("userIds", me).get().await().documents
            .filter { it.getString("status") == ChatRepository.STATUS_REQUESTED }
            .forEach { chat -> memberIds(chat, "userIds").firstOrNull { it != me }?.let { chatRepository.deleteRequest(it) } }

        // 4. Your private data and picture.
        val userRef = db.collection(AuthRepository.USERS).document(me)
        deleteAll(
            listOf(CategoryRepository.CATEGORIES, AvailabilityRepository.BLOCKS, ChatRepository.CHAT_READS)
                .flatMap { userRef.collection(it).get().await().documents.map { doc -> doc.reference } }
        )
        val profile = userRef.get().await()
        db.collection(ProfilePhotos.COLLECTION).document(me).delete().await()

        // 5. Last of the data: once your profile is gone, the app can't re-share your friend list.
        val batch = db.batch()
        profile.getString("usernameLower")?.let { lower ->
            val claim = db.collection(AuthRepository.USERNAMES).document(lower)
            if (claim.get().await().getString("uid") == me) batch.delete(claim)
        }
        batch.delete(db.collection(FriendRepository.FRIEND_LISTS).document(me))
        batch.delete(userRef)
        batch.commit().await()

        user.delete().await()
    }

    /** Photos you added to the group's events (the events themselves may not be yours). */
    private suspend fun deleteMyUploads(groupId: String, me: String) {
        val media = EventMediaRepository(auth, db)
        db.collection(EventRepository.EVENTS).whereEqualTo("groupId", groupId).get().await().documents
            .forEach { event -> media.deleteMine(event.id, me) }
    }

    private suspend fun deleteAll(refs: List<DocumentReference>) {
        refs.distinctBy { it.path }.chunked(450).forEach { chunk ->
            db.batch().apply { chunk.forEach { delete(it) } }.commit().await()
        }
    }

    private fun memberIds(doc: DocumentSnapshot, field: String = "memberIds"): List<String> =
        (doc.get(field) as? List<*>)?.filterIsInstance<String>().orEmpty()
}
