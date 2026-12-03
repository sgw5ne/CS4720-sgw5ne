package edu.virginia.cs4720.sgw5ne.finalproject

import android.net.Uri
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.Event
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventMedia
import edu.virginia.cs4720.sgw5ne.finalproject.ui.theme.FinalprojectTheme

/**
 * Event Details (as in the wireframe): back link, title banner, a table of details,
 * then the action: Join / Leave for group members, Delete for the organizer.
 */
@Composable
fun EventDetailsScreen(
    uiState: EventDetailsUiState,
    onBackClick: () -> Unit,
    onJoinClick: () -> Unit,
    onLeaveClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onUploadMedia: (List<Uri>) -> Unit,
    onDeleteMedia: (EventMedia) -> Unit,
    onMediaMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
    onEditClick: () -> Unit = {},
) {
    val event = uiState.event
    val context = LocalContext.current
    val mediaMessage = uiState.mediaMessageRes?.let { stringResource(it) }
    LaunchedEffect(mediaMessage) {
        if (mediaMessage != null) {
            Toast.makeText(context, mediaMessage, Toast.LENGTH_SHORT).show()
            onMediaMessageShown()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp)) {
            TextButton(onClick = onBackClick, modifier = Modifier.padding(start = 8.dp, top = 8.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) // label says it
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_back))
            }

            when {
                uiState.isLoading -> CenteredMessage { CircularProgressIndicator() }
                event == null -> CenteredMessage {
                    Text(
                        text = stringResource(uiState.errorRes ?: R.string.event_missing),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (uiState.errorRes != null) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> EventDetailsContent(
                    uiState = uiState,
                    event = event,
                    onJoinClick = onJoinClick,
                    onLeaveClick = onLeaveClick,
                    onDeleteClick = onDeleteClick,
                    onEditClick = onEditClick,
                    onUploadMedia = onUploadMedia,
                    onDeleteMedia = onDeleteMedia
                )
            }
        }
    }
}

@Composable
private fun EventDetailsContent(
    uiState: EventDetailsUiState,
    event: Event,
    onJoinClick: () -> Unit,
    onLeaveClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onEditClick: () -> Unit,
    onUploadMedia: (List<Uri>) -> Unit,
    onDeleteMedia: (EventMedia) -> Unit
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.padding(horizontal = 24.dp)
    ) {
        // Title banner
        Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(20.dp).semantics { heading() }
            )
        }

        // Detail table (label column + value column, as in the wireframe)
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                DetailRow(
                    R.string.event_detail_group,
                    if (event.isPersonal) stringResource(R.string.event_personal) else event.groupName
                )
                if (event.location.isNotBlank()) DetailRow(R.string.event_detail_location, event.location)
                DetailRow(R.string.event_detail_date, event.date)
                DetailRow(
                    R.string.event_detail_time,
                    if (event.endTime.isBlank()) event.time
                    else stringResource(R.string.profile_time_range, event.time, event.endTime)
                )
                DetailRow(
                    R.string.event_detail_going,
                    pluralStringResource(R.plurals.event_going_count, event.goingCount, event.goingCount)
                )
            }
        }

        if (uiState.errorRes != null) {
            Text(
                text = stringResource(uiState.errorRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }

        // The action depends on who you are relative to the event.
        when {
            event.isOrganizer -> {
                Note(R.string.event_you_organize)
                OutlinedButton(
                    onClick = onEditClick,
                    enabled = !uiState.isWorking,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text(stringResource(R.string.edit_event_title)) }
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    enabled = !uiState.isWorking,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    LoadingButtonContent(uiState.isWorking, stringResource(R.string.event_delete))
                }
            }
            event.isGoing -> {
                Note(R.string.event_you_are_going)
                OutlinedButton(
                    onClick = onLeaveClick,
                    enabled = !uiState.isWorking,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    LoadingButtonContent(uiState.isWorking, stringResource(R.string.event_leave))
                }
            }
            else -> {
                // Coral: joining is the "get together" moment in this theme.
                Button(
                    onClick = onJoinClick,
                    enabled = !uiState.isWorking,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    LoadingButtonContent(uiState.isWorking, stringResource(R.string.event_join))
                }
                Note(R.string.event_join_note)
            }
        }

        // Group events collect the group's photos and videos.
        if (event.groupId != null) {
            EventMediaSection(
                uiState = uiState,
                onUpload = onUploadMedia,
                onDeleteMedia = onDeleteMedia,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.event_delete_confirm_title)) },
            text = { Text(stringResource(R.string.event_delete_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDeleteClick()
                }) {
                    Text(stringResource(R.string.event_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun DetailRow(@StringRes labelRes: Int, value: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun Note(@StringRes textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun CenteredMessage(content: @Composable () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxWidth().height(240.dp).padding(32.dp)
    ) { content() }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun EventDetailsScreenPreview() {
    FinalprojectTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            EventDetailsScreen(
                uiState = EventDetailsUiState(
                    event = Event(
                        "1", "Board game night", "Fun Group 1", "Campus Library, Room 2",
                        "Tuesday, Oct 26", "3:30 PM", "4:45 PM", groupId = "g1", goingCount = 4
                    ),
                    isLoading = false, isMediaLoading = false
                ),
                onBackClick = {}, onJoinClick = {}, onLeaveClick = {}, onDeleteClick = {},
                onUploadMedia = {}, onDeleteMedia = {}, onMediaMessageShown = {}
            )
        }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EventDetailsOrganizerDarkPreview() {
    FinalprojectTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            EventDetailsScreen(
                uiState = EventDetailsUiState(
                    event = Event(
                        "1", "Dentist", "", "Elm St. Dental", "Tuesday, Oct 26", "9:00 AM", "10:00 AM",
                        isPersonal = true, goingCount = 1, isGoing = true, isOrganizer = true
                    ),
                    isLoading = false, isMediaLoading = false
                ),
                onBackClick = {}, onJoinClick = {}, onLeaveClick = {}, onDeleteClick = {},
                onUploadMedia = {}, onDeleteMedia = {}, onMediaMessageShown = {}
            )
        }
    }
}
