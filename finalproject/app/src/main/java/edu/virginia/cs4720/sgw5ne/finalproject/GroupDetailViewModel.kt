package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import edu.virginia.cs4720.sgw5ne.finalproject.data.Event
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.FriendRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.Group
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupInvite
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupInviteRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.InviteStatus
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserSummary
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

data class GroupMember(
    val uid: String,
    val username: String,
    val isOwner: Boolean,
    val isAdmin: Boolean,
)

/** One-time messages on the group page, shown in a snackbar, then cleared. */
sealed interface GroupMessage {
    /** The invite went straight to them. */
    data class Invited(val username: String) : GroupMessage

    /** The invite is waiting for an admin to approve it. */
    data class SentForApproval(val username: String) : GroupMessage
    data class Failed(@StringRes val errorRes: Int) : GroupMessage
}

data class GroupDetailUiState(
    val group: Group? = null,
    val members: List<GroupMember> = emptyList(),
    /** Today onward, soonest first. */
    val events: List<Event> = emptyList(),
    /** Before today, most recent first, so their photos and videos stay reachable. */
    val pastEvents: List<Event> = emptyList(),
    val isLoading: Boolean = true,
    /** Loaded, but the group doesn't exist (or you can no longer see it). */
    val isMissing: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val myUid: String? = null,
    // "Invite friends" dialog
    val friends: List<UserSummary> = emptyList(),
    /** Invites you've sent for this group that haven't been answered yet. */
    val mySentInvites: List<GroupInvite> = emptyList(),
    val showInviteDialog: Boolean = false,
    /** The friend an invite is being sent to right now. */
    val invitingUid: String? = null,
    // Settings dialog (admins)
    val showSettings: Boolean = false,
    val isSavingSettings: Boolean = false,
    val message: GroupMessage? = null,
) {
    val isAdmin: Boolean get() = myUid != null && group?.adminIds?.contains(myUid) == true

    /** Your friends who aren't in this group yet: the ones you can invite. */
    val invitableFriends: List<UserSummary>
        get() = friends.filter { friend -> group?.memberIds?.contains(friend.uid) != true }

    /** Your pending invite to [uid] for this group, if any. */
    fun pendingInviteTo(uid: String): GroupInvite? = mySentInvites.firstOrNull { it.invitee.uid == uid }
}

/** The group page. The group id comes from the navigation route ("group/{groupId}"). */
class GroupDetailViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val groupRepository = GroupRepository()
    private val eventRepository = EventRepository()
    private val userRepository = UserRepository()
    private val friendRepository = FriendRepository()
    private val inviteRepository = GroupInviteRepository()

    val groupId: String = checkNotNull(savedStateHandle[ARG_GROUP_ID])

    private val _uiState = MutableStateFlow(GroupDetailUiState(myUid = FirebaseAuth.getInstance().currentUser?.uid))
    val uiState: StateFlow<GroupDetailUiState> = _uiState.asStateFlow()

    /** Member ids we last looked up usernames for, so we only refetch when membership changes. */
    private var loadedMemberIds: List<String>? = null

    init {
        viewModelScope.launch {
            groupRepository.observeGroup(groupId)
                .catch { e -> _uiState.update { it.copy(isLoading = false, errorRes = firebaseErrorMessage(e)) } }
                .collect { group ->
                    _uiState.update { it.copy(group = group, isLoading = false, isMissing = group == null) }
                    if (group != null && group.memberIds != loadedMemberIds) loadMembers(group)
                }
        }
        viewModelScope.launch {
            eventRepository.observeGroupEvents(groupId, upcomingOnly = false)
                .catch { e -> _uiState.update { it.copy(errorRes = firebaseErrorMessage(e)) } }
                .collect { all ->
                    // Same cut-off as Home: an event counts as upcoming for the whole day it's on.
                    val startOfToday = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    val (upcoming, past) = all.partition { it.startMillis >= startOfToday }
                    _uiState.update { it.copy(events = upcoming, pastEvents = past.sortedByDescending { e -> e.startMillis }) }
                }
        }
        viewModelScope.launch {
            friendRepository.observeFriends()
                .catch { emit(emptyList()) }
                .collect { friends -> _uiState.update { it.copy(friends = friends) } }
        }
        viewModelScope.launch {
            inviteRepository.observeMySentInvites(groupId)
                .catch { emit(emptyList()) }
                .collect { invites -> _uiState.update { it.copy(mySentInvites = invites) } }
        }
    }

    private fun loadMembers(group: Group) {
        loadedMemberIds = group.memberIds
        viewModelScope.launch {
            val names = runCatching { userRepository.usernames(group.memberIds) }.getOrDefault(emptyMap())
            val members = group.memberIds.map { uid ->
                GroupMember(
                    uid = uid,
                    username = names[uid].orEmpty(),
                    isOwner = uid == group.ownerId,
                    isAdmin = uid in group.adminIds,
                )
            }
                // Owner first, then admins, then everyone else alphabetically.
                .sortedWith(compareBy({ !it.isOwner }, { !it.isAdmin }, { it.username.lowercase() }))
            _uiState.update { it.copy(members = members) }
        }
    }

    fun openInviteDialog() {
        _uiState.update { it.copy(showInviteDialog = true) }
    }

    fun dismissInviteDialog() {
        if (_uiState.value.invitingUid != null) return
        _uiState.update { it.copy(showInviteDialog = false) }
    }

    /** Invites [friend]. The dialog stays open so you can invite several people. */
    fun inviteFriend(friend: UserSummary) {
        val group = _uiState.value.group ?: return
        if (_uiState.value.invitingUid != null) return
        _uiState.update { it.copy(invitingUid = friend.uid) }
        viewModelScope.launch {
            val message = try {
                when (inviteRepository.invite(group, friend)) {
                    InviteStatus.AWAITING_INVITEE -> GroupMessage.Invited(friend.username)
                    InviteStatus.AWAITING_ADMIN -> GroupMessage.SentForApproval(friend.username)
                }
            } catch (e: Exception) {
                GroupMessage.Failed(firebaseErrorMessage(e))
            }
            _uiState.update { it.copy(invitingUid = null, message = message) }
        }
    }

    fun openSettings() {
        _uiState.update { it.copy(showSettings = true) }
    }

    fun dismissSettings() {
        if (_uiState.value.isSavingSettings) return
        _uiState.update { it.copy(showSettings = false) }
    }

    /** Saved as soon as the switch is flipped; the group listener updates the switch. */
    fun setRequireAdminApproval(required: Boolean) {
        if (_uiState.value.isSavingSettings) return
        _uiState.update { it.copy(isSavingSettings = true) }
        viewModelScope.launch {
            try {
                groupRepository.setRequireAdminApproval(groupId, required)
                _uiState.update { it.copy(isSavingSettings = false) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isSavingSettings = false, message = GroupMessage.Failed(firebaseErrorMessage(e)))
                }
            }
        }
    }

    fun onMessageShown() {
        _uiState.update { it.copy(message = null) }
    }

    companion object {
        const val ARG_GROUP_ID = "groupId"
    }
}
