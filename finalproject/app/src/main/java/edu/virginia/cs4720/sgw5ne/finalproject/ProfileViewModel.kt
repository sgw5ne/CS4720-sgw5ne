package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.virginia.cs4720.sgw5ne.finalproject.data.AuthRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.Event
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.FriendRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class ProfileUiState(
    val username: String? = null,
    /** null until loaded. */
    val friendCount: Int? = null,
    /** Your events today (personal and group), soonest first. */
    val todayEvents: List<Event> = emptyList(),
    val isLoading: Boolean = true,
    @StringRes val loadErrorRes: Int? = null,
    /** The change-username dialog is open. */
    val isEditingUsername: Boolean = false,
    val isSavingUsername: Boolean = false,
    @StringRes val usernameErrorRes: Int? = null,
)

class ProfileViewModel(
    private val authRepository: AuthRepository = AuthRepository(),
    private val eventRepository: EventRepository = EventRepository(),
    private val friendRepository: FriendRepository = FriendRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            // A missing username isn't worth an error screen; the header just says "Profile".
            val username = runCatching { authRepository.currentUsername() }.getOrNull()
            _uiState.update { it.copy(username = username) }
        }
        viewModelScope.launch {
            friendRepository.observeFriends()
                .catch { emit(emptyList()) }
                .collect { friends -> _uiState.update { it.copy(friendCount = friends.size) } }
        }
        viewModelScope.launch {
            eventRepository.observeMyCalendar()
                .catch { e -> _uiState.update { it.copy(isLoading = false, loadErrorRes = firebaseErrorMessage(e)) } }
                .collect { events ->
                    val zone = ZoneId.systemDefault()
                    val today = LocalDate.now(zone)
                    val todayEvents = events.filter {
                        Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalDate() == today
                    }
                    _uiState.update { it.copy(todayEvents = todayEvents, isLoading = false, loadErrorRes = null) }
                }
        }
    }

    fun logOut() = authRepository.logOut()

    fun editUsername() {
        _uiState.update { it.copy(isEditingUsername = true, usernameErrorRes = null) }
    }

    fun dismissUsernameEditor() {
        if (_uiState.value.isSavingUsername) return
        _uiState.update { it.copy(isEditingUsername = false, usernameErrorRes = null) }
    }

    /** Same rules as sign-up: 3–20 letters, numbers, dots or underscores, and not taken. */
    fun changeUsername(username: String) {
        val trimmed = username.trim().removePrefix("@")
        if (!SignUpViewModel.USERNAME_PATTERN.matches(trimmed)) {
            _uiState.update { it.copy(usernameErrorRes = R.string.error_invalid_username) }
            return
        }
        if (trimmed == _uiState.value.username) {
            _uiState.update { it.copy(isEditingUsername = false) }
            return
        }
        _uiState.update { it.copy(isSavingUsername = true, usernameErrorRes = null) }
        viewModelScope.launch {
            try {
                if (authRepository.changeUsername(trimmed)) {
                    _uiState.update { it.copy(username = trimmed, isSavingUsername = false, isEditingUsername = false) }
                } else {
                    _uiState.update { it.copy(isSavingUsername = false, usernameErrorRes = R.string.error_username_taken) }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSavingUsername = false, usernameErrorRes = firebaseErrorMessage(e)) }
            }
        }
    }
}
