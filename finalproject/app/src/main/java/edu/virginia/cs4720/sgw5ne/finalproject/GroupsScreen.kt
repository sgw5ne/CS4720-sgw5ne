package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.Group
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.Invite
import edu.virginia.cs4720.sgw5ne.finalproject.ui.theme.FinalprojectTheme

/**
 * Groups: invitations waiting for you (Accept / Decline), then the groups you belong to,
 * all live from Firestore. Groups are invite-only. "New group" (bottom-right) opens a
 * dialog that creates one; people are invited from Search.
 */
@Composable
fun GroupsScreen(
    uiState: GroupsUiState,
    onGroupClick: (Group) -> Unit,
    onMembersClick: (Group) -> Unit,
    onNewGroupClick: () -> Unit,
    onCreateGroup: (name: String) -> Unit,
    onDismissCreateDialog: () -> Unit,
    onCreatedMessageShown: () -> Unit,
    onAcceptInvite: (Invite) -> Unit,
    onDeclineInvite: (Invite) -> Unit,
    onInviteMessageShown: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val createdMessage = uiState.createdGroupName?.let { stringResource(R.string.groups_created, it) }
    // Confirms the create worked, then clears the one-time message so it doesn't show again.
    LaunchedEffect(createdMessage) {
        if (createdMessage != null) {
            snackbarHostState.showSnackbar(createdMessage)
            onCreatedMessageShown()
        }
    }
    val inviteMessage = when {
        uiState.inviteErrorRes != null -> stringResource(uiState.inviteErrorRes)
        uiState.joinedGroupName != null -> stringResource(R.string.groups_joined, uiState.joinedGroupName)
        else -> null
    }
    LaunchedEffect(inviteMessage) {
        if (inviteMessage != null) {
            snackbarHostState.showSnackbar(inviteMessage)
            onInviteMessageShown()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            // Coral: creating a group is a "get together" action in this theme.
            ExtendedFloatingActionButton(
                onClick = onNewGroupClick,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) }, // label says it
                text = { Text(stringResource(R.string.groups_new_group)) },
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary
            )
        },
        // The outer app Scaffold already handles system bar insets.
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Text(
                text = stringResource(R.string.tab_groups),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp)
                    .semantics { heading() }
            )

            when {
                uiState.isLoading -> Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    CircularProgressIndicator()
                }
                uiState.loadErrorRes != null -> Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize().padding(32.dp)
                ) {
                    Text(
                        text = stringResource(uiState.loadErrorRes),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                uiState.groups.isEmpty() && uiState.invites.isEmpty() ->
                    EmptyGroups(modifier = Modifier.fillMaxSize())
                else -> LazyColumn(
                    // Extra bottom padding so the last card can scroll clear of the FAB.
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (uiState.invites.isNotEmpty()) {
                        item(key = "invites-header") { SectionHeader(R.string.groups_invitations) }
                        items(uiState.invites, key = { "invite-${it.id}" }) { invite ->
                            InviteCard(
                                invite = invite,
                                isResponding = uiState.respondingInviteId == invite.id,
                                // One response at a time, so a double tap can't fire twice.
                                enabled = uiState.respondingInviteId == null,
                                onAccept = { onAcceptInvite(invite) },
                                onDecline = { onDeclineInvite(invite) }
                            )
                        }
                        if (uiState.groups.isNotEmpty()) {
                            item(key = "groups-header") { SectionHeader(R.string.groups_your_groups) }
                        }
                    }
                    items(uiState.groups, key = { it.id }) { group ->
                        GroupCard(
                            group = group,
                            onClick = { onGroupClick(group) },
                            onMembersClick = { onMembersClick(group) }
                        )
                    }
                }
            }
        }
    }

    if (uiState.showCreateDialog) {
        CreateGroupDialog(
            isCreating = uiState.isCreating,
            errorRes = uiState.createErrorRes,
            onCreate = onCreateGroup,
            onDismiss = onDismissCreateDialog
        )
    }
}

