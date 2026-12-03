package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.virginia.cs4720.sgw5ne.finalproject.data.AuthRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChooseUsernameUiState(
    val isLoading: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** The profile exists: go Home. */
    val isDone: Boolean = false,
    /** They backed out and were signed out: go back to the welcome screen. */
    val isCancelled: Boolean = false,
)

/** The last step of signing up with Google: picking the username everyone else sees. */
class ChooseUsernameViewModel(
    private val repository: AuthRepository = AuthRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChooseUsernameUiState())
    val uiState: StateFlow<ChooseUsernameUiState> = _uiState.asStateFlow()

    /** A starting suggestion from their email ("jane.doe@gmail.com" → "jane.doe"), if it fits the rules. */
    val suggestion: String = repository.currentUser?.email.orEmpty()
        .substringBefore('@')
        .filter { it.isLetterOrDigit() && it.code < 128 || it == '.' || it == '_' }
        .take(20)
        .takeIf { SignUpViewModel.USERNAME_PATTERN.matches(it) }
        .orEmpty()

    fun submit(username: String) {
        val trimmed = username.trim()
        val error = when {
            trimmed.isEmpty() -> R.string.error_fill_all_fields
            !SignUpViewModel.USERNAME_PATTERN.matches(trimmed) -> R.string.error_invalid_username
            else -> null
        }
        if (error != null) {
            _uiState.update { it.copy(errorRes = error) }
            return
        }
        _uiState.update { it.copy(isLoading = true, errorRes = null) }
        viewModelScope.launch {
            try {
                repository.createProfile(trimmed)
                _uiState.update { it.copy(isLoading = false, isDone = true) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorRes = firebaseErrorMessage(e)) }
            }
        }
    }

    /** Deletes the new account (it has no username yet) and signs out. */
    fun cancel() {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, errorRes = null) }
        viewModelScope.launch {
            repository.abandonSignUp()
            _uiState.update { it.copy(isLoading = false, isCancelled = true) }
        }
    }
}
