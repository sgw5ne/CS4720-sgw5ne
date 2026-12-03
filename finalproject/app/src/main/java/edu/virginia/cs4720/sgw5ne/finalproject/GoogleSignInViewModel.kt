package edu.virginia.cs4720.sgw5ne.finalproject

import android.content.Context
import androidx.annotation.StringRes
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.virginia.cs4720.sgw5ne.finalproject.data.AuthRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.GoogleSignIn
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where a finished Google sign-in goes next. */
enum class GoogleSignInResult {
    /** A returning account: straight to Home. */
    SIGNED_IN,
    /** A new account: it needs a username first. */
    NEEDS_USERNAME,
}

data class GoogleSignInUiState(
    val isLoading: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val result: GoogleSignInResult? = null,
)

/** The "Continue with Google" button on the welcome, Log In and Sign Up screens. */
class GoogleSignInViewModel(
    private val repository: AuthRepository = AuthRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(GoogleSignInUiState())
    val uiState: StateFlow<GoogleSignInUiState> = _uiState.asStateFlow()

    /** [activityContext] must be the Activity: Google's account picker opens over it. */
    fun signIn(activityContext: Context) {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, errorRes = null) }
        viewModelScope.launch {
            try {
                val idToken = GoogleSignIn.idToken(activityContext)
                val needsUsername = repository.signInWithGoogle(idToken)
                val result = if (needsUsername) GoogleSignInResult.NEEDS_USERNAME else GoogleSignInResult.SIGNED_IN
                _uiState.update { it.copy(isLoading = false, result = result) }
            } catch (_: GetCredentialCancellationException) {
                // They closed the account picker: nothing to report.
                _uiState.update { it.copy(isLoading = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorRes = firebaseErrorMessage(e)) }
            }
        }
    }
}