/** "New group" form: just a name. Every group is invite-only. */
@Composable
private fun CreateGroupDialog(
    isCreating: Boolean,
    @StringRes errorRes: Int?,
    onCreate: (name: String) -> Unit,
    onDismiss: () -> Unit
) {
    // rememberSaveable so a half-typed name survives rotation.
    var name by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.groups_new_group)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.groups_field_name)) },
                    supportingText = {
                        Text(stringResource(R.string.groups_name_counter, name.trim().length, GroupRepository.MAX_NAME_LENGTH))
                    },
                    isError = name.trim().length > GroupRepository.MAX_NAME_LENGTH,
                    singleLine = true,
                    enabled = !isCreating,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { onCreate(name) }),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = stringResource(R.string.groups_invite_only_explainer),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (errorRes != null) {
                    Text(
                        text = stringResource(errorRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name) }, enabled = !isCreating) {
                LoadingButtonContent(isCreating, stringResource(R.string.groups_create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isCreating) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

/** An invitation: the group's name, who sent it, and Accept / Decline. */
@Composable
private fun InviteCard(
    invite: Invite,
    isResponding: Boolean,
    enabled: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = invite.groupName,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (invite.inviterName.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.groups_invited_by, invite.inviterName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAccept, enabled = enabled) {
                    LoadingButtonContent(isResponding, stringResource(R.string.groups_invite_accept))
                }
                OutlinedButton(onClick = onDecline, enabled = enabled) {
                    Text(stringResource(R.string.groups_invite_decline))
                }
            }
        }
    }
}

@Composable
private fun GroupCard(
    group: Group,
    onClick: () -> Unit,
    onMembersClick: () -> Unit
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(16.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = pluralStringResource(R.plurals.groups_member_count, group.memberCount, group.memberCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            // Separate, smaller action from the card's own tap; still a 48dp touch target.
            OutlinedButton(onClick = onMembersClick) {
                Text(stringResource(R.string.groups_members))
            }
        }
    }
}

@Composable
private fun SectionHeader(@StringRes textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(top = 8.dp, start = 8.dp)
            .semantics { heading() }
    )
}

@Composable
private fun EmptyGroups(modifier: Modifier = Modifier) {
    Box(contentAlignment = Alignment.Center, modifier = modifier.padding(32.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.groups_empty_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.groups_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// Sample data is for previews only; the real app loads groups and invites from Firestore.
private val previewGroups = listOf(
    Group("me", "Me", 1),
    Group("1", "Fun Group 1", 13),
    Group("2", "Mobile Apps", 24),
)
private val previewInvites = listOf(
    Invite("3_me", "3", "Climbing Club", "alex"),
)

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun GroupsScreenPreview() {
    FinalprojectTheme {
        Scaffold(
            bottomBar = { AppBottomBar(currentTab = TopLevelTab.GROUPS, onTabSelected = {}) }
        ) { padding ->
            GroupsScreen(
                uiState = GroupsUiState(groups = previewGroups, invites = previewInvites, isLoading = false),
                onGroupClick = {},
                onMembersClick = {},
                onNewGroupClick = {},
                onCreateGroup = {},
                onDismissCreateDialog = {},
                onCreatedMessageShown = {},
                onAcceptInvite = {},
                onDeclineInvite = {},
                onInviteMessageShown = {},
                modifier = Modifier.padding(padding)
            )
        }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun GroupsScreenCreateDialogDarkPreview() {
    FinalprojectTheme(darkTheme = true) {
        Scaffold(
            bottomBar = { AppBottomBar(currentTab = TopLevelTab.GROUPS, onTabSelected = {}) }
        ) { padding ->
            GroupsScreen(
                uiState = GroupsUiState(isLoading = false, showCreateDialog = true),
                onGroupClick = {},
                onMembersClick = {},
                onNewGroupClick = {},
                onCreateGroup = {},
                onDismissCreateDialog = {},
                onCreatedMessageShown = {},
                onAcceptInvite = {},
                onDeclineInvite = {},
                onInviteMessageShown = {},
                modifier = Modifier.padding(padding)
            )
        }
    }
}
