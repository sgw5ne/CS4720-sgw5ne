package edu.virginia.cs4720.sgw5ne.finalproject.data

import android.content.ContentResolver
import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

/** Which chat: a group's chat, or a direct chat with one other person. */
sealed interface ChatKey {
    /** Names this chat in your read markers (users/{uid}/chatReads/{readKey}). */
    val readKey: String

    data class Group(val groupId: String) : ChatKey {
        override val readKey get() = "group_$groupId"
    }

    data class Direct(val otherUid: String) : ChatKey {
        override val readKey get() = "dm_$otherUid"
    }
}

data class ChatMessage(
    val id: String,
    val senderId: String,
    /** The message, or a photo's caption (may be blank then). */
    val text: String,
    val sentMillis: Long,
    /** Still on its way to the server. */
    val isPending: Boolean = false,
    /** A photo sent with it. */
    val media: ChatMedia? = null,
    /** A voice note (instead of text). */
    val voice: VoiceNote? = null,
)

/** A recorded voice note: how long it is, and where the audio is (see [PhotoStore.load]). */
data class VoiceNote(val durationMs: Long, val audioPath: String)

/** A photo in a chat message: a small preview, and where the full photo is (see [PhotoStore.load]). */
class ChatMedia(val thumb: ByteArray, val photoPath: String) {
    override fun equals(other: Any?) = other is ChatMedia && other.photoPath == photoPath
    override fun hashCode() = photoPath.hashCode()
}

/** A direct chat (directChats/{smallerUid}_{largerUid}). */
data class DirectChat(
    val id: String,
    val otherUid: String,
    /** Waiting for the person who didn't start it to accept. */
    val isRequest: Boolean,
    val requesterId: String,
    val lastMessage: String,
    val lastSenderId: String,
    val lastMillis: Long,
)

/** One row in Messages. */
data class ChatSummary(
    val key: ChatKey,
    /** Group name, or the other person's username. */
    val title: String,
    val lastMessage: String?,
    /** Username of whoever sent [lastMessage] (blank if unknown). */
    val lastSenderName: String = "",
    /** The last message is a photo with no caption. */
    val lastIsPhoto: Boolean = false,
    /** The last message is a voice note. */
    val lastIsVoice: Boolean = false,
    val lastFromMe: Boolean = false,
    val lastMillis: Long? = null,
    val unread: Boolean = false,
    /** A message request you sent that hasn't been accepted yet. */
    val awaitingAcceptance: Boolean = false,
)

/** A message request someone sent you. */
data class MessageRequest(
    val from: UserSummary,
    val lastMessage: String,
    val lastMillis: Long,
)

data class Inbox(
    val chats: List<ChatSummary> = emptyList(),
    val requests: List<MessageRequest> = emptyList(),
) {
    val unreadCount get() = chats.count { it.unread }
}

