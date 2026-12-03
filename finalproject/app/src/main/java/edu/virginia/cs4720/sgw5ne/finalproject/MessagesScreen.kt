package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.ChatKey
import edu.virginia.cs4720.sgw5ne.finalproject.data.ChatSummary
import edu.virginia.cs4720.sgw5ne.finalproject.data.MessageRequest
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserSummary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Messages: every group you're in has a chat here; DMs appear once someone writes. Top right:
 * Message requests (from people you aren't friends with) and New message (to a friend).
 */
@Composable
fun MessagesScreen(
    uiState: MessagesUiState,
    onChatClick: (ChatKey) -> Unit,
    onRequestsClick: () -> Unit,
    onNewMessageTo: (UserSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickingRecipient by rememberSaveable { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 16.dp, bottom = 8.dp)
        ) {
            Text(
                text = stringResource(R.string.tab_messages),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            IconButton(onClick = onRequestsClick) {
                val count = uiState.requests.size
                val description = if (count == 0) stringResource(R.string.messages_requests)
                else pluralStringResource(R.plurals.messages_requests_description, count, count)
                BadgedBox(badge = { if (count > 0) Badge { Text(count.toString()) } }) {
                    Icon(Icons.Filled.MailOutline, contentDescription = description)
                }
            }
            IconButton(onClick = { pickingRecipient = true }) {
                Icon(Icons.Filled.Create, contentDescription = stringResource(R.string.messages_new))
            }
        }

        when {
            uiState.isLoading -> Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                CircularProgressIndicator()
            }
            uiState.errorRes != null -> CenteredText(stringResource(uiState.errorRes), isError = true)
            uiState.chats.isEmpty() -> EmptyMessages(modifier = Modifier.fillMaxSize())
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(uiState.chats, key = { it.key.readKey }) { chat ->
                    ChatRow(chat, onClick = { onChatClick(chat.key) })
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 88.dp), // lines up with the text, not the avatar
                        color = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }
    }

    if (pickingRecipient) {
        NewMessageDialog(
            friends = uiState.friends,
            onPick = { pickingRecipient = false; onNewMessageTo(it) },
            onDismiss = { pickingRecipient = false }
        )
    }
}

@Composable
private fun ChatRow(chat: ChatSummary, onClick: () -> Unit) {
    val isGroup = chat.key is ChatKey.Group
    val title = if (isGroup) chat.title else stringResource(R.string.profile_handle, chat.title)
    // A photo reads as "📷 Photo" (or "📷 its caption"); a voice note as "🎤 Voice note".
    val lastText = when {
        chat.lastIsVoice -> stringResource(R.string.chat_preview_voice)
        chat.lastIsPhoto && !chat.lastMessage.isNullOrBlank() ->
            stringResource(R.string.chat_preview_photo_caption, chat.lastMessage)
        chat.lastIsPhoto -> stringResource(R.string.chat_preview_photo)
        else -> chat.lastMessage
    }
    val preview = when {
        lastText == null -> stringResource(R.string.messages_no_messages_yet)
        chat.awaitingAcceptance -> stringResource(R.string.messages_request_pending)
        chat.lastFromMe -> stringResource(R.string.messages_preview_you, lastText)
        isGroup && chat.lastSenderName.isNotBlank() ->
            stringResource(R.string.messages_preview_sender, chat.lastSenderName, lastText)
        else -> lastText
    }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
        leadingContent = {
            when (val key = chat.key) {
                is ChatKey.Direct -> UserAvatar(key.otherUid, chat.title, size = 48)
                is ChatKey.Group -> InitialsAvatar(chat.title)
            }
        },
        headlineContent = {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        supportingContent = {
            Text(
                text = preview,
                style = MaterialTheme.typography.bodyMedium,
                // Unread chats get bolder preview text so they stand out at a glance.
                fontWeight = if (chat.unread) FontWeight.SemiBold else FontWeight.Normal,
                color = if (chat.unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                chat.lastMillis?.let {
                    Text(
                        text = chatTime(it),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (chat.unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (chat.unread) {
                    val description = stringResource(R.string.messages_unread)
                    Badge(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.semantics { contentDescription = description }
                    )
                }
            }
        }
    )
}

/** Message requests: people you aren't friends with who wrote to you. Open one to accept or delete it. */
@Composable
fun MessageRequestsScreen(
    uiState: MessagesUiState,
    onBackClick: () -> Unit,
    onRequestClick: (MessageRequest) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 16.dp, start = 4.dp)) {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
            Text(
                stringResource(R.string.messages_requests),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() }
            )
        }
        Text(
            stringResource(R.string.messages_requests_explainer),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
        )
        when {
            uiState.isLoading -> Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                CircularProgressIndicator()
            }
            uiState.requests.isEmpty() -> CenteredText(stringResource(R.string.messages_requests_empty))
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(uiState.requests, key = { it.from.uid }) { request ->
                    ListItem(
                        modifier = Modifier.clickable(onClick = { onRequestClick(request) }),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                        leadingContent = { UserAvatar(request.from.uid, request.from.username, size = 48) },
                        headlineContent = {
                            Text(
                                stringResource(R.string.profile_handle, request.from.username),
                                style = MaterialTheme.typography.titleMedium
                            )
                        },
                        supportingContent = {
                            Text(request.lastMessage, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        },
                        trailingContent = {
                            Text(
                                chatTime(request.lastMillis),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 88.dp), color = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
        }
    }
}

/** "New message": pick one of your friends. */
@Composable
private fun NewMessageDialog(
    friends: List<UserSummary>,
    onPick: (UserSummary) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.messages_new)) },
        text = {
            if (friends.isEmpty()) {
                Text(stringResource(R.string.messages_new_no_friends))
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                    items(friends, key = { it.uid }) { friend ->
                        ListItem(
                            leadingContent = { UserAvatar(friend.uid, friend.username) },
                            headlineContent = { Text(stringResource(R.string.profile_handle, friend.username)) },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                            modifier = Modifier.clickable { onPick(friend) }
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

@Composable
private fun EmptyMessages(modifier: Modifier = Modifier) {
    Box(contentAlignment = Alignment.Center, modifier = modifier.padding(32.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.messages_empty_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.messages_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CenteredText(text: String, isError: Boolean = false) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(32.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** "3:20 PM" today, "Tue" this week, otherwise "Dec 1". */
fun chatTime(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val time = Instant.ofEpochMilli(millis).atZone(zone)
    val today = LocalDate.now(zone)
    return when {
        time.toLocalDate() == today -> time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
        time.toLocalDate().isAfter(today.minusDays(7)) -> time.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault()))
        else -> time.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))
    }
}
