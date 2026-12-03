package edu.virginia.cs4720.sgw5ne.finalproject.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

/** Someone's public profile: what anyone signed in can see on their profile page. */
data class UserProfile(
    val uid: String,
    val username: String,
    /** Optional name shown above the @username; blank = none. */
    val displayName: String = "",
    val pronouns: String = "",
    val bio: String = "",
    /** Download URL of their profile picture, or null for initials. */
    val photoUrl: String? = null,
) {
    /** The name to show first: the display name if they set one, otherwise the username. */
    val shownName get() = displayName.ifBlank { username }
}

/**
 * Profile details stored on `users/{uid}` (displayName, pronouns, bio, photoUrl, photoPath) and
 * the profile picture in Storage at profilePhotos/{uid}/{photoId}.jpg. Each new picture gets a new
 * file name, so cached copies of the old one never show by mistake; the old file is then deleted.
 */
class ProfileRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val storage: FirebaseStorage = FirebaseStorage.getInstance(),
) {
    private fun userRef(uid: String) = db.collection(AuthRepository.USERS).document(uid)

    /** [uid]'s profile, live. Emits null if the account doesn't exist. */
    fun observeProfile(uid: String): Flow<UserProfile?> = callbackFlow {
        val registration = userRef(uid).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend(snapshot?.takeIf { it.exists() }?.toProfile())
        }
        awaitClose { registration.remove() }
    }

    /** Saves your display name, pronouns and bio (trimmed; blank clears them). */
    suspend fun updateDetails(displayName: String, pronouns: String, bio: String) {
        val uid = auth.currentUser?.uid ?: error("Must be signed in")
        userRef(uid).update(
            mapOf("displayName" to displayName.trim(), "pronouns" to pronouns.trim(), "bio" to bio.trim())
        ).await()
    }

    /**
     * Replaces your profile picture with the image at [uri], shrunk to at most
     * [PHOTO_SIZE] px on its longer side and saved as a JPEG.
     */
    suspend fun uploadPhoto(resolver: ContentResolver, uri: Uri) {
        val uid = auth.currentUser?.uid ?: error("Must be signed in")
        val bytes = withContext(Dispatchers.Default) { shrunkJpeg(resolver, uri) } ?: throw UnsupportedMediaException()
        val path = "$PHOTOS/$uid/${UUID.randomUUID()}.jpg"
        val ref = storage.reference.child(path)
        ref.putBytes(bytes, StorageMetadata.Builder().setContentType("image/jpeg").build()).await()
        val url = ref.downloadUrl.await().toString()
        val oldPath = userRef(uid).get().await().getString("photoPath")
        userRef(uid).update(mapOf("photoUrl" to url, "photoPath" to path)).await()
        oldPath?.let { deleteFile(it) }
    }

    /** Removes your profile picture (back to initials). */
    suspend fun removePhoto() {
        val uid = auth.currentUser?.uid ?: error("Must be signed in")
        val oldPath = userRef(uid).get().await().getString("photoPath")
        userRef(uid).update(mapOf("photoUrl" to FieldValue.delete(), "photoPath" to FieldValue.delete())).await()
        oldPath?.let { deleteFile(it) }
    }

    /** Deletes a picture file; one that's already gone is fine. */
    suspend fun deleteFile(path: String) {
        try {
            storage.reference.child(path).delete().await()
        } catch (e: StorageException) {
            if (e.errorCode != StorageException.ERROR_OBJECT_NOT_FOUND) throw e
        }
    }

    private fun shrunkJpeg(resolver: ContentResolver, uri: Uri): ByteArray? = runCatching {
        val bitmap: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // ImageDecoder also turns the photo upright from its camera orientation.
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                val longer = maxOf(info.size.width, info.size.height)
                if (longer > PHOTO_SIZE) {
                    val scale = PHOTO_SIZE.toFloat() / longer
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1)
                    )
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val full = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
            val scale = minOf(1f, PHOTO_SIZE.toFloat() / maxOf(full.width, full.height))
            Bitmap.createScaledBitmap(
                full, (full.width * scale).toInt().coerceAtLeast(1), (full.height * scale).toInt().coerceAtLeast(1), true
            )
        }
        ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            out.toByteArray()
        }
    }.getOrNull()

    companion object {
        const val PHOTOS = "profilePhotos"
        const val PHOTO_SIZE = 512
        const val MAX_DISPLAY_NAME_LENGTH = 40
        const val MAX_PRONOUNS_LENGTH = 20
        const val MAX_BIO_LENGTH = 160

        fun DocumentSnapshot.toProfile(): UserProfile? {
            val username = getString("username") ?: return null
            return UserProfile(
                uid = id,
                username = username,
                displayName = getString("displayName").orEmpty(),
                pronouns = getString("pronouns").orEmpty(),
                bio = getString("bio").orEmpty(),
                photoUrl = getString("photoUrl"),
            )
        }
    }
}
