package edu.virginia.cs4720.sgw5ne.finalproject.data

import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/** Looks up other users' public profile info from Firestore `users`. */
class UserRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    /** uid → username for each of [uids]. Unknown users are left out. */
    suspend fun usernames(uids: List<String>): Map<String, String> =
        uids.distinct()
            // Firestore's "in" filter takes at most 30 values per query.
            .chunked(30)
            .flatMap { chunk ->
                db.collection(AuthRepository.USERS)
                    .whereIn(FieldPath.documentId(), chunk)
                    .get().await().documents
            }
            .mapNotNull { doc -> doc.getString("username")?.let { doc.id to it } }
            .toMap()
}
