package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.ui.theme.FinalprojectTheme

/**
 * Log In: email + password, a primary Log In button, then the secondary
 * links (Forgot password?, Sign up) and Back. Firebase work happens in [LoginViewModel].
 */
@Composable
fun LoginScreen(
    uiState: AuthUiState,
    onLogInClick: (email: String, password: String) -> Unit,
    onForgotPasswordClick: (email: String) -> Unit,
    onSignUpClick: () -> Unit,
    onBackClick: () -> Unit,
    /** Google sign-in under the form; the section is hidden when [onGoogleClick] is null. */
    googleState: GoogleSignInUiState = GoogleSignInUiState(),
    onGoogleClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    // rememberSaveable so typed text survives rotation / process interruption.
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    val enabled = !uiState.isLoading && !googleState.isLoading

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp)) {
            Text(
                text = stringResource(R.string.action_log_in),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(Modifier.height(32.dp))

            // Labels live inside the fields (Material pattern) instead of separate Text above,
            // so TalkBack reads each field's purpose.
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text(stringResource(R.string.field_email)) },
                singleLine = true,
                enabled = enabled,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.field_password)) },
                singleLine = true,
                enabled = enabled,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                // Pressing Done on the keyboard logs in, same as the button.
                keyboardActions = KeyboardActions(onDone = { onLogInClick(email, password) }),
                modifier = Modifier.fillMaxWidth()
            )

            // "Forgot password?" sits right under the field it relates to.
            TextButton(
                onClick = { onForgotPasswordClick(email) },
                enabled = enabled,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(stringResource(R.string.login_forgot_password))
            }

            AuthFeedback(state = uiState, modifier = Modifier.padding(bottom = 8.dp))

            Spacer(Modifier.height(8.dp))

            Button(
                onClick = { onLogInClick(email, password) },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                LoadingButtonContent(uiState.isLoading, stringResource(R.string.action_log_in))
            }

            if (onGoogleClick != null) {
                GoogleSignInSection(
                    state = googleState,
                    onClick = onGoogleClick,
                    enabled = enabled,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.login_no_account),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = onSignUpClick, enabled = enabled) {
                    Text(stringResource(R.string.action_sign_up))
                }
            }

            Spacer(Modifier.height(32.dp))

            TextButton(onClick = onBackClick, enabled = enabled) {
                Text(stringResource(R.string.action_back))
            }
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun LoginScreenPreview() {
    FinalprojectTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            LoginScreen(
                uiState = AuthUiState(errorRes = R.string.error_wrong_credentials),
                onLogInClick = { _, _ -> },
                onForgotPasswordClick = {},
                onSignUpClick = {},
                onBackClick = {}
            )
        }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LoginScreenLoadingDarkPreview() {
    FinalprojectTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            LoginScreen(
                uiState = AuthUiState(isLoading = true),
                onLogInClick = { _, _ -> },
                onForgotPasswordClick = {},
                onSignUpClick = {},
                onBackClick = {}
            )
        }
    }
}
