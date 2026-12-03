package edu.virginia.cs4720.sgw5ne.finalproject.data

import android.content.ContentResolver
import android.net.Uri
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.tasks.await

/** A photo someone in the group added to a group event. */
data class EventMedia(
    val id: String,
    /** A small JPEG preview, for the grid. */
    val thumb: ByteArray,
    /** Where the full photo is (a document with a "bytes" field); see [PhotoStore.load]. */
    val photoPath: String,
    val uploaderId: String,
    val uploaderName: String = "",
    val createdMillis: Long = 0L,
    /** The current user may delete it: they uploaded it or organize the event. */
    val canDelete: Boolean = false,
) {
    // Compared by id: the preview bytes never change for a given photo.
    override fun equals(other: Any?) = other is EventMedia && other.id == id && other.uploaderName == uploaderName &&
        other.canDelete == canDelete
    override fun hashCode() = id.hashCode()
}

/**
 * Photos on group events, kept in Firestore (see [PhotoStore]):
 *   events/{eventId}/media/{photoId}       = { uploaderId, type: "image", thumb (bytes), createdAt }
 *   events/{eventId}/mediaPhotos/{photoId} = { uploaderId, bytes }  (the full photo)
 * Only members of the event's group can read or add them (see firestore.rules).
 */
class EventMediaRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val userRepository: UserRepository = UserRepository(db),
) {
    private val uid get() = auth.currentUser?.uid

    private fun event(eventId: String) = db.collection(EventRepository.EVENTS).document(eventId)
    private fun mediaCollection(eventId: String) = event(eventId).collection(MEDIA)
    private fun photoCollection(eventId: String) = event(eventId).collection(PHOTOS)

    /**
     * The event's photos, newest first, with uploaders' names. [canDeleteAll]: the current user
     * organizes the event, so they may remove anything on it.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeMedia(eventId: String, canDeleteAll: Boolean): Flow<List<EventMedia>> = callbackFlow {
        val registration = mediaCollection(eventId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            val me = uid
            val items = snapshot?.documents.orEmpty().mapNotNull { doc ->
                val thumb = doc.getBlob("thumb")?.toBytes() ?: return@mapNotNull null
                val uploaderId = doc.getString("uploaderId").orEmpty()
                EventMedia(
                    id = doc.id,
                    thumb = thumb,
                    photoPath = photoCollection(eventId).document(doc.id).path,
                    uploaderId = uploaderId,
                    // A pending server timestamp reads as null until the write lands: treat it as "now".
                    createdMillis = (doc.getTimestamp("createdAt") ?: Timestamp.now()).toDate().time,
                    canDelete = me != null && (me == uploaderId || canDeleteAll),
                )
            }.sortedByDescending { it.createdMillis }
            trySend(items)
        }
        awaitClose { registration.remove() }
    }.mapLatest { items ->
        // Usernames are looked up, not stored, so renames show up.
        if (items.isEmpty()) return@mapLatest items
        val names = runCatching { userRepository.usernames(items.map { it.uploaderId }) }.getOrDefault(emptyMap())
        items.map { it.copy(uploaderName = names[it.uploaderId].orEmpty()) }
    }

    /**
     * Adds the photo at [uri] to [eventId]: shrinks it, then saves the photo and its listing
     * together. Reports progress (0..1): half once it's prepared, all once it's saved.
     * @throws UnsupportedMediaException not a photo
     * @throws MediaTooLargeException couldn't be made small enough
     */
    suspend fun upload(
        resolver: ContentResolver,
        eventId: String,
        uri: Uri,
        onProgress: (Float) -> Unit,
    ) {
        val me = uid ?: error("Must be signed in")
        val photo = PhotoStore.prepare(resolver, uri)
        onProgress(0.5f)
        val listing = mediaCollection(eventId).document()
        db.batch().apply {
            set(photoCollection(eventId).document(listing.id), mapOf("uploaderId" to me, PhotoStore.BYTES to PhotoStore.blob(photo.full)))
            set(
                listing,
                mapOf(
                    "uploaderId" to me,
                    "type" to TYPE_IMAGE,
                    "thumb" to PhotoStore.blob(photo.thumb),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
        }.commit().await()
        onProgress(1f)
    }

    /** Removes one photo and its listing. */
    suspend fun delete(eventId: String, media: EventMedia) {
        db.batch().apply {
            delete(mediaCollection(eventId).document(media.id))
            delete(photoCollection(eventId).document(media.id))
        }.commit().await()
    }

    /**
     * Every photo document on [eventId], for the caller to delete with the event (in the same
     * batch, while the rules can still see the event).
     */
    suspend fun allPhotoDocs(eventId: String): List<DocumentReference> =
        (mediaCollection(eventId).get().await().documents + photoCollection(eventId).get().await().documents)
            .map { it.reference }

    /** Your photos on [eventId] (when deleting your account). */
    suspend fun deleteMine(eventId: String, me: String) {
        val mine = mediaCollection(eventId).whereEqualTo("uploaderId", me).get().await().documents
        mine.chunked(200).forEach { chunk ->
            db.batch().apply {
                chunk.forEach {
                    delete(it.reference)
                    delete(photoCollection(eventId).document(it.id))
                }
            }.commit().await()
        }
    }

    companion object {
        const val MEDIA = "media"
        const val PHOTOS = "mediaPhotos"
        const val TYPE_IMAGE = "image"
        /** How many photos the picker lets you choose at once. */
        const val MAX_PICK = 10
    }
}
