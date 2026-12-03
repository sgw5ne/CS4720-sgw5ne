package edu.virginia.cs4720.sgw5ne.finalproject

import edu.virginia.cs4720.sgw5ne.finalproject.data.ProfilePhotos
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserProfile
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserSummary

/**
 * Someone's profile: their name, friend status (add / accept), a Message button (a message
 * request if you aren't friends), groups you share, and, once you're friends, their friends.
 */
@Composable
fun UserProfileScreen(
    uiState: UserProfileUiState,
    onBackClick: () -> Unit,
    onAddFriendClick: () -> Unit,
    onAcceptFriendClick: () -> Unit,
    onRemoveFriendClick: () -> Unit,
    onMessageClick: () -> Unit,
    onGroupClick: (String) -> Unit,
    onUserClick: (UserSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(stringResource(R.string.user_remove_friend_title, uiState.username)) },
            text = { Text(stringResource(R.string.user_remove_friend_body)) },
            confirmButton = {
                TextButton(onClick = { confirmRemove = false; onRemoveFriendClick() }) {
                    Text(stringResource(R.string.user_remove_friend), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "back") {
            IconButton(onClick = onBackClick, modifier = Modifier.padding(top = 16.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
        }

        when {
            uiState.isLoading -> item(key = "loading") {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(48.dp)) {
                    CircularProgressIndicator()
                }
            }
            uiState.isMissing -> item(key = "missing") {
                Text(
                    stringResource(R.string.user_missing),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp)
                )
            }
            else -> {
                item(key = "header") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        UserAvatar(uiState.uid, uiState.username, size = 96, live = true)
                        ProfileNames(profile = uiState.profile, username = uiState.username)
                        if (uiState.connection == Connection.FRIENDS) {
                            Text(
                                stringResource(R.string.search_friends),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (!uiState.isMe) item(key = "actions") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val buttonModifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            when (uiState.connection) {
                                Connection.NONE -> OutlinedButton(
                                    onClick = onAddFriendClick, enabled = !uiState.isWorking, modifier = buttonModifier
                                ) { LoadingButtonContent(uiState.isWorking, stringResource(R.string.search_add_friend)) }
                                Connection.REQUEST_RECEIVED -> Button(
                                    onClick = onAcceptFriendClick, enabled = !uiState.isWorking, modifier = buttonModifier
                                ) { LoadingButtonContent(uiState.isWorking, stringResource(R.string.user_accept_friend)) }
                                Connection.REQUEST_SENT -> OutlinedButton(
                                    onClick = {}, enabled = false, modifier = buttonModifier
                                ) { Text(stringResource(R.string.search_requested)) }
                                Connection.FRIENDS -> Unit
                            }
                            Button(onClick = onMessageClick, modifier = buttonModifier) {
                                Text(stringResource(R.string.user_message))
                            }
                        }
                        if (uiState.connection == Connection.FRIENDS) {
                            TextButton(onClick = { confirmRemove = true }, enabled = !uiState.isWorking) {
                                Text(stringResource(R.string.user_remove_friend), color = MaterialTheme.colorScheme.error)
                            }
                        }
                        if (uiState.connection != Connection.FRIENDS) {
                            Text(
                                stringResource(R.string.user_message_request_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        uiState.errorRes?.let {
                            Text(stringResource(it), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                if (uiState.sharedGroups.isNotEmpty()) {
                    item(key = "groups-header") { Header(R.string.user_shared_groups) }
                    items(uiState.sharedGroups, key = { "group-${it.id}" }) { group ->
                        LinkRow(text = group.name, onClick = { onGroupClick(group.id) })
                    }
                }

                if (uiState.connection == Connection.FRIENDS) {
                    item(key = "friends-header") { Header(R.string.user_their_friends) }
                    if (uiState.theirFriends.isEmpty()) {
                        item(key = "friends-empty") {
                            Text(
                                stringResource(R.string.user_no_friends_shown),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }
                    }
                    items(uiState.theirFriends, key = { "friend-${it.uid}" }) { friend ->
                        LinkRow(
                            text = stringResource(R.string.profile_handle, friend.username),
                            onClick = { onUserClick(friend) },
                            leading = { UserAvatar(friend.uid, friend.username) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * The display name (if set) as the heading, then "@username · pronouns", then the bio.
 * Shared by your own profile and other people's.
 */
@Composable
fun ProfileNames(profile: UserProfile?, username: String, modifier: Modifier = Modifier) {
    val handle = stringResource(R.string.profile_handle, username)
    val displayName = profile?.displayName.orEmpty()
    val pronouns = profile?.pronouns.orEmpty()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
    ) {
        Text(
            text = displayName.ifBlank { handle },
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() }
        )
        val subtitle = listOfNotNull(handle.takeIf { displayName.isNotBlank() }, pronouns.ifBlank { null })
        if (subtitle.isNotEmpty()) {
            Text(
                text = subtitle.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        val bio = profile?.bio.orEmpty()
        if (bio.isNotBlank()) {
            Text(
                text = bio,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp, start = 16.dp, end = 16.dp)
            )
        }
    }
}

@Composable
private fun Header(textRes: Int) {
    Text(
        stringResource(textRes),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, start = 8.dp).semantics { heading() }
    )
}

@Composable
private fun LinkRow(text: String, onClick: () -> Unit, leading: (@Composable () -> Unit)? = null) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            headlineContent = { Text(text, style = MaterialTheme.typography.titleMedium) },
            leadingContent = leading,
            modifier = Modifier.clickable(onClick = onClick)
        )
    }
}

/**
 * Someone's profile picture in a circle, or their initials if they haven't set one (or while it
 * loads). Decorative, since the name is always shown beside it.
 */
@Composable
fun ProfileAvatar(name: String, photo: ByteArray?, size: Int = 48, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(size.dp)) {
        InitialsAvatar(name, size = size)
        if (photo != null) {
            AsyncImage(
                model = photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape).clearAndSetSemantics { }
            )
        }
    }
}

/**
 * [uid]'s profile picture (from [ProfilePhotos]), or their initials. Lists use the shared cached
 * copy; [live] (profile pages) listens for changes.
 */
@Composable
fun UserAvatar(uid: String, name: String, size: Int = 40, modifier: Modifier = Modifier, live: Boolean = false) {
    val photo by remember(uid, live) { if (live) ProfilePhotos.observe(uid) else ProfilePhotos.photo(uid) }
        .collectAsState(initial = ProfilePhotos.cached(uid))
    ProfileAvatar(name, photo, size = size, modifier = modifier)
}

/** Initials in a circle; decorative, since the name is always shown beside it. */
@Composable
fun InitialsAvatar(name: String, size: Int = 48, modifier: Modifier = Modifier) {
    val initials = name.removePrefix("@").split(" ", ".", "_").filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clearAndSetSemantics { }
    ) {
        Text(
            initials,
            style = if (size >= 64) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}
