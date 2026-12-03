package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/**
 * An "or" divider and the "Continue with Google" button, with any Google sign-in error under it.
 * Used under the email forms on the welcome, Log In and Sign Up screens.
 */
@Composable
fun GoogleSignInSection(
    state: GoogleSignInUiState,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth().widthIn(max = 480.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HorizontalDivider(Modifier.weight(1f))
            Text(
                text = stringResource(R.string.google_or),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider(Modifier.weight(1f))
        }
        OutlinedButton(
            onClick = onClick,
            enabled = enabled && !state.isLoading,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) {
            LoadingButtonContent(state.isLoading, stringResource(R.string.google_continue))
        }
        AuthFeedback(AuthUiState(errorRes = state.errorRes))
    }
}