/**
 * Group chats and direct messages.
 *
 *   groups/{groupId}/messages/{id}: senderId, text, createdAt. Every member is in the chat.
 *   directChats/{smallerUid}_{largerUid}: userIds [both], status ("active" | "requested"),
 *       requesterId, lastMessage, lastSenderId, lastAt, createdAt. Created by the first message:
 *       "active" between friends, otherwise a "requested" message request the other person
 *       accepts (it becomes "active") or deletes.
 *   directChats/{id}/messages/{id}: senderId, text, createdAt.
 *   users/{uid}/chatReads/{readKey}: at, when you last read that chat (private).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val userRepository: UserRepository = UserRepository(db),
    private val groupRepository: GroupRepository = GroupRepository(auth, db),
) {
    private val uid get() = auth.currentUser?.uid
    private val directChats get() = db.collection(DIRECT_CHATS)
    private val nameCache = mutableMapOf<String, String>()

    private fun groupMessages(groupId: String) =
        db.collection(GroupRepository.GROUPS).document(groupId).collection(MESSAGES)

    private fun directMessages(chatId: String) = directChats.document(chatId).collection(MESSAGES)

    // ---------------------------------------------------------------- inbox

    /** Everything for Messages: group chats, your direct chats, and requests sent to you. */
    fun observeInbox(): Flow<Inbox> {
        val me = uid ?: return flowOf(Inbox())
        val groupChats = groupRepository.observeMyGroups().flatMapLatest { groups ->
            if (groups.isEmpty()) flowOf(emptyList())
            else combine(groups.map { group ->
                // One quiet group shouldn't break the whole list.
                observeLast(groupMessages(group.id)).catch { emit(null) }.map { group to it }
            }) { it.toList() }
        }
        return combine(groupChats, observeMyDirectChats(me), observeReads(me)) { groups, dms, reads ->
            Triple(groups, dms, reads)
        }.mapLatest { (groups, dms, reads) ->
            val names = usernames(groups.mapNotNull { it.second?.senderId } + dms.map { it.otherUid })
            fun unread(key: ChatKey, senderId: String?, millis: Long?) =
                senderId != null && senderId != me && millis != null && millis > (reads[key.readKey] ?: 0L)

            val groupRows = groups.map { (group, last) ->
                val key = ChatKey.Group(group.id)
                ChatSummary(
                    key = key,
                    title = group.name,
                    lastMessage = last?.text,
                    lastSenderName = last?.senderId?.let { names[it] }.orEmpty(),
                    lastIsPhoto = last?.media != null && last.text.isBlank(),
                    lastIsVoice = last?.voice != null,
                    lastFromMe = last?.senderId == me,
                    lastMillis = last?.sentMillis,
                    unread = unread(key, last?.senderId, last?.sentMillis),
                )
            }
            val (incoming, mine) = dms.partition { it.isRequest && it.requesterId != me }
            val dmRows = mine.map { chat ->
                val key = ChatKey.Direct(chat.otherUid)
                ChatSummary(
                    key = key,
                    title = names[chat.otherUid].orEmpty(),
                    lastMessage = chat.lastMessage,
                    lastSenderName = names[chat.lastSenderId].orEmpty(),
                    lastFromMe = chat.lastSenderId == me,
                    lastMillis = chat.lastMillis,
                    unread = unread(key, chat.lastSenderId, chat.lastMillis),
                    awaitingAcceptance = chat.isRequest,
                )
            }
            Inbox(
                // Latest activity first; group chats with no messages yet go last.
                chats = (groupRows + dmRows).sortedWith(
                    compareByDescending<ChatSummary> { it.lastMillis ?: Long.MIN_VALUE }.thenBy { it.title.lowercase() }
                ),
                requests = incoming.map { chat ->
                    MessageRequest(UserSummary(chat.otherUid, names[chat.otherUid].orEmpty()), chat.lastMessage, chat.lastMillis)
                }.sortedByDescending { it.lastMillis },
            )
        }
    }

    private fun observeMyDirectChats(me: String): Flow<List<DirectChat>> =
        observeQuery(directChats.whereArrayContains("userIds", me)) { directChatFrom(it, me) }

    private fun observeReads(me: String): Flow<Map<String, Long>> =
        observeQuery(db.collection(AuthRepository.USERS).document(me).collection(CHAT_READS)) { doc ->
            doc.getTimestamp("at", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.let { doc.id to it.toDate().time }
        }.map { it.toMap() }

    private fun observeLast(collection: Query): Flow<ChatMessage?> =
        observeQuery(collection.orderBy("createdAt", Query.Direction.DESCENDING).limit(1), ::messageFrom)
            .map { it.firstOrNull() }

    // ---------------------------------------------------------------- one chat

    /** The chat's latest messages, oldest first. */
    fun observeMessages(key: ChatKey): Flow<List<ChatMessage>> {
        val collection = when (key) {
            is ChatKey.Group -> groupMessages(key.groupId)
            is ChatKey.Direct -> directMessages(chatId(uid ?: return flowOf(emptyList()), key.otherUid))
        }
        return observeQuery(collection.orderBy("createdAt").limitToLast(MAX_LOADED.toLong()), ::messageFrom)
    }

    /** The direct chat with [otherUid], or null if no one has written yet. */
    fun observeDirectChat(otherUid: String): Flow<DirectChat?> {
        val me = uid ?: return flowOf(null)
        return callbackFlow {
            val registration = directChats.document(chatId(me, otherUid)).addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.takeIf { it.exists() }?.let { directChatFrom(it, me) })
            }
            awaitClose { registration.remove() }
        }
    }

    suspend fun sendToGroup(groupId: String, text: String) {
        val me = uid ?: error("Must be signed in")
        groupMessages(groupId).document().set(messageData(me, text)).await()
    }

    /**
     * Sends [text] to [otherUid]. The first message starts the chat: right away if you're
     * friends, otherwise as a message request they have to accept.
     */
    suspend fun sendDirect(otherUid: String, text: String) {
        val me = uid ?: error("Must be signed in")
        val ref = directChats.document(chatId(me, otherUid))
        writeDirect(me, otherUid, ref.collection(MESSAGES).document(), messageData(me, text), preview = text)
    }

    /**
     * Sends the photo at [uri] to [key], with an optional [caption]. The full photo is saved in
     * groups/{groupId}/messagePhotos/{messageId} or directChats/{chatId}/messagePhotos/{messageId}
     * and a small preview goes in the message, all in one write. In direct chats only once you're
     * friends or the chat was accepted: message requests are text only.
     * [preview] is what Messages shows for a direct chat when there's no caption ("Photo").
     */
    suspend fun sendPhoto(
        key: ChatKey,
        resolver: ContentResolver,
        uri: Uri,
        caption: String,
        preview: String,
    ) {
        val me = uid ?: error("Must be signed in")
        val photo = PhotoStore.prepare(resolver, uri)
        val messages = when (key) {
            is ChatKey.Group -> groupMessages(key.groupId)
            is ChatKey.Direct -> directMessages(chatId(me, key.otherUid))
        }
        val message = messages.document()
        val photoRef = messages.parent!!.collection(PHOTOS).document(message.id)
        val photoData = mapOf("senderId" to me, PhotoStore.BYTES to PhotoStore.blob(photo.full))
        val data = messageData(me, caption) + mapOf("type" to TYPE_IMAGE, "thumb" to PhotoStore.blob(photo.thumb))
        when (key) {
            is ChatKey.Group -> db.batch().apply {
                set(photoRef, photoData)
                set(message, data)
            }.commit().await()
            is ChatKey.Direct -> writeDirect(me, key.otherUid, message, data, caption.ifBlank { preview }, photoRef to photoData)
        }
    }

    /**
     * Sends the voice note recorded in [file] ([durationMs] long) to [key]. The audio is saved in
     * the chat's messageAudio/{messageId}, written together with the message. Like photos, only in
     * group chats and accepted direct chats. [preview] is what Messages shows for a direct chat.
     * @throws MediaTooLargeException the recording is over [MAX_VOICE_BYTES]
     */
    suspend fun sendVoice(key: ChatKey, file: File, durationMs: Long, preview: String) {
        val me = uid ?: error("Must be signed in")
        val bytes = withContext(Dispatchers.IO) { file.readBytes() }
        if (bytes.size > MAX_VOICE_BYTES) throw MediaTooLargeException()
        val messages = when (key) {
            is ChatKey.Group -> groupMessages(key.groupId)
            is ChatKey.Direct -> directMessages(chatId(me, key.otherUid))
        }
        val message = messages.document()
        val audioRef = messages.parent!!.collection(AUDIO).document(message.id)
        val audioData = mapOf("senderId" to me, PhotoStore.BYTES to PhotoStore.blob(bytes))
        val data = messageData(me, "") + mapOf("type" to TYPE_AUDIO, "durationMs" to durationMs)
        when (key) {
            is ChatKey.Group -> db.batch().apply {
                set(audioRef, audioData)
                set(message, data)
            }.commit().await()
            is ChatKey.Direct -> writeDirect(me, key.otherUid, message, data, preview, audioRef to audioData)
        }
    }

    private fun messageData(me: String, text: String): Map<String, Any> =
        mapOf("senderId" to me, "text" to text, "createdAt" to FieldValue.serverTimestamp())

    /** Writes [message] to the direct chat with [otherUid], starting the chat if needed, and updates its preview. */
    private suspend fun writeDirect(
        me: String,
        otherUid: String,
        message: DocumentReference,
        data: Map<String, Any?>,
        preview: String,
        alsoWrite: Pair<DocumentReference, Map<String, Any>>? = null,
    ) {
        val ref = directChats.document(chatId(me, otherUid))
        val exists = ref.get().await().exists()
        val last = mapOf(
            "lastMessage" to preview.take(PREVIEW_LENGTH),
            "lastSenderId" to me,
            "lastAt" to FieldValue.serverTimestamp(),
        )
        val batch = db.batch()
        if (exists) {
            batch.update(ref, last)
        } else {
            val friends = db.collection(FriendRepository.FRIENDSHIPS)
                .document(FriendRepository.friendshipId(me, otherUid)).get().await().exists()
            batch.set(
                ref,
                mapOf(
                    "userIds" to listOf(me, otherUid).sorted(),
                    "status" to if (friends) STATUS_ACTIVE else STATUS_REQUESTED,
                    "requesterId" to me,
                    "createdAt" to FieldValue.serverTimestamp(),
                ) + last
            )
        }
        alsoWrite?.let { (ref2, data2) -> batch.set(ref2, data2) }
        batch.set(message, data)
        batch.commit().await()
    }

    /** Accepts [otherUid]'s message request: it becomes a normal chat. */
    suspend fun acceptRequest(otherUid: String) {
        val me = uid ?: error("Must be signed in")
        directChats.document(chatId(me, otherUid)).update("status", STATUS_ACTIVE).await()
    }

    /** Deletes a message request (yours to cancel, or one sent to you), messages and all. */
    suspend fun deleteRequest(otherUid: String) {
        val me = uid ?: error("Must be signed in")
        val ref = directChats.document(chatId(me, otherUid))
        val messages = ref.collection(MESSAGES).get().await().documents
        // A request is short, but stay under the 500-writes-per-batch limit anyway.
        messages.chunked(450).forEach { chunk ->
            db.batch().apply { chunk.forEach { delete(it.reference) } }.commit().await()
        }
        ref.delete().await()
    }

    /** Remembers that you've read [key] up to now. */
    suspend fun markRead(key: ChatKey) {
        val me = uid ?: return
        db.collection(AuthRepository.USERS).document(me).collection(CHAT_READS).document(key.readKey)
            .set(mapOf("at" to FieldValue.serverTimestamp())).await()
    }

    // ---------------------------------------------------------------- helpers

    /** Usernames, remembered for the life of this repository. */
    suspend fun usernames(uids: List<String>): Map<String, String> {
        val missing = uids.distinct().filter { it !in nameCache }
        if (missing.isNotEmpty()) {
            runCatching { userRepository.usernames(missing) }.onSuccess { nameCache.putAll(it) }
        }
        return uids.associateWith { nameCache[it].orEmpty() }
    }

    private fun <T : Any> observeQuery(query: Query, extract: (DocumentSnapshot) -> T?): Flow<List<T>> = callbackFlow {
        val registration = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend(snapshot?.documents.orEmpty().mapNotNull(extract))
        }
        awaitClose { registration.remove() }
    }

    private fun messageFrom(doc: DocumentSnapshot): ChatMessage? {
        val text = doc.getString("text") ?: return null
        // A message still being sent has no server time yet: use the phone's estimate.
        val sent = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val thumb = doc.getBlob("thumb")?.toBytes()
        return ChatMessage(
            id = doc.id,
            senderId = doc.getString("senderId").orEmpty(),
            text = text,
            sentMillis = sent?.toDate()?.time ?: System.currentTimeMillis(),
            isPending = doc.metadata.hasPendingWrites(),
            media = thumb?.let { ChatMedia(it, doc.reference.parent.parent!!.collection(PHOTOS).document(doc.id).path) },
            voice = if (doc.getString("type") == TYPE_AUDIO) {
                VoiceNote(
                    durationMs = doc.getLong("durationMs") ?: 0L,
                    audioPath = doc.reference.parent.parent!!.collection(AUDIO).document(doc.id).path,
                )
            } else null,
        )
    }

    private fun directChatFrom(doc: DocumentSnapshot, me: String): DirectChat? {
        val userIds = (doc.get("userIds") as? List<*>)?.filterIsInstance<String>() ?: return null
        return DirectChat(
            id = doc.id,
            otherUid = userIds.firstOrNull { it != me } ?: return null,
            isRequest = doc.getString("status") == STATUS_REQUESTED,
            requesterId = doc.getString("requesterId").orEmpty(),
            lastMessage = doc.getString("lastMessage").orEmpty(),
            lastSenderId = doc.getString("lastSenderId").orEmpty(),
            lastMillis = doc.getTimestamp("lastAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.toDate()?.time ?: 0L,
        )
    }

    companion object {
        const val DIRECT_CHATS = "directChats"
        const val MESSAGES = "messages"
        /** Full photos sent in a chat, beside its messages (same ids). */
        const val PHOTOS = "messagePhotos"
        const val TYPE_IMAGE = "image"
        /** Voice notes sent in a chat, beside its messages (same ids). */
        const val AUDIO = "messageAudio"
        const val TYPE_AUDIO = "audio"
        /** Keep in step with firestore.rules (and the recorder's bit rate). */
        const val MAX_VOICE_MS = 120_000L
        const val MAX_VOICE_BYTES = 700_000
        const val CHAT_READS = "chatReads"
        const val STATUS_ACTIVE = "active"
        const val STATUS_REQUESTED = "requested"
        /** Keep in step with firestore.rules. */
        const val MAX_MESSAGE_LENGTH = 1000
        private const val PREVIEW_LENGTH = 200
        /** How many of a chat's latest messages are loaded. */
        private const val MAX_LOADED = 200

        /** The same id whichever of the two asks: the smaller uid goes first. */
        fun chatId(a: String, b: String) = if (a < b) "${a}_$b" else "${b}_$a"
    }
}
