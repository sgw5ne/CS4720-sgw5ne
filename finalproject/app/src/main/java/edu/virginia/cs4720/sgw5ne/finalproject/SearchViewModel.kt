package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import edu.virginia.cs4720.sgw5ne.finalproject.data.Group
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.InviteRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserSummary
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A just-sent invite, shown once in a snackbar, then cleared. */
data class SentInvite(val username: String, val groupName: String)

data class SearchUiState(
    val query: String = "",
    val results: List<UserSummary> = emptyList(),
    val isSearching: Boolean = false,
    @StringRes val searchErrorRes: Int? = null,
    /** Your groups, offered in the invite dialog. */
    val myGroups: List<Group> = emptyList(),
    /** The person the invite dialog is open for; null = dialog closed. */
    val inviteTarget: UserSummary? = null,
    /** The group an invite is being sent to right now. */
    val sendingToGroupId: String? = null,
    @StringRes val inviteErrorRes: Int? = null,
    val sentInvite: SentInvite? = null,
)

/** Search: find people by username and invite them to one of your groups. */
@OptIn(FlowPreview::class)
class SearchViewModel(
    private val userRepository: UserRepository = UserRepository(),
    private val groupRepository: GroupRepository = GroupRepository(),
    private val inviteRepository: InviteRepository = InviteRepository(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            _uiState
                // Usernames are matched without the "@" people tend to type, and case-insensitively.
                .map { it.query.trim().removePrefix("@").lowercase() }
                .distinctUntilChanged()
                // Wait for a pause in typing instead of querying on every keystroke.
                .debounce(SEARCH_DELAY_MS)
                .collectLatest { search(it) }
        }
        viewModelScope.launch {
            groupRepository.observeMyGroups()
                .catch { emit(emptyList()) }
                .collect { groups -> _uiState.update { it.copy(myGroups = groups) } }
        }
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    private suspend fun search(prefix: String) {
        if (prefix.isEmpty()) {
            _uiState.update { it.copy(results = emptyList(), isSearching = false, searchErrorRes = null) }
            return
        }
        _uiState.update { it.copy(isSearching = true, searchErrorRes = null) }
        try {
            val myUid = auth.currentUser?.uid
            val results = userRepository.searchByUsername(prefix).filter { it.uid != myUid }
            _uiState.update { it.copy(results = results, isSearching = false) }
        } catch (e: CancellationException) {
            throw e // a newer query replaced this one
        } catch (e: Exception) {
            _uiState.update { it.copy(isSearching = false, searchErrorRes = firebaseErrorMessage(e)) }
        }
    }

    fun openInviteDialog(user: UserSummary) {
        _uiState.update { it.copy(inviteTarget = user, inviteErrorRes = null) }
    }

    fun dismissInviteDialog() {
        if (_uiState.value.sendingToGroupId != null) return
        _uiState.update { it.copy(inviteTarget = null, inviteErrorRes = null) }
    }

    fun invite(group: Group) {
        val target = _uiState.value.inviteTarget ?: return
        if (_uiState.value.sendingToGroupId != null) return
        _uiState.update { it.copy(sendingToGroupId = group.id, inviteErrorRes = null) }
        viewModelScope.launch {
            try {
                inviteRepository.invite(group, target)
                _uiState.update {
                    it.copy(
                        sendingToGroupId = null,
                        inviteTarget = null,
                        sentInvite = SentInvite(target.username, group.name),
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(sendingToGroupId = null, inviteErrorRes = firebaseErrorMessage(e)) }
            }
        }
    }

    fun onSentInviteShown() {
        _uiState.update { it.copy(sentInvite = null) }
    }

    private companion object {
        const val SEARCH_DELAY_MS = 300L
    }
}
