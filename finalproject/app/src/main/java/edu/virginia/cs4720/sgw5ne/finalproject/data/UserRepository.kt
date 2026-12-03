package edu.virginia.cs4720.sgw5ne.finalproject.data

import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/** Another user, as shown in search results. */
data class UserSummary(
    val uid: String,
    val username: String,
)

/** Looks up other users' public profile info from Firestore `users`. */
class UserRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val users get() = db.collection(AuthRepository.USERS)

    /** uid → username for each of [uids]. Unknown users are left out. */
    suspend fun usernames(uids: List<String>): Map<String, String> =
        uids.distinct()
            // Firestore's "in" filter takes at most 30 values per query.
            .chunked(30)
            .flatMap { chunk ->
                users.whereIn(FieldPath.documentId(), chunk).get().await().documents
            }
            .mapNotNull { doc -> doc.getString("username")?.let { doc.id to it } }
            .toMap()

    /**
     * Users whose username starts with [prefix] (case-insensitive), alphabetically.
     * Uses the lowercase `usernameLower` copy saved at sign-up; a single-field range query,
     * so no composite index is needed.
     */
    suspend fun searchByUsername(prefix: String, limit: Long = SEARCH_LIMIT): List<UserSummary> {
        val lower = prefix.lowercase()
        if (lower.isEmpty()) return emptyList()
        return users
            .orderBy("usernameLower")
            .startAt(lower)
            //  sorts after every character usernames can contain, so this is "starts with".
            .endAt(lower + "")
            .limit(limit)
            .get().await().documents
            .mapNotNull { doc -> doc.getString("username")?.let { UserSummary(doc.id, it) } }
    }

    companion object {
        const val SEARCH_LIMIT = 20L
    }
}
