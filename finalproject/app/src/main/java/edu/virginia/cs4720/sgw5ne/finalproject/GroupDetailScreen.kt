package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupRepository
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.Event
import edu.virginia.cs4720.sgw5ne.finalproject.data.Group
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupInvite
import edu.virginia.cs4720.sgw5ne.finalproject.data.InviteStatus
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserSummary
import edu.virginia.cs4720.sgw5ne.finalproject.ui.theme.FinalprojectTheme

/**
 * Group page: the group's name and size, its upcoming events (with a "New event"
 * button) and its member list, where "Invite friends" invites your friends to join.
 * Admins get a settings button (top right) to require admin approval for invites.
 * Opened by tapping a group or its Members button.
 */
@Composable
fun GroupDetailScreen(
    uiState: GroupDetailUiState,
    onBackClick: () -> Unit,
    onNewEventClick: () -> Unit,
    onEventClick: (Event) -> Unit,
    onAvailabilityClick: () -> Unit,
    onChatClick: () -> Unit,
    onMemberClick: (String) -> Unit,
    onInviteFriendsClick: () -> Unit,
    onInviteFriend: (UserSummary) -> Unit,
    onDismissInviteDialog: () -> Unit,
    onSettingsClick: () -> Unit,
    onRequireAdminApprovalChange: (Boolean) -> Unit,
    onDismissSettings: () -> Unit,
    onMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
    manage: GroupManagement = GroupManagement(),
) {
    val group = uiState.group

    val snackbarHostState = remember { SnackbarHostState() }
    val message = when (val m = uiState.message) {
        is GroupMessage.Invited -> stringResource(R.string.group_invite_sent, m.username)
        is GroupMessage.SentForApproval -> stringResource(R.string.group_invite_sent_for_approval, m.username)
        is GroupMessage.Failed -> stringResource(m.errorRes)
        is GroupMessage.Done -> stringResource(m.textRes, m.arg)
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
        floatingActionButton = {
            if (group != null) {
                ExtendedFloatingActionButton(
                    onClick = onNewEventClick,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) }, // label says it
                    text = { Text(stringResource(R.string.group_new_event)) },
                    modifier = Modifier.fabLabel(stringResource(R.string.group_new_event)),
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            }
        },
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            // Header: back arrow + group name (+ settings for admins).
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 16.dp)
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
                if (group != null) {
                    IconButton(onClick = onChatClick) {
                        Icon(Icons.Filled.Email, contentDescription = stringResource(R.string.group_chat))
                    }
                }
                if (group != null && uiState.isAdmin) {
                    IconButton(onClick = onSettingsClick) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.group_settings))
                    }
                }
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
                    onAvailabilityClick = onAvailabilityClick,
                    onMemberClick = onMemberClick,
                    onInviteFriendsClick = onInviteFriendsClick,
                    manage = manage
                )
            }
        }
    }

    if (uiState.showInviteDialog && group != null) {
        InviteFriendsDialog(
            friends = uiState.invitableFriends,
            hasAnyFriends = uiState.friends.isNotEmpty(),
            // Explain up front when your invites will need an admin's OK.
            needsApproval = group.requireAdminApproval && !uiState.isAdmin,
            pendingInviteTo = uiState::pendingInviteTo,
            invitingUid = uiState.invitingUid,
            onInviteFriend = onInviteFriend,
            onDismiss = onDismissInviteDialog
        )
    }

    if (uiState.showSettings && group != null) {
        GroupSettingsDialog(
            groupName = group.name,
            requireAdminApproval = group.requireAdminApproval,
            isSaving = uiState.isSavingSettings || uiState.isManaging,
            isOwner = uiState.isOwner,
            onRename = manage.onRename,
            onDeleteGroup = manage.onDeleteGroup,
            onRequireAdminApprovalChange = onRequireAdminApprovalChange,
            onDismiss = onDismissSettings
        )
    }
}

/**
 * Your friends who aren't in the group yet, each with an Invite button (or the state of the
 * invite you already sent). Stays open so you can invite several people.
 */
@Composable
private fun InviteFriendsDialog(
    friends: List<UserSummary>,
    hasAnyFriends: Boolean,
    needsApproval: Boolean,
    pendingInviteTo: (String) -> GroupInvite?,
    invitingUid: String?,
    onInviteFriend: (UserSummary) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.group_invite_friends)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(
                        if (needsApproval) R.string.group_invite_explainer_approval
                        else R.string.group_invite_explainer
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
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
                    val pending = pendingInviteTo(friend.uid)
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        leadingContent = { UserAvatar(friend.uid, friend.username) },
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.profile_handle, friend.username),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingContent = {
                            if (pending != null) {
                                Text(
                                    text = stringResource(
                                        when (pending.status) {
                                            InviteStatus.AWAITING_ADMIN -> R.string.group_invite_status_awaiting_admin
                                            InviteStatus.AWAITING_INVITEE -> R.string.group_invite_status_invited
                                        }
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                TextButton(
                                    onClick = { onInviteFriend(friend) },
                                    enabled = invitingUid == null,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    LoadingButtonContent(invitingUid == friend.uid, stringResource(R.string.group_invite))
                                }
                            }
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = invitingUid == null) {
                Text(stringResource(R.string.action_done))
            }
        }
    )
}

