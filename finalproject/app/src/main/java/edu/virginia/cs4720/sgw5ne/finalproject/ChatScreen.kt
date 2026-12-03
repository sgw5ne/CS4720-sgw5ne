package edu.virginia.cs4720.sgw5ne.finalproject

import edu.virginia.cs4720.sgw5ne.finalproject.data.ChatMedia
import coil3.compose.AsyncImage
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ListItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Add
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.ChatMessage

/**
 * A chat: messages oldest to newest (newest at the bottom), and a box to write. Direct chats with
 * people you aren't friends with go through message requests (see [DirectState]).
 * Tapping the title opens the group or the person's profile. Photos (from the library or the
 * in-app camera) can be attached, and voice notes recorded, in group chats and accepted direct
 * chats. The microphone permission is asked for the first time you tap the mic.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    uiState: ChatUiState,
    onBackClick: () -> Unit,
    onTitleClick: () -> Unit,
    onSend: (String) -> Boolean,
    onAcceptRequest: () -> Unit,
    onDeleteRequest: () -> Unit,
    onMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
    onSendMedia: (Uri, String) -> Boolean = { _, _ -> false },
    onStartVoice: () -> Unit = {},
    onStopVoice: (send: Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    // Microphone permission: asked when you tap the mic. After a "no", a dialog explains; if
    // Android won't ask again ("don't ask again", or denied twice), it points to Settings instead.
    var micDeniedDialog by rememberSaveable { mutableStateOf(false) }
    var micBlocked by rememberSaveable { mutableStateOf(false) }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            onStartVoice()
        } else {
            micBlocked = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)
            micDeniedDialog = true
        }
    }
    fun recordVoice() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) onStartVoice() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }
    // Leaving the chat stops any voice note that's playing.
    DisposableEffect(Unit) { onDispose { VoicePlayback.stop() } }
    // A picked or just-taken photo waiting to be sent with the next message.
    var attachment by rememberSaveable { mutableStateOf<String?>(null) }
    var attachSheetOpen by rememberSaveable { mutableStateOf(false) }
    var cameraOpen by rememberSaveable { mutableStateOf(false) }
    var viewingId by rememberSaveable { mutableStateOf<String?>(null) }
    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) attachment = uri.toString()
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val message = uiState.messageRes?.let { stringResource(it) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onMessageShown()
        }
    }
    var draft by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    // Keep the newest message in view as messages arrive.
    LaunchedEffect(uiState.messages.size) {
        if (uiState.messages.isNotEmpty()) listState.animateScrollToItem(uiState.messages.lastIndex)
    }

    Box(modifier = modifier.fillMaxSize().imePadding()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header: back + chat name (tap for the group or profile).
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            onClickLabel = stringResource(
                                if (uiState.isGroup) R.string.chat_open_group else R.string.chat_open_profile
                            ),
                            onClick = onTitleClick
                        )
                        .padding(vertical = 4.dp)
                ) {
                    val otherUid = uiState.otherUid
                    if (otherUid != null) UserAvatar(otherUid, uiState.title, size = 36, live = true)
                    else InitialsAvatar(uiState.title, size = 36)
                    Text(
                        text = if (uiState.isGroup) uiState.title else stringResource(R.string.profile_handle, uiState.title),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 12.dp).semantics { heading() }
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    uiState.loadErrorRes != null -> Text(
                        stringResource(uiState.loadErrorRes),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.Center).padding(32.dp)
                    )
                    uiState.isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    uiState.messages.isEmpty() -> Text(
                        stringResource(if (uiState.isGroup) R.string.chat_empty_group else R.string.chat_empty_direct),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center).padding(32.dp)
                    )
                    else -> LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(uiState.messages, key = { _, m -> m.id }) { index, msg ->
                            val previous = uiState.messages.getOrNull(index - 1)
                            val next = uiState.messages.getOrNull(index + 1)
                            MessageBubble(
                                onOpenMedia = { viewingId = msg.id },
                                message = msg,
                                isMine = msg.senderId == uiState.myUid,
                                // Group chats name the sender at the start of each run of their messages.
                                senderName = if (uiState.isGroup && msg.senderId != uiState.myUid &&
                                    !sameRun(previous, msg)
                                ) uiState.names[msg.senderId].orEmpty() else null,
                                showTime = !sameRun(msg, next),
                                startsRun = !sameRun(previous, msg),
                            )
                        }
                    }
                }
            }

            DirectBanner(uiState)

            if (uiState.directState == DirectState.REQUEST_RECEIVED) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                ) {
                    OutlinedButton(
                        onClick = onDeleteRequest,
                        enabled = !uiState.isWorking,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text(stringResource(R.string.chat_request_delete)) }
                    Button(
                        onClick = onAcceptRequest,
                        enabled = !uiState.isWorking,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { LoadingButtonContent(uiState.isWorking, stringResource(R.string.chat_request_accept)) }
                }
            } else if (uiState.loadErrorRes == null) {
                if (uiState.isSending) {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Text(
                            stringResource(R.string.chat_sending_media),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
                val pending = attachment?.takeIf { uiState.canAttach }
                if (pending != null) {
                    AttachmentPreview(uri = Uri.parse(pending), onRemove = { attachment = null })
                }
                val recordingMillis = uiState.recordingMillis
                if (recordingMillis != null) {
                    RecordingBar(
                        millis = recordingMillis,
                        onDiscard = { onStopVoice(false) },
                        onSend = { onStopVoice(true) }
                    )
                } else Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 12.dp)
                ) {
                    if (uiState.canAttach) {
                        IconButton(onClick = { attachSheetOpen = true }, enabled = !uiState.isSending) {
                            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.chat_attach))
                        }
                    } else {
                        Spacer(Modifier.width(8.dp))
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = {
                            Text(stringResource(if (pending != null) R.string.chat_caption_hint else R.string.chat_hint))
                        },
                        maxLines = 5,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.weight(1f)
                    )
                    if (uiState.canAttach && pending == null && draft.isBlank()) {
                        // Nothing typed: the mic takes the send button's place.
                        IconButton(onClick = ::recordVoice, enabled = !uiState.isSending) {
                            Icon(MicIcon, contentDescription = stringResource(R.string.chat_record_voice))
                        }
                    } else IconButton(
                        onClick = {
                            if (pending != null) {
                                if (onSendMedia(Uri.parse(pending), draft)) {
                                    attachment = null
                                    draft = ""
                                }
                            } else if (onSend(draft)) {
                                draft = ""
                            }
                        },
                        enabled = if (pending != null) !uiState.isSending else draft.isNotBlank()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.chat_send))
                    }
                }
            }
        }
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp))
    }

    if (attachSheetOpen) {
        ModalBottomSheet(onDismissRequest = { attachSheetOpen = false }) {
            Column(modifier = Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
                AttachOption(R.string.event_media_from_photos) {
                    attachSheetOpen = false
                    pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                if (MediaCapture.hasCamera(context)) {
                    AttachOption(R.string.event_media_take_photo) { attachSheetOpen = false; cameraOpen = true }
                }
            }
        }
    }
    if (cameraOpen) {
        InAppCamera(
            onCaptured = { uri -> cameraOpen = false; attachment = uri.toString() },
            onDismiss = { cameraOpen = false }
        )
    }
    if (micDeniedDialog) {
        AlertDialog(
            onDismissRequest = { micDeniedDialog = false },
            title = { Text(stringResource(R.string.chat_mic_permission_title)) },
            text = { Text(stringResource(if (micBlocked) R.string.chat_mic_blocked_body else R.string.chat_mic_permission_body)) },
            confirmButton = {
                TextButton(onClick = {
                    micDeniedDialog = false
                    if (micBlocked) {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } else {
                        micPermission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }) {
                    Text(stringResource(if (micBlocked) R.string.action_open_settings else R.string.chat_mic_try_again))
                }
            },
            dismissButton = {
                TextButton(onClick = { micDeniedDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
    // Look the message up each time, so the viewer closes if it disappears.
    uiState.messages.firstOrNull { it.id == viewingId }?.media?.let { media ->
        ChatMediaViewer(media = media, onDismiss = { viewingId = null })
    }
}

/** Shown in place of the text box while recording: discard, a running timer, and send. */
@Composable
private fun RecordingBar(millis: Long, onDiscard: () -> Unit, onSend: () -> Unit) {
    val label = stringResource(R.string.chat_voice_recording, formatDuration(millis))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 12.dp)
    ) {
        IconButton(onClick = onDiscard) {
            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.chat_voice_discard))
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 56.dp)
                .padding(horizontal = 12.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(MaterialTheme.colorScheme.error)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
        IconButton(onClick = onSend) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.chat_voice_send))
        }
    }
}

