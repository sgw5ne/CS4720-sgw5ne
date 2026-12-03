package edu.virginia.cs4720.sgw5ne.finalproject

import android.content.Context
import androidx.annotation.StringRes
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.virginia.cs4720.sgw5ne.finalproject.data.AccountRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.AuthRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.Event
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.FriendRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.GoogleSignIn
import edu.virginia.cs4720.sgw5ne.finalproject.data.OwnsGroupsException
import edu.virginia.cs4720.sgw5ne.finalproject.data.ProfileRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserProfile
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
    /** Your display name, pronouns, bio and picture, live. */
    val profile: UserProfile? = null,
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
    /** You sign in with Google, so deleting confirms with Google instead of a password. */
    val usesGoogle: Boolean = false,
    /** The delete-account dialog is open. */
    val isConfirmingDelete: Boolean = false,
    val isDeletingAccount: Boolean = false,
    @StringRes val deleteErrorRes: Int? = null,
    /** Groups you must hand over (or delete) before you can delete your account. */
    val deleteBlockedBy: List<String> = emptyList(),
    /** The account is gone: back to the start screen. */
    val isAccountDeleted: Boolean = false,
)

class ProfileViewModel(
    private val authRepository: AuthRepository = AuthRepository(),
    private val eventRepository: EventRepository = EventRepository(),
    private val friendRepository: FriendRepository = FriendRepository(),
    private val accountRepository: AccountRepository = AccountRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState(usesGoogle = authRepository.usesGoogle))
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        authRepository.currentUser?.uid?.let { uid ->
            viewModelScope.launch {
                // A missing profile isn't worth an error screen; the header just says "Profile".
                ProfileRepository().observeProfile(uid).catch { }.collect { profile ->
                    _uiState.update { it.copy(profile = profile, username = profile?.username ?: it.username) }
                }
            }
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

    fun confirmDeleteAccount() {
        _uiState.update { it.copy(isConfirmingDelete = true, deleteErrorRes = null, deleteBlockedBy = emptyList()) }
    }

    fun dismissDeleteAccount() {
        if (_uiState.value.isDeletingAccount) return
        _uiState.update { it.copy(isConfirmingDelete = false, deleteErrorRes = null, deleteBlockedBy = emptyList()) }
    }

    /** Deletes your account and data after checking [password]. */
    fun deleteAccount(password: String) {
        if (password.isEmpty()) {
            _uiState.update { it.copy(deleteErrorRes = R.string.profile_delete_need_password) }
            return
        }
        runDelete { accountRepository.deleteAccount(password) }
    }

    /**
     * Deletes your account and data after you confirm with your Google account (it has no
     * password). [activityContext] must be the Activity: Google's account picker opens over it.
     */
    fun deleteAccountWithGoogle(activityContext: Context) {
        runDelete { accountRepository.deleteGoogleAccount(GoogleSignIn.idToken(activityContext)) }
    }

    private fun runDelete(delete: suspend () -> Unit) {
        if (_uiState.value.isDeletingAccount) return
        _uiState.update { it.copy(isDeletingAccount = true, deleteErrorRes = null, deleteBlockedBy = emptyList()) }
        viewModelScope.launch {
            try {
                delete()
                _uiState.update { it.copy(isDeletingAccount = false, isAccountDeleted = true) }
            } catch (_: GetCredentialCancellationException) {
                // They closed Google's account picker: nothing was deleted.
                _uiState.update { it.copy(isDeletingAccount = false) }
            } catch (e: OwnsGroupsException) {
                _uiState.update { it.copy(isDeletingAccount = false, deleteBlockedBy = e.groupNames) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isDeletingAccount = false, deleteErrorRes = firebaseErrorMessage(e)) }
            }
        }
    }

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