/** Admin settings. The switch saves straight away. */
@Composable
private fun GroupSettingsDialog(
    groupName: String,
    requireAdminApproval: Boolean,
    isSaving: Boolean,
    isOwner: Boolean,
    onRename: (String) -> Unit,
    onDeleteGroup: () -> Unit,
    onRequireAdminApprovalChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable(groupName) { mutableStateOf(groupName) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.group_delete_title, groupName)) },
            text = { Text(stringResource(R.string.group_delete_body)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDeleteGroup() }) {
                    Text(stringResource(R.string.group_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.group_settings)) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Rename: saved with its own button, since the switch below saves as soon as it's flipped.
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.group_setting_name)) },
                    singleLine = true,
                    enabled = !isSaving,
                    isError = name.trim().length > GroupRepository.MAX_NAME_LENGTH,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { onRename(name) },
                    enabled = !isSaving && name.trim().isNotEmpty() && name.trim() != groupName
                ) { Text(stringResource(R.string.group_setting_rename)) }
            }
            // The whole row toggles the switch: a large touch target and one TalkBack announcement.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = requireAdminApproval,
                        enabled = !isSaving,
                        role = Role.Switch,
                        onValueChange = onRequireAdminApprovalChange
                    )
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.group_setting_require_approval),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(
                            if (requireAdminApproval) R.string.group_setting_require_approval_on
                            else R.string.group_setting_require_approval_off
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = requireAdminApproval, onCheckedChange = null, enabled = !isSaving)
            }
            // Only the owner can delete the group, and it can't be undone, so it asks first.
            if (isOwner) {
                HorizontalDivider()
                TextButton(
                    onClick = { confirmDelete = true },
                    enabled = !isSaving,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    if (isSaving) LoadingButtonContent(true, stringResource(R.string.group_delete))
                    else Text(stringResource(R.string.group_delete), color = MaterialTheme.colorScheme.error)
                }
            }
          }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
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
    onAvailabilityClick: () -> Unit,
    onMemberClick: (String) -> Unit,
    onInviteFriendsClick: () -> Unit,
    manage: GroupManagement,
) {
    var confirm by remember { mutableStateOf<PendingConfirm?>(null) }

    var showPast by rememberSaveable { mutableStateOf(false) }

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

        item(key = "availability") {
            OutlinedButton(onClick = onAvailabilityClick, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.DateRange, contentDescription = null) // label says it
                Text(
                    text = stringResource(R.string.group_see_availability),
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }

        item(key = "events-header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(R.string.group_events)
                // Past events stay here so their photos can still be found.
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !showPast,
                        onClick = { showPast = false },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) { Text(stringResource(R.string.group_events_upcoming)) }
                    SegmentedButton(
                        selected = showPast,
                        onClick = { showPast = true },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) { Text(stringResource(R.string.group_events_past)) }
                }
            }
        }
        val events = if (showPast) uiState.pastEvents else uiState.events
        if (events.isEmpty()) {
            item(key = "events-empty") {
                Text(
                    text = stringResource(if (showPast) R.string.group_no_past_events else R.string.group_no_events),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        } else {
            items(events, key = { "event-${it.id}" }) { event ->
                EventCard(event = event, onClick = { onEventClick(event) })
            }
        }

        item(key = "members-header") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.weight(1f)) { SectionHeader(R.string.groups_members) }
                TextButton(onClick = onInviteFriendsClick, modifier = Modifier.padding(top = 12.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null) // label says it
                    Text(
                        text = stringResource(R.string.group_invite_friends),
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
                        MemberRow(
                            member,
                            onClick = if (member.uid == uiState.myUid) null else ({ onMemberClick(member.uid) }),
                            actions = memberActions(uiState, member),
                            enabled = !uiState.isManaging,
                            onAction = { action ->
                                when (action) {
                                    MemberAction.MAKE_ADMIN -> manage.onSetAdmin(member, true)
                                    MemberAction.REMOVE_ADMIN -> manage.onSetAdmin(member, false)
                                    MemberAction.MAKE_OWNER -> confirm = PendingConfirm.Transfer(member)
                                    MemberAction.REMOVE -> confirm = PendingConfirm.Remove(member)
                                }
                            }
                        )
                    }
                }
            }
        }

        item(key = "leave") {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                TextButton(
                    onClick = { confirm = PendingConfirm.Leave },
                    enabled = !uiState.isOwner && !uiState.isManaging
                ) {
                    Text(stringResource(R.string.group_leave), color = MaterialTheme.colorScheme.error)
                }
                if (uiState.isOwner) {
                    Text(
                        stringResource(R.string.group_owner_cant_leave),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }
    }

    confirm?.let {
        ConfirmDialog(confirm = it, groupName = group.name, manage = manage, onDismiss = { confirm = null })
    }
}

