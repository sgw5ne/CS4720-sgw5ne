package edu.virginia.cs4720.sgw5ne.finalproject.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

/**
 * Everything the app does with Firebase Authentication (email and password, or Google), plus
 * creating the user's profile document in Firestore `users/{uid}` with their username.
 */
class AuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    val currentUser: FirebaseUser? get() = auth.currentUser

    suspend fun logIn(email: String, password: String) {
        auth.signInWithEmailAndPassword(email, password).await()
    }

    private fun claim(usernameLower: String) = db.collection(USERNAMES).document(usernameLower)

    /**
     * Creates the Auth account, then claims the username and creates the `users/{uid}` profile
     * document together in one transaction, so two people can't end up with the same name.
     * If anything after the Auth account fails, that account is deleted again so the user
     * isn't left with a half-made account that has no username.
     * @throws UsernameTakenException if someone already has the name (any capitalization)
     */
    suspend fun signUp(username: String, email: String, password: String) {
        val lower = username.lowercase()
        // Checked before making the account, so a taken name doesn't create and delete one.
        if (claim(lower).get().await().exists()) throw UsernameTakenException()
        val user = auth.createUserWithEmailAndPassword(email, password).await().user
            ?: error("Sign-up returned no user")
        try {
            createProfile(username)
        } catch (e: Exception) {
            runCatching { user.delete().await() }
            throw e
        }
    }

    /**
     * Signs in with a Google account's ID token (from [GoogleSignIn.idToken]). The first time,
     * this creates the account, which still needs a username: see [createProfile].
     * @return true if the account has no profile yet, so the person must choose a username
     */
    suspend fun signInWithGoogle(idToken: String): Boolean {
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        return !hasProfile()
    }

    /**
     * The signed-in account has its `users/{uid}` profile (and so a username). [source] SERVER
     * skips the offline cache, for when a wrong "no" would cost something.
     */
    suspend fun hasProfile(source: Source = Source.DEFAULT): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        return db.collection(USERS).document(uid).get(source).await().exists()
    }

    /**
     * Claims [username] and creates the signed-in account's `users/{uid}` profile together in
     * one transaction, so two people can't end up with the same name.
     * @throws UsernameTakenException if someone already has the name (any capitalization)
     */
    suspend fun createProfile(username: String) {
        val uid = auth.currentUser?.uid ?: error("Must be signed in")
        val lower = username.lowercase()
        if (takenByOldAccount(lower, uid)) throw UsernameTakenException()
        val userRef = db.collection(USERS).document(uid)
        val claimed = db.runTransaction { tx ->
            if (tx.get(claim(lower)).exists()) return@runTransaction false
            tx.set(claim(lower), mapOf("uid" to uid))
            tx.set(
                userRef,
                mapOf(
                    "username" to username,
                    // Lowercase copy so Search can match names case-insensitively.
                    "usernameLower" to lower,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            true
        }.await()
        if (!claimed) throw UsernameTakenException()
    }

    /**
     * Backs out of a Google sign-up before a username was chosen: the new, empty account is
     * deleted (so it doesn't linger with no profile) and the person is signed out. An account
     * that has a profile, or might (the server can't be reached), is only signed out.
     */
    suspend fun abandonSignUp() {
        val user = auth.currentUser ?: return
        val noProfile = usesGoogle && runCatching { !hasProfile(Source.SERVER) }.getOrDefault(false)
        if (noProfile) runCatching { user.delete().await() }
        auth.signOut()
    }

    /** The account signs in with Google rather than a password (so it confirms things with Google). */
    val usesGoogle: Boolean
        get() {
            val providers = auth.currentUser?.providerData.orEmpty().map { it.providerId }
            return GoogleAuthProvider.PROVIDER_ID in providers && "password" !in providers
        }

    /**
     * Accounts made before usernames were claimed in `usernames/` aren't listed there until
     * they next open the app (see [ensureUsernameClaim]), so look for them by name too.
     */
    private suspend fun takenByOldAccount(usernameLower: String, myUid: String): Boolean =
        db.collection(USERS).whereEqualTo("usernameLower", usernameLower).limit(2).get().await()
            .documents.any { it.id != myUid }

    /**
     * Claims your current username in `usernames/` if it isn't claimed yet (accounts made
     * before claims existed). Does nothing if someone else got there first.
     */
    suspend fun ensureUsernameClaim() {
        val uid = auth.currentUser?.uid ?: return
        val lower = db.collection(USERS).document(uid).get().await().getString("usernameLower") ?: return
        if (!claim(lower).get().await().exists()) {
            claim(lower).set(mapOf("uid" to uid)).await()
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

    /**
     * Changes your username if no one else has it. The new name is claimed, the old claim
     * released and your profile updated in one transaction, so two people renaming at the same
     * moment can't both get it. Also refreshes your name on copies of your events shared to groups.
     * @return false if the name is taken
     */
    suspend fun changeUsername(username: String): Boolean {
        val uid = auth.currentUser?.uid ?: error("Must be signed in")
        val lower = username.lowercase()
        if (takenByOldAccount(lower, uid)) return false
        val userRef = db.collection(USERS).document(uid)
        val changed = db.runTransaction { tx ->
            val newClaim = tx.get(claim(lower))
            val oldLower = tx.get(userRef).getString("usernameLower")
            val oldClaim = oldLower?.takeIf { it != lower }?.let { tx.get(claim(it)) }
            if (newClaim.exists() && newClaim.getString("uid") != uid) return@runTransaction false
            // Only the capitalization changed: the claim is already yours.
            if (!newClaim.exists()) tx.set(claim(lower), mapOf("uid" to uid))
            if (oldClaim != null && oldClaim.exists() && oldClaim.getString("uid") == uid) {
                tx.delete(oldClaim.reference)
            }
            tx.update(userRef, mapOf("username" to username, "usernameLower" to lower))
            true
        }.await()
        if (!changed) return false

        // Your shared personal events carry your name for the groups that see them.
        val mine = db.collection(EventRepository.EVENTS).whereArrayContains("memberIds", uid).get().await().documents
            .filter { it.getString("proposerId") == uid }
        val mirrors = mine.flatMap { event ->
            (event.get("sharedGroupIds") as? List<*>)?.filterIsInstance<String>().orEmpty().map { groupId ->
                db.collection(GroupRepository.GROUPS).document(groupId)
                    .collection(EventRepository.SHARED_EVENTS).document(event.id)
            }
        }
        mirrors.chunked(450).forEach { chunk ->
            db.batch().apply { chunk.forEach { update(it, "ownerName", username) } }.commit().await()
        }
        return true
    }

    fun logOut() {
        auth.signOut()
    }

    companion object {
        const val USERS = "users"
        /** usernames/{usernameLower} = { uid }: who has each name, so names stay unique. */
        const val USERNAMES = "usernames"
    }
}

/** Someone already has that username. */
class UsernameTakenException : Exception()
