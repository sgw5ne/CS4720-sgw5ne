package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.virginia.cs4720.sgw5ne.finalproject.data.Event
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.Group
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GroupMember(
    val uid: String,
    val username: String,
    val isOwner: Boolean,
    val isAdmin: Boolean,
)

data class GroupDetailUiState(
    val group: Group? = null,
    val members: List<GroupMember> = emptyList(),
    val events: List<Event> = emptyList(),
    val isLoading: Boolean = true,
    /** Loaded, but the group doesn't exist (or you can no longer see it). */
    val isMissing: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

/** The group page. The group id comes from the navigation route ("group/{groupId}"). */
class GroupDetailViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val groupRepository = GroupRepository()
    private val eventRepository = EventRepository()
    private val userRepository = UserRepository()

    val groupId: String = checkNotNull(savedStateHandle[ARG_GROUP_ID])

    private val _uiState = MutableStateFlow(GroupDetailUiState())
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
            eventRepository.observeGroupEvents(groupId)
                .catch { e -> _uiState.update { it.copy(errorRes = firebaseErrorMessage(e)) } }
                .collect { events -> _uiState.update { it.copy(events = events) } }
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

    companion object {
        const val ARG_GROUP_ID = "groupId"
    }
}
