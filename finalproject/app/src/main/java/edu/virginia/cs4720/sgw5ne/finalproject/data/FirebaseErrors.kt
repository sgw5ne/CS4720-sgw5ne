package edu.virginia.cs4720.sgw5ne.finalproject.data

import androidx.annotation.StringRes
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
    is FirebaseAuthUserCollisionException -> R.string.error_email_in_use
    is FirebaseAuthInvalidUserException,
    is FirebaseAuthInvalidCredentialsException -> R.string.error_wrong_credentials
    is FirebaseFirestoreException -> when (e.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> R.string.error_permission
        FirebaseFirestoreException.Code.UNAVAILABLE -> R.string.error_network
        else -> R.string.error_generic
    }
    is UsernameTakenException -> R.string.error_username_taken
    is MediaTooLargeException -> R.string.event_media_too_large
    is UnsupportedMediaException -> R.string.event_media_unsupported
    else -> R.string.error_generic
}
