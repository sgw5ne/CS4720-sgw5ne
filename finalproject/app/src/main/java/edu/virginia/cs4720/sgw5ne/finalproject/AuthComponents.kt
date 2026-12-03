package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Error or info text under an auth form. Marked as a live region so TalkBack
 * announces it as soon as it appears, without the user having to find it.
 */
@Composable
fun AuthFeedback(state: AuthUiState, modifier: Modifier = Modifier) {
    val (textRes, color) = when {
        state.errorRes != null -> state.errorRes to MaterialTheme.colorScheme.error
        state.infoRes != null -> state.infoRes to MaterialTheme.colorScheme.primary
        else -> return
    }
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )
}

/** Button label that swaps to a spinner while a request is in flight. */
@Composable
fun LoadingButtonContent(isLoading: Boolean, label: String) {
    if (isLoading) {
        CircularProgressIndicator(
            color = LocalContentColor.current,
            strokeWidth = 2.dp,
            modifier = Modifier.size(20.dp)
        )
    } else {
        Text(label)
    }
}
