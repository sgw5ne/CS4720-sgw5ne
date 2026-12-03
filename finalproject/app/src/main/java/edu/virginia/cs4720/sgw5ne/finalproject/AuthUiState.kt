package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes

/** Shared state for the Log In and Sign Up screens. Lives in a ViewModel, so it survives rotation. */
data class AuthUiState(
    val isLoading: Boolean = false,
    /** Something went wrong (shown in the error color). */
    @StringRes val errorRes: Int? = null,
    /** Neutral feedback, e.g. "reset email sent". */
    @StringRes val infoRes: Int? = null,
    /** Set once auth succeeds; the screen navigates to Home when it sees this. */
    val isSignedIn: Boolean = false,
)