@Composable
private fun MemberRow(
    member: GroupMember,
    onClick: (() -> Unit)?,
    actions: List<MemberAction>,
    enabled: Boolean,
    onAction: (MemberAction) -> Unit,
) {
    ListItem(
        modifier = if (onClick == null) Modifier
        else Modifier.clickable(onClickLabel = stringResource(R.string.user_open_profile), onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        leadingContent = { UserAvatar(member.uid, member.username) },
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (roleRes != null) {
                    Text(
                        text = stringResource(roleRes),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (actions.isNotEmpty()) {
                    var menuOpen by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { menuOpen = true }, enabled = enabled) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.group_member_options, member.username)
                            )
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            actions.forEach { action ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(action.labelRes),
                                            color = if (action == MemberAction.REMOVE) MaterialTheme.colorScheme.error
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = { menuOpen = false; onAction(action) }
                                )
                            }
                        }
                    }
                }
            }
        }
    )
}

/** What an admin or the owner can do to a member, from the member's menu. */
enum class MemberAction(@StringRes val labelRes: Int) {
    MAKE_ADMIN(R.string.group_make_admin),
    REMOVE_ADMIN(R.string.group_remove_admin),
    MAKE_OWNER(R.string.group_make_owner),
    REMOVE(R.string.group_remove_member),
}

/**
 * Who can do what (matches firestore.rules): admins make members admins and remove members;
 * the owner also removes admins, takes the admin role away, and hands the group on.
 * Nobody acts on the owner or on themselves here.
 */
private fun memberActions(uiState: GroupDetailUiState, member: GroupMember): List<MemberAction> {
    if (!uiState.isAdmin || member.uid == uiState.myUid || member.isOwner) return emptyList()
    return buildList {
        if (!member.isAdmin) add(MemberAction.MAKE_ADMIN)
        if (uiState.isOwner && member.isAdmin) add(MemberAction.REMOVE_ADMIN)
        if (uiState.isOwner) add(MemberAction.MAKE_OWNER)
        if (!member.isAdmin || uiState.isOwner) add(MemberAction.REMOVE)
    }
}

/** A step that needs a yes first. */
private sealed interface PendingConfirm {
    data class Remove(val member: GroupMember) : PendingConfirm
    data class Transfer(val member: GroupMember) : PendingConfirm
    data object Leave : PendingConfirm
}

/** The group page's management actions, wired to GroupDetailViewModel. */
data class GroupManagement(
    val onRename: (String) -> Unit = {},
    val onLeave: () -> Unit = {},
    val onRemoveMember: (GroupMember) -> Unit = {},
    val onSetAdmin: (GroupMember, Boolean) -> Unit = { _, _ -> },
    val onTransferOwnership: (GroupMember) -> Unit = {},
    val onDeleteGroup: () -> Unit = {},
)

@Composable
private fun ConfirmDialog(
    confirm: PendingConfirm,
    groupName: String,
    manage: GroupManagement,
    onDismiss: () -> Unit,
) {
    val (title, body, action) = when (confirm) {
        is PendingConfirm.Remove -> Triple(
            stringResource(R.string.group_remove_title, confirm.member.username),
            stringResource(R.string.group_remove_body),
            stringResource(R.string.group_remove_member)
        )
        is PendingConfirm.Transfer -> Triple(
            stringResource(R.string.group_make_owner_title, confirm.member.username),
            stringResource(R.string.group_make_owner_body),
            stringResource(R.string.group_make_owner)
        )
        PendingConfirm.Leave -> Triple(
            stringResource(R.string.group_leave_title, groupName),
            stringResource(R.string.group_leave_body),
            stringResource(R.string.group_leave)
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                when (confirm) {
                    is PendingConfirm.Remove -> manage.onRemoveMember(confirm.member)
                    is PendingConfirm.Transfer -> manage.onTransferOwnership(confirm.member)
                    PendingConfirm.Leave -> manage.onLeave()
                }
            }) {
                Text(
                    action,
                    color = if (confirm is PendingConfirm.Transfer) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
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
                onAvailabilityClick = {},
                onChatClick = {},
                onMemberClick = {},
                onInviteFriendsClick = {},
                onInviteFriend = {},
                onDismissInviteDialog = {},
                onSettingsClick = {},
                onRequireAdminApprovalChange = {},
                onDismissSettings = {},
                onMessageShown = {}
            )
        }
    }
}
