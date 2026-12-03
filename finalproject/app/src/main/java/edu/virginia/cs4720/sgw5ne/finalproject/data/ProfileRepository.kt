package edu.virginia.cs4720.sgw5ne.finalproject.data

import android.content.ContentResolver
import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** Someone's public profile: what anyone signed in can see on their profile page. */
data class UserProfile(
    val uid: String,
    val username: String,
    /** Optional name shown above the @username; blank = none. */
    val displayName: String = "",
    val pronouns: String = "",
    val bio: String = "",
) {
    /** The name to show first: the display name if they set one, otherwise the username. */
    val shownName get() = displayName.ifBlank { username }
}

/**
 * Profile details stored on `users/{uid}` (displayName, pronouns, bio), and the profile picture in
 * `profilePhotos/{uid}` (a small JPEG in its "bytes" field; Firebase Storage needs a paid plan).
 * Pictures are kept apart from `users` so looking up usernames doesn't download them.
 */
class ProfileRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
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

    /** Replaces your profile picture with the photo at [uri], shrunk to [PhotoStore.AVATAR_SIDE] px. */
    suspend fun uploadPhoto(resolver: ContentResolver, uri: Uri) {
        val uid = auth.currentUser?.uid ?: error("Must be signed in")
        val bytes = PhotoStore.jpeg(resolver, uri, PhotoStore.AVATAR_SIDE, PhotoStore.AVATAR_MAX_BYTES)
        db.collection(ProfilePhotos.COLLECTION).document(uid).set(
            mapOf(PhotoStore.BYTES to PhotoStore.blob(bytes), "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        ProfilePhotos.set(uid, bytes)
    }

    /** Removes your profile picture (back to initials). */
    suspend fun removePhoto() {
        val uid = auth.currentUser?.uid ?: error("Must be signed in")
        db.collection(ProfilePhotos.COLLECTION).document(uid).delete().await()
        ProfilePhotos.set(uid, null)
    }

    companion object {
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
            )
        }
    }
}
