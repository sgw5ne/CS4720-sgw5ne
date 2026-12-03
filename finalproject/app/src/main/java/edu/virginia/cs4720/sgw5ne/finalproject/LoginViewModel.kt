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

class LoginViewModel(
    private val repository: AuthRepository = AuthRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun logIn(email: String, password: String) {
        val trimmedEmail = email.trim()
        val validationError = when {
            trimmedEmail.isEmpty() || password.isEmpty() -> R.string.error_fill_all_fields
            !Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches() -> R.string.error_invalid_email
            else -> null
        }
        if (validationError != null) {
            _uiState.update { it.copy(errorRes = validationError, infoRes = null) }
            return
        }

        _uiState.update { it.copy(isLoading = true, errorRes = null, infoRes = null) }
        viewModelScope.launch {
            try {
                repository.logIn(trimmedEmail, password)
                _uiState.update { it.copy(isLoading = false, isSignedIn = true) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorRes = firebaseErrorMessage(e)) }
            }
        }
    }

    fun sendPasswordReset(email: String) {
        val trimmedEmail = email.trim()
        if (!Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches()) {
            _uiState.update { it.copy(errorRes = R.string.error_reset_needs_email, infoRes = null) }
            return
        }

        _uiState.update { it.copy(isLoading = true, errorRes = null, infoRes = null) }
        viewModelScope.launch {
            try {
                repository.sendPasswordReset(trimmedEmail)
                _uiState.update { it.copy(isLoading = false, infoRes = R.string.login_reset_sent) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorRes = firebaseErrorMessage(e)) }
            }
        }
    }
}
