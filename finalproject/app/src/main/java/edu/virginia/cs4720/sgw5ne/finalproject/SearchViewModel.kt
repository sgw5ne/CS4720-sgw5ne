package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import edu.virginia.cs4720.sgw5ne.finalproject.data.FriendRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.FriendRequest
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserSummary
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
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

/** Where you stand with someone in the search results. */
enum class Connection { NONE, FRIENDS, REQUEST_SENT, REQUEST_RECEIVED }

data class SearchUiState(
    val query: String = "",
    val results: List<UserSummary> = emptyList(),
    val isSearching: Boolean = false,
    @StringRes val searchErrorRes: Int? = null,
    val friends: List<UserSummary> = emptyList(),
    val incomingRequests: List<FriendRequest> = emptyList(),
    val outgoingRequests: List<FriendRequest> = emptyList(),
    /** The person a friend action is running for; their buttons are disabled meanwhile. */
    val busyUid: String? = null,
    /** A friend action that failed, shown once in a snackbar, then cleared. */
    @StringRes val actionErrorRes: Int? = null,
) {
    fun connectionWith(uid: String): Connection = when {
        friends.any { it.uid == uid } -> Connection.FRIENDS
        incomingRequests.any { it.user.uid == uid } -> Connection.REQUEST_RECEIVED
        outgoingRequests.any { it.user.uid == uid } -> Connection.REQUEST_SENT
        else -> Connection.NONE
    }
}

/**
 * Search: find people by username and add them as friends. Friends can then be
 * added to your groups from each group's page.
 */
@OptIn(FlowPreview::class)
class SearchViewModel(
    private val userRepository: UserRepository = UserRepository(),
    private val friendRepository: FriendRepository = FriendRepository(),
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
        collectInto(friendRepository.observeFriends()) { copy(friends = it) }
        collectInto(friendRepository.observeIncomingRequests()) { copy(incomingRequests = it) }
        collectInto(friendRepository.observeOutgoingRequests()) { copy(outgoingRequests = it) }
    }

    private fun <T> collectInto(flow: Flow<List<T>>, apply: SearchUiState.(List<T>) -> SearchUiState) {
        viewModelScope.launch {
            flow
                // A list that fails to load just stays empty; search still works.
                .catch { emit(emptyList()) }
                .collect { list -> _uiState.update { it.apply(list) } }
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

    fun addFriend(user: UserSummary) = runFor(user.uid) { friendRepository.sendRequest(user) }

    /** Accepts a request from [user], whether tapped in the requests list or in search results. */
    fun acceptRequestFrom(user: UserSummary) {
        val request = _uiState.value.incomingRequests.firstOrNull { it.user.uid == user.uid } ?: return
        runFor(user.uid) { friendRepository.accept(request) }
    }

    fun declineRequest(request: FriendRequest) = runFor(request.user.uid) { friendRepository.deleteRequest(request) }

    fun cancelRequest(request: FriendRequest) = runFor(request.user.uid) { friendRepository.deleteRequest(request) }

    /** Runs one friend action at a time; the lists update themselves from Firestore afterwards. */
    private fun runFor(uid: String, action: suspend () -> Unit) {
        if (_uiState.value.busyUid != null) return
        _uiState.update { it.copy(busyUid = uid, actionErrorRes = null) }
        viewModelScope.launch {
            try {
                action()
                _uiState.update { it.copy(busyUid = null) }
            } catch (e: Exception) {
                _uiState.update { it.copy(busyUid = null, actionErrorRes = firebaseErrorMessage(e)) }
            }
        }
    }

    fun onActionErrorShown() {
        _uiState.update { it.copy(actionErrorRes = null) }
    }

    private companion object {
        const val SEARCH_DELAY_MS = 300L
    }
}
