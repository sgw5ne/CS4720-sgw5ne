package edu.virginia.cs4720.sgw5ne.finalproject.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/**
 * Everything the app does with Firebase Authentication, plus creating the user's
 * profile document in Firestore `users/{uid}` at sign-up.
 */
class AuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    val currentUser: FirebaseUser? get() = auth.currentUser

    suspend fun logIn(email: String, password: String) {
        auth.signInWithEmailAndPassword(email, password).await()
    }

    /**
     * Creates the Auth account, then the `users/{uid}` profile document.
     * If the profile write fails, the new Auth account is deleted again so the
     * user isn't left with a half-made account that has no username.
     */
    suspend fun signUp(username: String, email: String, password: String) {
        val user = auth.createUserWithEmailAndPassword(email, password).await().user
            ?: error("Sign-up returned no user")
        try {
            db.collection(USERS).document(user.uid).set(
                mapOf(
                    "username" to username,
                    // Lowercase copy so Search can match names case-insensitively later.
                    "usernameLower" to username.lowercase(),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (e: Exception) {
            user.delete().await()
            throw e
        }
    }

    suspend fun sendPasswordReset(email: String) {
        auth.sendPasswordResetEmail(email).await()
    }

    /** The signed-in user's username from `users/{uid}`, or null if signed out / missing. */
    suspend fun currentUsername(): String? {
        val uid = auth.currentUser?.uid ?: return null
        return db.collection(USERS).document(uid).get().await().getString("username")
    }

    fun logOut() {
        auth.signOut()
    }

    companion object {
        const val USERS = "users"
    }
}
