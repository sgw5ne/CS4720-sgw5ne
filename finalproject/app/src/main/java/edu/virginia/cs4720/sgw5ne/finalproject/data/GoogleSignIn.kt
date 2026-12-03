package edu.virginia.cs4720.sgw5ne.finalproject.data

import android.annotation.SuppressLint
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/** Google sign-in isn't turned on for this Firebase project yet (no web client ID in google-services.json). */
class GoogleSignInNotConfiguredException : Exception()

/**
 * "Sign in with Google" through Android's Credential Manager: shows Google's account picker and
 * returns an ID token, which [AuthRepository.signInWithGoogle] trades for a Firebase sign-in.
 */
object GoogleSignIn {
    /**
     * The project's web client ID. The google-services plugin writes it into the app's resources
     * once Google sign-in is enabled in the Firebase console and google-services.json is
     * downloaded again; until then there's none, and Google sign-in can't work.
     */
    @SuppressLint("DiscouragedApi") // looked up by name: the resource only exists once it's set up
    fun webClientId(context: Context): String? {
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        return if (id == 0) null else context.getString(id).takeIf { it.isNotBlank() }
    }

    /**
     * Asks the person to pick a Google account and returns its ID token.
     * [activityContext] must be an Activity: the picker is shown over it.
     * @throws GoogleSignInNotConfiguredException if Google sign-in isn't set up
     * @throws androidx.credentials.exceptions.GetCredentialCancellationException if they back out
     * @throws androidx.credentials.exceptions.NoCredentialException if the device has no Google account
     */
    suspend fun idToken(activityContext: Context): String {
        val clientId = webClientId(activityContext) ?: throw GoogleSignInNotConfiguredException()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
            .build()
        val credential = CredentialManager.create(activityContext).getCredential(activityContext, request).credential
        check(credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            "Unexpected credential type ${credential.type}"
        }
        return GoogleIdTokenCredential.createFrom(credential.data).idToken
    }
}
