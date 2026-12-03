package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import edu.virginia.cs4720.sgw5ne.finalproject.data.ChatRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.ChatSummary
import edu.virginia.cs4720.sgw5ne.finalproject.data.FriendRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.MessageRequest
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserSummary
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MessagesUiState(
    val chats: List<ChatSummary> = emptyList(),
    val requests: List<MessageRequest> = emptyList(),
    /** For "New message": DMs are started with friends (others get a request from their profile). */
    val friends: List<UserSummary> = emptyList(),
    val isLoading: Boolean = true,
    @StringRes val errorRes: Int? = null,
)

/** Messages and Message requests: your group chats and DMs, and requests waiting on you. */
class MessagesViewModel(
    private val chatRepository: ChatRepository = ChatRepository(),
    friendRepository: FriendRepository = FriendRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(MessagesUiState())
    val uiState: StateFlow<MessagesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            chatRepository.observeInbox()
                .catch { e -> _uiState.update { it.copy(isLoading = false, errorRes = firebaseErrorMessage(e)) } }
                .collect { inbox ->
                    _uiState.update {
                        it.copy(chats = inbox.chats, requests = inbox.requests, isLoading = false, errorRes = null)
                    }
                }
        }
        viewModelScope.launch {
            friendRepository.observeFriends()
                .catch { emit(emptyList()) }
                .collect { friends -> _uiState.update { it.copy(friends = friends) } }
        }
    }
}

/** Unread chats plus message requests, for the Messages tab's badge. Follows sign-in. */
@OptIn(ExperimentalCoroutinesApi::class)
class MessagesBadgeViewModel(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : ViewModel() {

    val count: StateFlow<Int> = signedInUid()
        .flatMapLatest { uid ->
            if (uid == null) flowOf(0)
            // A new repository per user, so its queries use the current uid.
            else ChatRepository().observeInbox()
                .map { it.unreadCount + it.requests.size }
                .catch { emit(0) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private fun signedInUid(): Flow<String?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()
}
