package edu.virginia.cs4720.sgw5ne.finalproject

import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.virginia.cs4720.sgw5ne.finalproject.data.AuthRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SignUpViewModel(
    private val repository: AuthRepository = AuthRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun signUp(username: String, email: String, password: String, confirmPassword: String) {
        val trimmedUsername = username.trim()
        val trimmedEmail = email.trim()
        val validationError = when {
            trimmedUsername.isEmpty() || trimmedEmail.isEmpty() || password.isEmpty() ->
                R.string.error_fill_all_fields
            !USERNAME_PATTERN.matches(trimmedUsername) -> R.string.error_invalid_username
            !Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches() -> R.string.error_invalid_email
            password.length < MIN_PASSWORD_LENGTH -> R.string.error_weak_password
            password != confirmPassword -> R.string.error_passwords_dont_match
            else -> null
        }
        if (validationError != null) {
            _uiState.update { it.copy(errorRes = validationError) }
            return
        }

        _uiState.update { it.copy(isLoading = true, errorRes = null) }
        viewModelScope.launch {
            try {
                repository.signUp(trimmedUsername, trimmedEmail, password)
                _uiState.update { it.copy(isLoading = false, isSignedIn = true) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorRes = firebaseErrorMessage(e)) }
            }
        }
    }

    companion object {
        /** Firebase Auth's own minimum. */
        private const val MIN_PASSWORD_LENGTH = 6

        /** 3–20 letters, numbers, dots or underscores (so "@username" reads cleanly). */
        val USERNAME_PATTERN = Regex("^[A-Za-z0-9._]{3,20}$")
    }
}
