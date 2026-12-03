package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.Group
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserSummary
import edu.virginia.cs4720.sgw5ne.finalproject.ui.theme.FinalprojectTheme

/**
 * Search: find people by username, then "Invite" one of them to a group you're in.
 * Groups are invite-only, so this is how new members get in.
 */
@Composable
fun SearchScreen(
    uiState: SearchUiState,
    onQueryChange: (String) -> Unit,
    onInviteClick: (UserSummary) -> Unit,
    onGroupSelected: (Group) -> Unit,
    onDismissInviteDialog: () -> Unit,
    onSentInviteShown: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val sentMessage = uiState.sentInvite?.let {
        stringResource(R.string.search_invite_sent, it.username, it.groupName)
    }
    LaunchedEffect(sentMessage) {
        if (sentMessage != null) {
            snackbarHostState.showSnackbar(sentMessage)
            onSentInviteShown()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // The outer app Scaffold already handles system bar insets.
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Text(
                text = stringResource(R.string.tab_search),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp)
                    .semantics { heading() }
            )

            OutlinedTextField(
                value = uiState.query,
                onValueChange = onQueryChange,
                placeholder = { Text(stringResource(R.string.search_hint)) },
                // Decorative: the placeholder already says what the field is for.
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = if (uiState.isSearching) {
                    { CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp)) }
                } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )

            Spacer(Modifier.height(12.dp))

            val hasQuery = uiState.query.isNotBlank()
            when {
                uiState.searchErrorRes != null -> Message(
                    title = stringResource(uiState.searchErrorRes),
                    body = null,
                    isError = true
                )
                !hasQuery -> Message(
                    title = stringResource(R.string.search_empty_title),
                    body = stringResource(R.string.search_empty_body)
                )
                uiState.results.isEmpty() && !uiState.isSearching -> Message(
                    title = stringResource(R.string.search_no_results_title),
                    body = stringResource(R.string.search_no_results_body)
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(uiState.results, key = { it.uid }) { user ->
                        UserRow(user = user, onInviteClick = { onInviteClick(user) })
                    }
                }
            }
        }
    }

    val target = uiState.inviteTarget
    if (target != null) {
        InviteDialog(
            user = target,
            groups = uiState.myGroups,
            sendingToGroupId = uiState.sendingToGroupId,
            errorRes = uiState.inviteErrorRes,
            onGroupSelected = onGroupSelected,
            onDismiss = onDismissInviteDialog
        )
    }
}

@Composable
private fun UserRow(user: UserSummary, onInviteClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            headlineContent = {
                Text(
                    text = stringResource(R.string.profile_handle, user.username),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            trailingContent = {
                OutlinedButton(onClick = onInviteClick) {
                    Text(stringResource(R.string.search_invite))
                }
            }
        )
    }
}

/** Pick which of your groups to invite [user] to. Groups they're already in are shown but disabled. */
@Composable
private fun InviteDialog(
    user: UserSummary,
    groups: List<Group>,
    sendingToGroupId: String?,
    errorRes: Int?,
    onGroupSelected: (Group) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.search_invite_title, user.username)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (groups.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_invite_no_groups),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                groups.forEachIndexed { index, group ->
                    if (index > 0) HorizontalDivider()
                    val alreadyMember = user.uid in group.memberIds
                    val isSending = sendingToGroupId == group.id
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        headlineContent = {
                            Text(group.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        supportingContent = {
                            Text(
                                if (alreadyMember) stringResource(R.string.search_invite_already_member)
                                else pluralStringResource(R.plurals.groups_member_count, group.memberCount, group.memberCount)
                            )
                        },
                        trailingContent = {
                            TextButton(
                                onClick = { onGroupSelected(group) },
                                enabled = !alreadyMember && sendingToGroupId == null,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                LoadingButtonContent(isSending, stringResource(R.string.search_invite))
                            }
                        }
                    )
                }
                if (errorRes != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(errorRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = sendingToGroupId == null) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun Message(title: String, body: String?, isError: Boolean = false) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(32.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground
            )
            if (body != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// Sample data is for previews only; the real app searches Firestore.
private val previewUsers = listOf(
    UserSummary("a", "alex"),
    UserSummary("b", "alexandra.k"),
)
private val previewGroups = listOf(
    Group("1", "Fun Group 1", 13, memberIds = listOf("a")),
    Group("2", "Mobile Apps", 24),
)

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun SearchScreenPreview() {
    FinalprojectTheme {
        Scaffold(
            bottomBar = { AppBottomBar(currentTab = TopLevelTab.SEARCH, onTabSelected = {}) }
        ) { padding ->
            SearchScreen(
                uiState = SearchUiState(query = "ale", results = previewUsers),
                onQueryChange = {},
                onInviteClick = {},
                onGroupSelected = {},
                onDismissInviteDialog = {},
                onSentInviteShown = {},
                modifier = Modifier.padding(padding)
            )
        }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchScreenInviteDialogDarkPreview() {
    FinalprojectTheme(darkTheme = true) {
        Scaffold(
            bottomBar = { AppBottomBar(currentTab = TopLevelTab.SEARCH, onTabSelected = {}) }
        ) { padding ->
            SearchScreen(
                uiState = SearchUiState(
                    query = "ale",
                    results = previewUsers,
                    myGroups = previewGroups,
                    inviteTarget = previewUsers.first()
                ),
                onQueryChange = {},
                onInviteClick = {},
                onGroupSelected = {},
                onDismissInviteDialog = {},
                onSentInviteShown = {},
                modifier = Modifier.padding(padding)
            )
        }
    }
}