@Composable
private fun AttachOption(labelRes: Int, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(labelRes)) },
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
    )
}

/** The photo about to be sent, with a button to take it off. */
@Composable
private fun AttachmentPreview(uri: Uri, onRemove: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(64.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            AsyncImage(model = uri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Text(
            stringResource(R.string.chat_attached_photo),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
        )
        IconButton(onClick = onRemove) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.chat_remove_attachment))
        }
    }
}

/** Full screen: the photo. */
@Composable
private fun ChatMediaViewer(media: ChatMedia, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(color = Color.Black, contentColor = Color.White, modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize()) {
                StoredPhoto(
                    photoPath = media.photoPath,
                    thumb = media.thumb,
                    contentDescription = stringResource(R.string.chat_photo),
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.statusBarsPadding().padding(8.dp)
                ) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.event_media_close), tint = Color.White) }
            }
        }
    }
}

/** Messages from the same person within 5 minutes read as one run. */
private fun sameRun(a: ChatMessage?, b: ChatMessage?) =
    a != null && b != null && a.senderId == b.senderId && b.sentMillis - a.sentMillis < 5 * 60 * 1000L

@Composable
private fun DirectBanner(uiState: ChatUiState) {
    val textRes = when (uiState.directState) {
        DirectState.NEW_REQUEST -> R.string.chat_banner_new_request
        DirectState.REQUEST_SENT -> R.string.chat_banner_request_sent
        DirectState.REQUEST_RECEIVED -> R.string.chat_banner_request_received
        else -> return
    }
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(textRes, uiState.title),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun MessageBubble(
    onOpenMedia: () -> Unit,
    message: ChatMessage,
    isMine: Boolean,
    senderName: String?,
    showTime: Boolean,
    startsRun: Boolean,
) {
    Column(
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
        modifier = Modifier.fillMaxWidth().padding(top = if (startsRun) 8.dp else 0.dp)
    ) {
        if (!senderName.isNullOrBlank()) {
            Text(
                text = senderName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, bottom = 2.dp)
            )
        }
        Surface(
            color = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Column {
                message.media?.let { media ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(240.dp)
                            .clickable(
                                onClickLabel = stringResource(R.string.chat_open_photo),
                                onClick = onOpenMedia
                            )
                    ) {
                        AsyncImage(
                            model = media.thumb,
                            contentDescription = stringResource(R.string.chat_photo),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                message.voice?.let { voice -> VoiceNoteContent(voice) }
                if (message.text.isNotBlank()) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
        if (showTime) {
            Text(
                text = if (message.isPending) stringResource(R.string.chat_sending) else chatTime(message.sentMillis),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
            )
        }
    }
}
