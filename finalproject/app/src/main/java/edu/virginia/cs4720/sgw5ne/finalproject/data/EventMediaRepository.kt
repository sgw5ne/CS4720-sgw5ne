package edu.virginia.cs4720.sgw5ne.finalproject.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.StorageReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** A photo or video someone in the group attached to a group event. */
data class EventMedia(
    val id: String,
    val isVideo: Boolean,
    /** Download URL of the photo or video itself. */
    val url: String,
    /** Download URL of a small preview frame (videos only); photos preview from [url]. */
    val thumbUrl: String?,
    val uploaderId: String,
    val uploaderName: String = "",
    val createdMillis: Long = 0L,
    /** The current user may delete it: they uploaded it or organize the event. */
    val canDelete: Boolean = false,
) {
    val previewUrl get() = thumbUrl ?: url
}

/** Why a picked file couldn't be uploaded. */
class MediaTooLargeException : Exception()
class UnsupportedMediaException : Exception()

/**
 * Photos and videos on group events.
 *
 * Files live in Firebase Storage at eventMedia/{eventId}/{mediaId} (and {mediaId}_thumb.jpg for a
 * video's preview frame). Each one is listed in Firestore at events/{eventId}/media/{mediaId}:
 *   uploaderId: uid, type: "image" | "video", storagePath, url, thumbPath?, thumbUrl?, createdAt
 * Only members of the event's group can read or add them (see firestore.rules and storage.rules).
 */
class EventMediaRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val storage: FirebaseStorage = FirebaseStorage.getInstance(),
    private val userRepository: UserRepository = UserRepository(db),
) {
    private val uid get() = auth.currentUser?.uid

    private fun mediaCollection(eventId: String) =
        db.collection(EventRepository.EVENTS).document(eventId).collection(MEDIA)

    /**
     * The event's media, newest first, with uploaders' names. [canDeleteAll]: the current user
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
                val url = doc.getString("url") ?: return@mapNotNull null
                val uploaderId = doc.getString("uploaderId").orEmpty()
                EventMedia(
                    id = doc.id,
                    isVideo = doc.getString("type") == TYPE_VIDEO,
                    url = url,
                    thumbUrl = doc.getString("thumbUrl"),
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
     * Uploads one photo or video from [uri] to [eventId], reporting progress (0..1) as it goes.
     * Cancelling the coroutine cancels the upload.
     */
    suspend fun upload(
        resolver: ContentResolver,
        eventId: String,
        uri: Uri,
        onProgress: (Float) -> Unit,
    ) {
        val me = uid ?: error("Must be signed in")
        val contentType = resolver.getType(uri) ?: throw UnsupportedMediaException()
        val isVideo = when {
            contentType.startsWith("video/") -> true
            contentType.startsWith("image/") -> false
            else -> throw UnsupportedMediaException()
        }
        val size = fileSize(resolver, uri)
        if (size != null && size > if (isVideo) MAX_VIDEO_BYTES else MAX_IMAGE_BYTES) {
            throw MediaTooLargeException()
        }

        val doc = mediaCollection(eventId).document()
        val path = "$STORAGE_ROOT/$eventId/${doc.id}"
        val metadata = StorageMetadata.Builder()
            .setContentType(contentType)
            .setCustomMetadata(META_UPLOADER, me)
            .build()

        val fileRef = storage.reference.child(path)
        putFile(fileRef, uri, metadata, onProgress)
        var thumbPath: String? = null
        try {
            val url = fileRef.downloadUrl.await().toString()

            // A video gets a still frame to show in the grid, so viewers don't download it to preview.
            var thumbUrl: String? = null
            if (isVideo) {
                val frame = withContext(Dispatchers.IO) { videoFrameJpeg(resolver, uri) }
                if (frame != null) {
                    val thumbRef = storage.reference.child("${path}_thumb.jpg")
                    thumbRef.putBytes(
                        frame,
                        StorageMetadata.Builder()
                            .setContentType("image/jpeg")
                            .setCustomMetadata(META_UPLOADER, me)
                            .build()
                    ).await()
                    thumbPath = thumbRef.path.removePrefix("/")
                    thumbUrl = thumbRef.downloadUrl.await().toString()
                }
            }

            doc.set(
                mapOf(
                    "uploaderId" to me,
                    "type" to if (isVideo) TYPE_VIDEO else TYPE_IMAGE,
                    "storagePath" to path,
                    "url" to url,
                    "thumbPath" to thumbPath,
                    "thumbUrl" to thumbUrl,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (e: Exception) {
            // Don't leave files behind that nothing lists.
            runCatching { fileRef.delete().await() }
            thumbPath?.let { runCatching { storage.reference.child(it).delete().await() } }
            throw e
        }
    }

    /** Removes one item: its files, then its listing. */
    suspend fun delete(eventId: String, media: EventMedia) {
        deleteFiles(eventId, listOf(media.id))
        mediaCollection(eventId).document(media.id).delete().await()
    }

    /**
     * Deletes every file on [eventId] and returns the listings for the caller to delete with the
     * event (in the same batch, while the rules can still see the event).
     */
    suspend fun deleteAllFiles(eventId: String): List<DocumentReference> {
        val docs = mediaCollection(eventId).get().await().documents
        deleteFiles(eventId, docs.map { it.id })
        return docs.map { it.reference }
    }

    private suspend fun deleteFiles(eventId: String, mediaIds: List<String>) {
        for (id in mediaIds) {
            val path = "$STORAGE_ROOT/$eventId/$id"
            deleteIfPresent(storage.reference.child(path))
            deleteIfPresent(storage.reference.child("${path}_thumb.jpg"))
        }
    }

    private suspend fun deleteIfPresent(ref: StorageReference) {
        try {
            ref.delete().await()
        } catch (e: StorageException) {
            // Photos have no _thumb file; anything already gone is fine.
            if (e.errorCode != StorageException.ERROR_OBJECT_NOT_FOUND) throw e
        }
    }

    private suspend fun putFile(
        ref: StorageReference,
        uri: Uri,
        metadata: StorageMetadata,
        onProgress: (Float) -> Unit,
    ) = suspendCancellableCoroutine { cont ->
        val task = ref.putFile(uri, metadata)
        task.addOnProgressListener { snap ->
            if (snap.totalByteCount > 0) onProgress(snap.bytesTransferred.toFloat() / snap.totalByteCount)
        }
        task.addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
        task.addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e) }
        cont.invokeOnCancellation { task.cancel() }
    }

    private fun fileSize(resolver: ContentResolver, uri: Uri): Long? =
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            val column = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (column >= 0 && cursor.moveToFirst() && !cursor.isNull(column)) cursor.getLong(column) else null
        }

    /** A frame from near the start of the video, at most [THUMB_SIZE] px wide, as JPEG bytes. */
    private fun videoFrameJpeg(resolver: ContentResolver, uri: Uri): ByteArray? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            resolver.openFileDescriptor(uri, "r")?.use { retriever.setDataSource(it.fileDescriptor) }
                ?: return null
            val frame = retriever.getFrameAtTime(0) ?: return null
            val scale = minOf(1f, THUMB_SIZE.toFloat() / frame.width)
            val scaled = Bitmap.createScaledBitmap(
                frame, (frame.width * scale).toInt().coerceAtLeast(1), (frame.height * scale).toInt().coerceAtLeast(1), true
            )
            ByteArrayOutputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
                out.toByteArray()
            }
        } finally {
            retriever.release()
        }
    }.getOrNull()

    companion object {
        const val MEDIA = "media"
        const val STORAGE_ROOT = "eventMedia"
        const val TYPE_IMAGE = "image"
        const val TYPE_VIDEO = "video"
        const val META_UPLOADER = "uploaderId"
        /** Keep in step with storage.rules. */
        const val MAX_IMAGE_BYTES = 20L * 1024 * 1024
        const val MAX_VIDEO_BYTES = 200L * 1024 * 1024
        /** How many items the picker lets you choose at once. */
        const val MAX_PICK = 10
        private const val THUMB_SIZE = 480
    }
}
