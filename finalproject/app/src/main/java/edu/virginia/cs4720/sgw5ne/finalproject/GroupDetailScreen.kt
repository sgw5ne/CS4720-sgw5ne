package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.Event
import edu.virginia.cs4720.sgw5ne.finalproject.data.Group
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserSummary
import edu.virginia.cs4720.sgw5ne.finalproject.ui.theme.FinalprojectTheme

/**
 * Group page: the group's name and size, its upcoming events (with a "New event"
 * button) and its member list, where "Add friends" adds your friends to the group.
 * Opened by tapping a group or its Members button.
 */
@Composable
fun GroupDetailScreen(
    uiState: GroupDetailUiState,
    onBackClick: () -> Unit,
    onNewEventClick: () -> Unit,
    onEventClick: (Event) -> Unit,
    onAddFriendsClick: () -> Unit,
    onAddFriend: (UserSummary) -> Unit,
    onDismissAddDialog: () -> Unit,
    onAddedMessageShown: () -> Unit,
    modifier: Modifier = Modifier
) {
    val group = uiState.group

    val snackbarHostState = remember { SnackbarHostState() }
    val addedMessage = uiState.addedUsername?.let { stringResource(R.string.group_friend_added, it) }
    LaunchedEffect(addedMessage) {
        if (addedMessage != null) {
            snackbarHostState.showSnackbar(addedMessage)
            onAddedMessageShown()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (group != null) {
                ExtendedFloatingActionButton(
                    onClick = onNewEventClick,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) }, // label says it
                    text = { Text(stringResource(R.string.group_new_event)) },
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            }
        },
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            // Header: back arrow + group name.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 24.dp, top = 16.dp)
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back)
                    )
                }
                Text(
                    text = group?.name.orEmpty(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
            }

            when {
                uiState.isLoading -> CenteredBox { CircularProgressIndicator() }
                uiState.errorRes != null && group == null -> CenteredBox {
                    Text(
                        text = stringResource(uiState.errorRes),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                group == null -> CenteredBox {
                    Text(
                        text = stringResource(R.string.group_missing),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> GroupContent(
                    uiState = uiState,
                    group = group,
                    onEventClick = onEventClick,
                    onAddFriendsClick = onAddFriendsClick
                )
            }
        }
    }

    if (uiState.showAddDialog) {
        AddFriendsDialog(
            friends = uiState.addableFriends,
            hasAnyFriends = uiState.friends.isNotEmpty(),
            addingUid = uiState.addingUid,
            errorRes = uiState.addErrorRes,
            onAddFriend = onAddFriend,
            onDismiss = onDismissAddDialog
        )
    }
}

/** Your friends who aren't in the group yet, each with an Add button. Stays open to add several. */
@Composable
private fun AddFriendsDialog(
    friends: List<UserSummary>,
    hasAnyFriends: Boolean,
    addingUid: String?,
    @StringRes errorRes: Int?,
    onAddFriend: (UserSummary) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.group_add_friends)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (friends.isEmpty()) {
                    Text(
                        text = stringResource(
                            if (hasAnyFriends) R.string.group_add_all_friends_in else R.string.group_add_no_friends
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                friends.forEachIndexed { index, friend ->
                    if (index > 0) HorizontalDivider()
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.profile_handle, friend.username),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingContent = {
                            TextButton(
                                onClick = { onAddFriend(friend) },
                                enabled = addingUid == null,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                LoadingButtonContent(addingUid == friend.uid, stringResource(R.string.group_add))
                            }
                        }
                    )
                }
                if (errorRes != null) {
                    Text(
                        text = stringResource(errorRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = addingUid == null) {
                Text(stringResource(R.string.action_done))
            }
        }
    )
}

@Composable
private fun GroupContent(
    uiState: GroupDetailUiState,
    group: Group,
    onEventClick: (Event) -> Unit,
    onAddFriendsClick: () -> Unit
) {
    LazyColumn(
        // Extra bottom padding so the last row can scroll clear of the FAB.
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "summary") {
            Text(
                text = pluralStringResource(R.plurals.groups_member_count, group.memberCount, group.memberCount),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 44.dp) // lines up under the group name
            )
        }

        item(key = "events-header") { SectionHeader(R.string.group_upcoming_events) }
        if (uiState.events.isEmpty()) {
            item(key = "events-empty") {
                Text(
                    text = stringResource(R.string.group_no_events),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        } else {
            items(uiState.events, key = { "event-${it.id}" }) { event ->
                EventCard(event = event, onClick = { onEventClick(event) })
            }
        }

        item(key = "members-header") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.weight(1f)) { SectionHeader(R.string.groups_members) }
                TextButton(onClick = onAddFriendsClick, modifier = Modifier.padding(top = 12.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null) // label says it
                    Text(
                        text = stringResource(R.string.group_add_friends),
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }
        item(key = "members") {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    uiState.members.forEachIndexed { index, member ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.background)
                        MemberRow(member)
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberRow(member: GroupMember) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        headlineContent = {
            Text(
                text = if (member.username.isBlank()) stringResource(R.string.group_unknown_member)
                else stringResource(R.string.profile_handle, member.username),
                style = MaterialTheme.typography.titleMedium
            )
        },
        trailingContent = {
            val roleRes = when {
                member.isOwner -> R.string.group_role_owner
                member.isAdmin -> R.string.group_role_admin
                else -> null
            }
            if (roleRes != null) {
                Text(
                    text = stringResource(roleRes),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    )
}

@Composable
private fun SectionHeader(@StringRes textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(top = 12.dp, start = 8.dp)
            .semantics { heading() }
    )
}

@Composable
private fun CenteredBox(content: @Composable () -> Unit) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(32.dp)) {
        content()
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun GroupDetailScreenPreview() {
    FinalprojectTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            GroupDetailScreen(
                uiState = GroupDetailUiState(
                    group = Group("1", "Fun Group 1", 3),
                    members = listOf(
                        GroupMember("a", "lcgwilliam", isOwner = true, isAdmin = true),
                        GroupMember("b", "alex", isOwner = false, isAdmin = false),
                        GroupMember("c", "sam_r", isOwner = false, isAdmin = false),
                    ),
                    events = listOf(
                        Event("1", "Board game night", "Fun Group 1", "Newcomb Hall", "Friday, Oct 29", "7:00 PM"),
                    ),
                    isLoading = false
                ),
                onBackClick = {},
                onNewEventClick = {},
                onEventClick = {},
                onAddFriendsClick = {},
                onAddFriend = {},
                onDismissAddDialog = {},
                onAddedMessageShown = {}
            )
        }
    }
}
