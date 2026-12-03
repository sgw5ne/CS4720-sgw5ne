package edu.virginia.cs4720.sgw5ne.finalproject.data

import androidx.annotation.StringRes
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestoreException
import edu.virginia.cs4720.sgw5ne.finalproject.R

/** Turns any Firebase (Auth or Firestore) exception into a message the user can act on. */
@StringRes
fun firebaseErrorMessage(e: Throwable): Int = when (e) {
    is FirebaseNetworkException -> R.string.error_network
    is FirebaseAuthWeakPasswordException -> R.string.error_weak_password
    // Signing in with Google for an email that already has a password account (non-Gmail).
    is FirebaseAuthUserCollisionException ->
        if (e.errorCode == "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL") R.string.google_email_has_password
        else R.string.error_email_in_use
    // Confirming with a different Google account than the one signed in.
    is FirebaseAuthInvalidUserException ->
        if (e.errorCode == "ERROR_USER_MISMATCH") R.string.google_wrong_account
        else R.string.error_wrong_credentials
    is FirebaseAuthInvalidCredentialsException -> R.string.error_wrong_credentials
    is FirebaseFirestoreException -> when (e.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> R.string.error_permission
        FirebaseFirestoreException.Code.UNAVAILABLE -> R.string.error_network
        else -> R.string.error_generic
    }
    is UsernameTakenException -> R.string.error_username_taken
    is GoogleSignInNotConfiguredException -> R.string.google_not_configured
    is NoCredentialException -> R.string.google_no_account
    is GetCredentialException -> R.string.google_failed
    is MediaTooLargeException -> R.string.event_media_too_large
    is UnsupportedMediaException -> R.string.event_media_unsupported
    else -> R.string.error_generic
}
