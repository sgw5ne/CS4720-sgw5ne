package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import edu.virginia.cs4720.sgw5ne.finalproject.data.FriendRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.FriendRequest
import edu.virginia.cs4720.sgw5ne.finalproject.data.Group
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.ProfileRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserProfile
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserSummary
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UserProfileUiState(
    val uid: String = "",
    val username: String = "",
    /** Their display name, pronouns, bio and picture. */
    val profile: UserProfile? = null,
    val isMe: Boolean = false,
    val isLoading: Boolean = true,
    /** The account doesn't exist (anymore). */
    val isMissing: Boolean = false,
    val connection: Connection = Connection.NONE,
    /** Groups you're both in. */
    val sharedGroups: List<Group> = emptyList(),
    /** Their friends, shown only once you're friends (friends of friends). */
    val theirFriends: List<UserSummary> = emptyList(),
    /** A friend action is running. */
    val isWorking: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

/** Someone else's profile: friend them, message them, see shared groups and (as friends) their friends. */
@OptIn(ExperimentalCoroutinesApi::class)
class UserProfileViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val uid: String = checkNotNull(savedStateHandle[ARG_UID])
    private val myUid = FirebaseAuth.getInstance().currentUser?.uid
    private val friendRepository = FriendRepository()

    private val _uiState = MutableStateFlow(UserProfileUiState(uid = uid, isMe = uid == myUid))
    val uiState: StateFlow<UserProfileUiState> = _uiState.asStateFlow()

    private var friends: List<UserSummary> = emptyList()
    private var incoming: List<FriendRequest> = emptyList()
    private var outgoing: List<FriendRequest> = emptyList()
    private var theirFriendsJob: Job? = null

    init {
        viewModelScope.launch {
            ProfileRepository().observeProfile(uid)
                .catch { e -> _uiState.update { it.copy(isLoading = false, errorRes = firebaseErrorMessage(e)) } }
                .collect { profile ->
                    _uiState.update {
                        it.copy(
                            username = profile?.username.orEmpty(),
                            profile = profile,
                            isMissing = profile == null,
                            isLoading = false,
                        )
                    }
                }
        }
        viewModelScope.launch {
            friendRepository.observeFriends().catch { }.collect { friends = it; refreshConnection() }
        }
        viewModelScope.launch {
            friendRepository.observeIncomingRequests().catch { }.collect { incoming = it; refreshConnection() }
        }
        viewModelScope.launch {
            friendRepository.observeOutgoingRequests().catch { }.collect { outgoing = it; refreshConnection() }
        }
        viewModelScope.launch {
            GroupRepository().observeMyGroups().catch { }.collect { groups ->
                _uiState.update { state -> state.copy(sharedGroups = groups.filter { uid in it.memberIds }) }
            }
        }
    }

    private fun refreshConnection() {
        val connection = when {
            friends.any { it.uid == uid } -> Connection.FRIENDS
            incoming.any { it.user.uid == uid } -> Connection.REQUEST_RECEIVED
            outgoing.any { it.user.uid == uid } -> Connection.REQUEST_SENT
            else -> Connection.NONE
        }
        _uiState.update { it.copy(connection = connection) }
        // Their friend list is only readable by their friends.
        if (connection == Connection.FRIENDS && theirFriendsJob == null) {
            theirFriendsJob = viewModelScope.launch {
                friendRepository.observeFriendsOf(uid)
                    .catch { emit(emptyList()) }
                    .collect { list -> _uiState.update { it.copy(theirFriends = list.filter { f -> f.uid != myUid }) } }
            }
        } else if (connection != Connection.FRIENDS) {
            theirFriendsJob?.cancel()
            theirFriendsJob = null
            _uiState.update { it.copy(theirFriends = emptyList()) }
        }
    }

    fun addFriend() = run { friendRepository.sendRequest(UserSummary(uid, _uiState.value.username)) }

    fun acceptFriend() = run {
        incoming.firstOrNull { it.user.uid == uid }?.let { friendRepository.accept(it) }
    }

    fun removeFriend() = run { friendRepository.removeFriend(uid) }

    private fun run(action: suspend () -> Unit) {
        if (_uiState.value.isWorking) return
        _uiState.update { it.copy(isWorking = true, errorRes = null) }
        viewModelScope.launch {
            try {
                action()
                _uiState.update { it.copy(isWorking = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isWorking = false, errorRes = firebaseErrorMessage(e)) }
            }
        }
    }

    companion object {
        const val ARG_UID = "uid"
    }
}
