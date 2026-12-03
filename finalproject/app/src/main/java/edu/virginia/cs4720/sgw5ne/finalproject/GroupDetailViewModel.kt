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

    /** Something worked: [textRes] with [arg] (a username or group name) filled in. */
    data class Done(@StringRes val textRes: Int, val arg: String = "") : GroupMessage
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
    /** A member change (remove, admin, owner) or leaving is running. */
    val isManaging: Boolean = false,
    /** You left the group; the screen goes back. */
    val hasLeft: Boolean = false,
) {
    val isOwner: Boolean get() = myUid != null && group?.ownerId == myUid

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

    /** Usernames of members so far; only new members are looked up. */
    private var memberNames: Map<String, String> = emptyMap()

    init {
        viewModelScope.launch {
            groupRepository.observeGroup(groupId)
                .catch { e -> _uiState.update { it.copy(isLoading = false, errorRes = firebaseErrorMessage(e)) } }
                .collect { group ->
                    _uiState.update { it.copy(group = group, isLoading = false, isMissing = group == null) }
                    // Roles change too (admins, owner), so rebuild the list on every update.
                    if (group != null) loadMembers(group)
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
        viewModelScope.launch {
            val missing = group.memberIds.filter { it !in memberNames }
            if (missing.isNotEmpty()) {
                memberNames = memberNames + runCatching { userRepository.usernames(missing) }.getOrDefault(emptyMap())
            }
            val names = memberNames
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

    /** Admins: renames the group (and the name shown on its events and invites). */
    fun rename(name: String) {
        val trimmed = name.trim()
        val error = when {
            trimmed.isEmpty() -> R.string.groups_error_name_required
            trimmed.length > GroupRepository.MAX_NAME_LENGTH -> R.string.groups_error_name_too_long
            else -> null
        }
        if (error != null) {
            _uiState.update { it.copy(message = GroupMessage.Failed(error)) }
            return
        }
        manage(GroupMessage.Done(R.string.group_renamed, trimmed)) { groupRepository.rename(groupId, trimmed) }
    }

    fun leave() = manage(null) {
        groupRepository.leave(groupId)
        _uiState.update { it.copy(hasLeft = true) }
    }

    /** Owner: deletes the group for everyone; the page then closes (like leaving). */
    fun deleteGroup() = manage(null) {
        groupRepository.deleteGroup(groupId)
        _uiState.update { it.copy(hasLeft = true, showSettings = false) }
    }

    fun removeMember(member: GroupMember) =
        manage(GroupMessage.Done(R.string.group_member_removed, member.username)) {
            groupRepository.removeMember(groupId, member.uid)
        }

    fun setAdmin(member: GroupMember, admin: Boolean) =
        manage(GroupMessage.Done(if (admin) R.string.group_admin_added else R.string.group_admin_removed, member.username)) {
            groupRepository.setAdmin(groupId, member.uid, admin)
        }

    fun transferOwnership(member: GroupMember) =
        manage(GroupMessage.Done(R.string.group_owner_changed, member.username)) {
            groupRepository.transferOwnership(groupId, member.uid)
        }

    private fun manage(success: GroupMessage?, action: suspend () -> Unit) {
        if (_uiState.value.isManaging) return
        _uiState.update { it.copy(isManaging = true) }
        viewModelScope.launch {
            try {
                action()
                _uiState.update { it.copy(isManaging = false, message = success ?: it.message) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isManaging = false, message = GroupMessage.Failed(firebaseErrorMessage(e))) }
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
