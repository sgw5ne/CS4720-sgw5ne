package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import edu.virginia.cs4720.sgw5ne.finalproject.data.AuthRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.FriendRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps your friend list (friendLists/{uid}) in step with your friendships while the app is
 * open, so your friends can see your friends on your profile. Follows sign-in.
 * On sign-in it also claims your username if your account predates username claims.
 */
class FriendListSyncViewModel(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : ViewModel() {

    init {
        viewModelScope.launch {
            signedInUid().collectLatest { uid ->
                if (uid == null) return@collectLatest
                runCatching { AuthRepository().ensureUsernameClaim() }
                val repository = FriendRepository()
                repository.observeFriends()
                    .map { friends -> friends.map { it.uid }.sorted() }
                    .distinctUntilChanged()
                    // If friendships can't load, leave the shared list as it was.
                    .catch { }
                    .collect { ids -> runCatching { repository.publishFriendList(ids) } }
            }
        }
    }

    private fun signedInUid(): Flow<String?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()
}
