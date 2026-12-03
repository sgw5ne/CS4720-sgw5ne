package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import edu.virginia.cs4720.sgw5ne.finalproject.data.FriendRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.FriendRequest
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupInvite
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupInviteRepository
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NotificationsUiState(
    /** Group invites for you to join or decline. */
    val invitesForMe: List<GroupInvite> = emptyList(),
    /** Invites to your groups (as an admin) waiting for your approval. */
    val invitesToApprove: List<GroupInvite> = emptyList(),
    /** People who want to be your friend. */
    val friendRequests: List<FriendRequest> = emptyList(),
    val isLoading: Boolean = true,
    @StringRes val loadErrorRes: Int? = null,
    /** The item an action is running for; buttons are disabled meanwhile. */
    val busyId: String? = null,
    /** Result of the last action, shown once in a snackbar, then cleared. */
    val message: NotificationMessage? = null,
) {
    val isEmpty get() = invitesForMe.isEmpty() && invitesToApprove.isEmpty() && friendRequests.isEmpty()
}

sealed interface NotificationMessage {
    data class Joined(val groupName: String) : NotificationMessage
    data class Approved(val username: String) : NotificationMessage
    data class NowFriends(val username: String) : NotificationMessage
    data class Failed(@StringRes val errorRes: Int) : NotificationMessage
}

/** Notifications tab: everything waiting on you, live from Firestore. */
class NotificationsViewModel(
    private val inviteRepository: GroupInviteRepository = GroupInviteRepository(),
    private val friendRepository: FriendRepository = FriendRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotificationsUiState())
    val uiState: StateFlow<NotificationsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                inviteRepository.observeInvitesForMe(),
                inviteRepository.observeInvitesToApprove(),
                friendRepository.observeIncomingRequests()
            ) { forMe, toApprove, requests -> Triple(forMe, toApprove, requests) }
                .catch { e -> _uiState.update { it.copy(isLoading = false, loadErrorRes = firebaseErrorMessage(e)) } }
                .collect { (forMe, toApprove, requests) ->
                    _uiState.update {
                        it.copy(
                            invitesForMe = forMe,
                            invitesToApprove = toApprove,
                            friendRequests = requests,
                            isLoading = false,
                            loadErrorRes = null,
                        )
                    }
                }
        }
    }

    fun joinGroup(invite: GroupInvite) =
        run(invite.id, NotificationMessage.Joined(invite.groupName)) { inviteRepository.accept(invite) }

    fun declineInvite(invite: GroupInvite) = run(invite.id, null) { inviteRepository.delete(invite) }

    fun approveInvite(invite: GroupInvite) =
        run(invite.id, NotificationMessage.Approved(invite.invitee.username)) { inviteRepository.approve(invite) }

    fun rejectInvite(invite: GroupInvite) = run(invite.id, null) { inviteRepository.delete(invite) }

    fun acceptFriend(request: FriendRequest) =
        run(request.id, NotificationMessage.NowFriends(request.user.username)) { friendRepository.accept(request) }

    fun declineFriend(request: FriendRequest) = run(request.id, null) { friendRepository.deleteRequest(request) }

    /** One action at a time; the lists update themselves from Firestore afterwards. */
    private fun run(id: String, onSuccess: NotificationMessage?, action: suspend () -> Unit) {
        if (_uiState.value.busyId != null) return
        _uiState.update { it.copy(busyId = id) }
        viewModelScope.launch {
            try {
                action()
                _uiState.update { it.copy(busyId = null, message = onSuccess) }
            } catch (e: Exception) {
                _uiState.update { it.copy(busyId = null, message = NotificationMessage.Failed(firebaseErrorMessage(e))) }
            }
        }
    }

    fun onMessageShown() {
        _uiState.update { it.copy(message = null) }
    }
}

/**
 * The number on the Notifications tab's badge. Lives as long as the activity, so it
 * follows sign-in and sign-out instead of being tied to one screen.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NotificationBadgeViewModel(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : ViewModel() {

    val count: StateFlow<Int> = signedInUid()
        .flatMapLatest { uid ->
            if (uid == null) flowOf(0)
            // New repositories per user, so their queries use the current uid.
            else {
                val invites = GroupInviteRepository()
                combine(
                    invites.observeInvitesForMe().catch { emit(emptyList()) },
                    invites.observeInvitesToApprove().catch { emit(emptyList()) },
                    FriendRepository().observeIncomingRequests().catch { emit(emptyList()) }
                ) { a, b, c -> a.size + b.size + c.size }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private fun signedInUid(): Flow<String?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()
}
