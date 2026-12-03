package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.compose.foundation.layout.width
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.FriendRequest
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupInvite
import edu.virginia.cs4720.sgw5ne.finalproject.data.InviteStatus
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserSummary
import edu.virginia.cs4720.sgw5ne.finalproject.ui.theme.FinalprojectTheme

/**
 * Notifications tab: everything waiting on you.
 *  - Friend requests: accept or decline.
 *  - Group invitations: join or decline.
 *  - Waiting for your approval: for groups you admin that require approval, invites members
 *    have sent. Approve passes the invite on to the person; Reject cancels it.
 */
@Composable
fun NotificationsScreen(
    uiState: NotificationsUiState,
    onAcceptFriend: (FriendRequest) -> Unit,
    onDeclineFriend: (FriendRequest) -> Unit,
    onJoinGroup: (GroupInvite) -> Unit,
    onDeclineInvite: (GroupInvite) -> Unit,
    onApproveInvite: (GroupInvite) -> Unit,
    onRejectInvite: (GroupInvite) -> Unit,
    onMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
    onUserClick: (UserSummary) -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val message = when (val m = uiState.message) {
        is NotificationMessage.Joined -> stringResource(R.string.notifications_joined, m.groupName)
        is NotificationMessage.Approved -> stringResource(R.string.notifications_approved, m.username)
        is NotificationMessage.NowFriends -> stringResource(R.string.notifications_now_friends, m.username)
        is NotificationMessage.Failed -> stringResource(m.errorRes)
        null -> null
    }
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onMessageShown()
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
                text = stringResource(R.string.notifications_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp)
                    .semantics { heading() }
            )

            val busy = uiState.busyId
            when {
                uiState.isLoading -> CenteredMessage { CircularProgressIndicator() }
                uiState.isEmpty -> CenteredMessage {
                    Text(
                        text = stringResource(uiState.loadErrorRes ?: R.string.notifications_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (uiState.loadErrorRes != null) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (uiState.friendRequests.isNotEmpty()) {
                        item(key = "friends-header") { SectionHeader(R.string.notifications_friend_requests) }
                        items(uiState.friendRequests, key = { "friend-${it.id}" }) { request ->
                            NotificationCard(
                                title = stringResource(R.string.profile_handle, request.user.username),
                                body = stringResource(R.string.notifications_wants_to_be_friends),
                                positiveLabel = stringResource(R.string.notifications_accept),
                                negativeLabel = stringResource(R.string.notifications_decline),
                                isBusy = busy == request.id,
                                enabled = busy == null,
                                onPositive = { onAcceptFriend(request) },
                                onNegative = { onDeclineFriend(request) },
                                profile = request.user,
                                onProfileClick = onUserClick
                            )
                        }
                    }
                    if (uiState.invitesForMe.isNotEmpty()) {
                        item(key = "invites-header") { SectionHeader(R.string.notifications_group_invitations) }
                        items(uiState.invitesForMe, key = { "invite-${it.id}" }) { invite ->
                            NotificationCard(
                                title = invite.groupName,
                                body = stringResource(R.string.notifications_invited_by, invite.inviter.username),
                                positiveLabel = stringResource(R.string.notifications_join),
                                negativeLabel = stringResource(R.string.notifications_decline),
                                isBusy = busy == invite.id,
                                enabled = busy == null,
                                onPositive = { onJoinGroup(invite) },
                                onNegative = { onDeclineInvite(invite) },
                                profile = invite.inviter,
                                onProfileClick = onUserClick
                            )
                        }
                    }
                    if (uiState.invitesToApprove.isNotEmpty()) {
                        item(key = "approve-header") { SectionHeader(R.string.notifications_waiting_for_you) }
                        items(uiState.invitesToApprove, key = { "approve-${it.id}" }) { invite ->
                            NotificationCard(
                                title = invite.groupName,
                                body = stringResource(
                                    R.string.notifications_wants_to_invite,
                                    invite.inviter.username,
                                    invite.invitee.username
                                ),
                                positiveLabel = stringResource(R.string.notifications_approve),
                                negativeLabel = stringResource(R.string.notifications_reject),
                                isBusy = busy == invite.id,
                                enabled = busy == null,
                                onPositive = { onApproveInvite(invite) },
                                onNegative = { onRejectInvite(invite) },
                                profile = invite.invitee,
                                onProfileClick = onUserClick
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationCard(
    title: String,
    body: String,
    positiveLabel: String,
    negativeLabel: String,
    isBusy: Boolean,
    enabled: Boolean,
    onPositive: () -> Unit,
    onNegative: () -> Unit,
    profile: UserSummary? = null,
    onProfileClick: (UserSummary) -> Unit = {},
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (profile != null) {
                    UserAvatar(profile.uid, profile.username)
                    Spacer(Modifier.width(12.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (profile != null) {
                TextButton(onClick = { onProfileClick(profile) }) {
                    Text(stringResource(R.string.notifications_view_profile, profile.username))
                }
            } else {
                Spacer(Modifier.height(12.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onPositive, enabled = enabled) {
                    LoadingButtonContent(isBusy, positiveLabel)
                }
                OutlinedButton(onClick = onNegative, enabled = enabled) {
                    Text(negativeLabel)
                }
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
private fun CenteredMessage(content: @Composable () -> Unit) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(32.dp)) {
        content()
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun NotificationsScreenPreview() {
    val me = UserSummary("me", "lcgwilliam")
    val alex = UserSummary("a", "alex")
    val sam = UserSummary("s", "sam_r")
    FinalprojectTheme {
        Scaffold(
            bottomBar = { AppBottomBar(currentTab = TopLevelTab.NOTIFICATIONS, onTabSelected = {}, notificationCount = 3) }
        ) { padding ->
            NotificationsScreen(
                uiState = NotificationsUiState(
                    friendRequests = listOf(FriendRequest("s_me", sam, isIncoming = true)),
                    invitesForMe = listOf(
                        GroupInvite("1_me", "1", "Climbing Club", me, alex, InviteStatus.AWAITING_INVITEE)
                    ),
                    invitesToApprove = listOf(
                        GroupInvite("2_s", "2", "Fun Group 1", sam, alex, InviteStatus.AWAITING_ADMIN)
                    ),
                    isLoading = false,
                ),
                onAcceptFriend = {},
                onDeclineFriend = {},
                onJoinGroup = {},
                onDeclineInvite = {},
                onApproveInvite = {},
                onRejectInvite = {},
                onMessageShown = {},
                modifier = Modifier.padding(padding)
            )
        }
    }
}
