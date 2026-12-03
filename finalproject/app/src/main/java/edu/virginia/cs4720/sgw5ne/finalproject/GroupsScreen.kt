package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupRepository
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.Group
import edu.virginia.cs4720.sgw5ne.finalproject.ui.theme.FinalprojectTheme

/**
 * Groups: the groups you belong to, live from Firestore. Each card shows the group name,
 * member count and public/private, with a "Members" button; "New group" (bottom-right)
 * opens a dialog that creates the group in Firestore.
 */
@Composable
fun GroupsScreen(
    uiState: GroupsUiState,
    onGroupClick: (Group) -> Unit,
    onMembersClick: (Group) -> Unit,
    onNewGroupClick: () -> Unit,
    onCreateGroup: (name: String, isPublic: Boolean) -> Unit,
    onDismissCreateDialog: () -> Unit,
    onCreatedMessageShown: () -> Unit,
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
                uiState.groups.isEmpty() -> EmptyGroups(modifier = Modifier.fillMaxSize())
                else -> LazyColumn(
                    // Extra bottom padding so the last card can scroll clear of the FAB.
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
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

/** "New group" form: a name and a public/private switch. */
@Composable
private fun CreateGroupDialog(
    isCreating: Boolean,
    @StringRes errorRes: Int?,
    onCreate: (name: String, isPublic: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    // rememberSaveable so a half-typed name survives rotation.
    var name by rememberSaveable { mutableStateOf("") }
    var isPublic by rememberSaveable { mutableStateOf(true) }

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
                    keyboardActions = KeyboardActions(onDone = { onCreate(name, isPublic) }),
                    modifier = Modifier.fillMaxWidth()
                )

                // The whole row toggles the switch, giving a large touch target
                // and one TalkBack announcement ("Public group, switch, on").
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(
                            value = isPublic,
                            enabled = !isCreating,
                            role = Role.Switch,
                            onValueChange = { isPublic = it }
                        )
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.groups_public),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(
                                if (isPublic) R.string.groups_public_explainer else R.string.groups_private_explainer
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = isPublic, onCheckedChange = null, enabled = !isCreating)
                }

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
            TextButton(onClick = { onCreate(name, isPublic) }, enabled = !isCreating) {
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
                    text = stringResource(
                        R.string.groups_count_and_visibility,
                        pluralStringResource(R.plurals.groups_member_count, group.memberCount, group.memberCount),
                        stringResource(if (group.isPublic) R.string.groups_public else R.string.groups_private)
                    ),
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

// Sample data is for previews only; the real app will load groups from Firestore.
private val previewGroups = listOf(
    Group("me", "Me", 1, isPublic = false),
    Group("1", "Fun Group 1", 13, isPublic = true),
    Group("2", "Mobile Apps", 24, isPublic = true),
)

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun GroupsScreenPreview() {
    FinalprojectTheme {
        Scaffold(
            bottomBar = { AppBottomBar(currentTab = TopLevelTab.GROUPS, onTabSelected = {}) }
        ) { padding ->
            GroupsScreen(
                uiState = GroupsUiState(groups = previewGroups, isLoading = false),
                onGroupClick = {},
                onMembersClick = {},
                onNewGroupClick = {},
                onCreateGroup = { _, _ -> },
                onDismissCreateDialog = {},
                onCreatedMessageShown = {},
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
                onCreateGroup = { _, _ -> },
                onDismissCreateDialog = {},
                onCreatedMessageShown = {},
                modifier = Modifier.padding(padding)
            )
        }
    }
}
