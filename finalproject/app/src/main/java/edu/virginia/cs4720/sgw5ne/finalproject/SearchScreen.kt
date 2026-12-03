package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.FriendRequest
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserSummary
import edu.virginia.cs4720.sgw5ne.finalproject.ui.theme.FinalprojectTheme

/**
 * Search: find people by username and add them as friends.
 * With nothing typed, it shows friend requests (received and sent) and your friends.
 * Friends can then be added to groups from each group's page.
 */
@Composable
fun SearchScreen(
    uiState: SearchUiState,
    onQueryChange: (String) -> Unit,
    onAddFriend: (UserSummary) -> Unit,
    onAcceptRequest: (UserSummary) -> Unit,
    onDeclineRequest: (FriendRequest) -> Unit,
    onCancelRequest: (FriendRequest) -> Unit,
    onActionErrorShown: () -> Unit,
    modifier: Modifier = Modifier,
    onUserClick: (UserSummary) -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = uiState.actionErrorRes?.let { stringResource(it) }
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            snackbarHostState.showSnackbar(errorMessage)
            onActionErrorShown()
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
            val hasConnections = uiState.friends.isNotEmpty() ||
                uiState.incomingRequests.isNotEmpty() || uiState.outgoingRequests.isNotEmpty()
            when {
                hasQuery && uiState.searchErrorRes != null -> Message(
                    title = stringResource(uiState.searchErrorRes),
                    body = null,
                    isError = true
                )
                hasQuery && uiState.results.isEmpty() && !uiState.isSearching -> Message(
                    title = stringResource(R.string.search_no_results_title),
                    body = stringResource(R.string.search_no_results_body)
                )
                !hasQuery && !hasConnections -> Message(
                    title = stringResource(R.string.search_empty_title),
                    body = stringResource(R.string.search_empty_body)
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (hasQuery) {
                        items(uiState.results, key = { "result-${it.uid}" }) { user ->
                            PersonRow(user, onClick = { onUserClick(user) }) {
                                ConnectionAction(
                                    connection = uiState.connectionWith(user.uid),
                                    enabled = uiState.busyUid == null,
                                    isBusy = uiState.busyUid == user.uid,
                                    onAddFriend = { onAddFriend(user) },
                                    onAccept = { onAcceptRequest(user) }
                                )
                            }
                        }
                    } else {
                        connections(uiState, onAcceptRequest, onDeclineRequest, onCancelRequest, onUserClick)
                    }
                }
            }
        }
    }
}

/** With no search typed: requests you've received, requests you've sent, then your friends. */
private fun LazyListScope.connections(
    uiState: SearchUiState,
    onAcceptRequest: (UserSummary) -> Unit,
    onDeclineRequest: (FriendRequest) -> Unit,
    onCancelRequest: (FriendRequest) -> Unit,
    onUserClick: (UserSummary) -> Unit,
) {
    val enabled = uiState.busyUid == null
    if (uiState.incomingRequests.isNotEmpty()) {
        item(key = "incoming-header") { SectionHeader(R.string.search_friend_requests) }
        items(uiState.incomingRequests, key = { "incoming-${it.id}" }) { request ->
            PersonRow(request.user, onClick = { onUserClick(request.user) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { onDeclineRequest(request) }, enabled = enabled) {
                        Text(stringResource(R.string.search_decline))
                    }
                    Button(onClick = { onAcceptRequest(request.user) }, enabled = enabled) {
                        LoadingButtonContent(uiState.busyUid == request.user.uid, stringResource(R.string.search_accept))
                    }
                }
            }
        }
    }
    if (uiState.outgoingRequests.isNotEmpty()) {
        item(key = "outgoing-header") { SectionHeader(R.string.search_sent_requests) }
        items(uiState.outgoingRequests, key = { "outgoing-${it.id}" }) { request ->
            PersonRow(request.user, onClick = { onUserClick(request.user) }) {
                TextButton(onClick = { onCancelRequest(request) }, enabled = enabled) {
                    LoadingButtonContent(uiState.busyUid == request.user.uid, stringResource(R.string.search_cancel_request))
                }
            }
        }
    }
    if (uiState.friends.isNotEmpty()) {
        item(key = "friends-header") { SectionHeader(R.string.search_your_friends) }
        items(uiState.friends, key = { "friend-${it.uid}" }) { friend ->
            PersonRow(friend, onClick = { onUserClick(friend) }, action = null)
        }
    }
}

/** The button (or label) for someone in the search results. */
@Composable
private fun ConnectionAction(
    connection: Connection,
    enabled: Boolean,
    isBusy: Boolean,
    onAddFriend: () -> Unit,
    onAccept: () -> Unit,
) {
    when (connection) {
        Connection.NONE -> OutlinedButton(onClick = onAddFriend, enabled = enabled) {
            LoadingButtonContent(isBusy, stringResource(R.string.search_add_friend))
        }
        Connection.REQUEST_RECEIVED -> Button(onClick = onAccept, enabled = enabled) {
            LoadingButtonContent(isBusy, stringResource(R.string.search_accept))
        }
        Connection.REQUEST_SENT -> StatusLabel(R.string.search_requested)
        Connection.FRIENDS -> StatusLabel(R.string.search_friends)
    }
}

@Composable
private fun StatusLabel(@StringRes textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun PersonRow(user: UserSummary, onClick: () -> Unit, action: (@Composable () -> Unit)?) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            leadingContent = { UserAvatar(user.uid, user.username) },
            headlineContent = {
                Text(
                    text = stringResource(R.string.profile_handle, user.username),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            trailingContent = action,
            modifier = Modifier.clickable(onClickLabel = stringResource(R.string.user_open_profile), onClick = onClick)
        )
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

// Sample data is for previews only; the real app reads Firestore.
private val alex = UserSummary("a", "alex")
private val sam = UserSummary("b", "sam_r")
private val jordan = UserSummary("c", "jordan.k")

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun SearchScreenResultsPreview() {
    FinalprojectTheme {
        Scaffold(
            bottomBar = { AppBottomBar(currentTab = TopLevelTab.SEARCH, onTabSelected = {}) }
        ) { padding ->
            SearchScreen(
                uiState = SearchUiState(
                    query = "a",
                    results = listOf(alex, sam, jordan),
                    friends = listOf(alex),
                    outgoingRequests = listOf(FriendRequest("me_b", sam, isIncoming = false)),
                ),
                onQueryChange = {},
                onAddFriend = {},
                onAcceptRequest = {},
                onDeclineRequest = {},
                onCancelRequest = {},
                onActionErrorShown = {},
                modifier = Modifier.padding(padding)
            )
        }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchScreenConnectionsDarkPreview() {
    FinalprojectTheme(darkTheme = true) {
        Scaffold(
            bottomBar = { AppBottomBar(currentTab = TopLevelTab.SEARCH, onTabSelected = {}) }
        ) { padding ->
            SearchScreen(
                uiState = SearchUiState(
                    friends = listOf(alex),
                    incomingRequests = listOf(FriendRequest("c_me", jordan, isIncoming = true)),
                    outgoingRequests = listOf(FriendRequest("me_b", sam, isIncoming = false)),
                ),
                onQueryChange = {},
                onAddFriend = {},
                onAcceptRequest = {},
                onDeclineRequest = {},
                onCancelRequest = {},
                onActionErrorShown = {},
                modifier = Modifier.padding(padding)
            )
        }
    }
}
