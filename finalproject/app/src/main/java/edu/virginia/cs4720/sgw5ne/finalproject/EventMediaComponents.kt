package edu.virginia.cs4720.sgw5ne.finalproject

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventMedia
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventMediaRepository
import java.io.File

/** Temporary files for the camera to write photos and videos into, shared via a FileProvider. */
object MediaCapture {
    fun authority(context: Context) = "${context.packageName}.fileprovider"

    /** A new empty file in the cache for the camera app to fill, as a content:// Uri. */
    fun newFileUri(context: Context, isVideo: Boolean): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File.createTempFile("capture_", if (isVideo) ".mp4" else ".jpg", dir)
        return FileProvider.getUriForFile(context, authority(context), file)
    }

    fun hasCamera(context: Context) =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
}

/**
 * "Photos & videos" on a group event: an Add button (photo library, take a photo, record a
 * video), upload progress, and a grid of everything the group has shared. Tapping one opens it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventMediaSection(
    uiState: EventDetailsUiState,
    onUpload: (List<Uri>) -> Unit,
    onDeleteMedia: (EventMedia) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    var viewingId by rememberSaveable { mutableStateOf<String?>(null) }
    // Where the camera is writing; kept across rotation and the app being stopped meanwhile.
    var pendingCapture by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraError by rememberSaveable { mutableStateOf(false) }

    val pickMedia = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(EventMediaRepository.MAX_PICK)
    ) { uris -> onUpload(uris) }

    val onCaptured: (Boolean) -> Unit = { saved ->
        val uri = pendingCapture?.let(Uri::parse)
        pendingCapture = null
        if (uri != null) {
            if (saved) onUpload(listOf(uri))
            else runCatching { context.contentResolver.delete(uri, null, null) }
        }
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture(), onCaptured)
    val recordVideo = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo(), onCaptured)

    fun capture(isVideo: Boolean) {
        val uri = MediaCapture.newFileUri(context, isVideo)
        pendingCapture = uri.toString()
        try {
            if (isVideo) recordVideo.launch(uri) else takePicture.launch(uri)
        } catch (e: ActivityNotFoundException) {
            pendingCapture = null
            runCatching { context.contentResolver.delete(uri, null, null) }
            cameraError = true
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.event_media_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            FilledTonalButton(onClick = { sheetOpen = true }) {
                Icon(Icons.Filled.Add, contentDescription = null) // label says it
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.event_media_add))
            }
        }

        uiState.upload?.let { upload ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.event_media_uploading, upload.current, upload.total),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LinearProgressIndicator(progress = { upload.fraction }, modifier = Modifier.fillMaxWidth())
                Text(
                    text = stringResource(R.string.event_media_keep_open),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when {
            uiState.mediaErrorRes != null -> Text(
                text = stringResource(uiState.mediaErrorRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
            uiState.media.isEmpty() && !uiState.isMediaLoading && uiState.upload == null -> Text(
                text = stringResource(R.string.event_media_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            else -> MediaGrid(uiState.media, onClick = { viewingId = it.id })
        }
    }

    if (sheetOpen) {
        ModalBottomSheet(onDismissRequest = { sheetOpen = false }) {
            Column(modifier = Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
                SheetOption(R.string.event_media_from_photos) {
                    sheetOpen = false
                    pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                }
                if (MediaCapture.hasCamera(context)) {
                    SheetOption(R.string.event_media_take_photo) { sheetOpen = false; capture(isVideo = false) }
                    SheetOption(R.string.event_media_record_video) { sheetOpen = false; capture(isVideo = true) }
                }
            }
        }
    }

    if (cameraError) {
        AlertDialog(
            onDismissRequest = { cameraError = false },
            text = { Text(stringResource(R.string.event_media_no_camera_app)) },
            confirmButton = { TextButton(onClick = { cameraError = false }) { Text(stringResource(R.string.action_done)) } }
        )
    }

    // Look the item up each time so it closes by itself if it's deleted.
    val startIndex = uiState.media.indexOfFirst { it.id == viewingId }
    if (startIndex >= 0) {
        MediaViewer(
            media = uiState.media,
            startIndex = startIndex,
            onDelete = onDeleteMedia,
            onDismiss = { viewingId = null }
        )
    }
}

@Composable
private fun SheetOption(labelRes: Int, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(labelRes)) },
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
    )
}

/** Three square previews per row. (The screen already scrolls, so this isn't a lazy grid.) */
@Composable
private fun MediaGrid(media: List<EventMedia>, onClick: (EventMedia) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        media.chunked(GRID_COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { item ->
                    MediaTile(item, onClick = { onClick(item) }, modifier = Modifier.weight(1f))
                }
                repeat(GRID_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun MediaTile(item: EventMedia, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(
        if (item.isVideo) R.string.event_media_video_by else R.string.event_media_photo_by,
        item.uploaderName
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClickLabel = stringResource(R.string.event_media_open), onClick = onClick)
    ) {
        AsyncImage(
            model = item.previewUrl,
            contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (item.isVideo) {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = null, // the tile's description says it's a video
                tint = Color.White,
                modifier = Modifier.size(36.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape).padding(4.dp)
            )
        }
    }
}

/** Full screen: swipe between items; videos play here. The uploader or organizer can delete. */
@Composable
private fun MediaViewer(
    media: List<EventMedia>,
    startIndex: Int,
    onDelete: (EventMedia) -> Unit,
    onDismiss: () -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = startIndex) { media.size }
    var confirmDelete by remember { mutableStateOf<EventMedia?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(color = Color.Black, contentColor = Color.White, modifier = Modifier.fillMaxSize()) {
            Box {
                HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                    val item = media[page]
                    if (item.isVideo) {
                        VideoPlayer(url = item.url, isCurrent = pagerState.currentPage == page)
                    } else {
                        AsyncImage(
                            model = item.url,
                            contentDescription = stringResource(R.string.event_media_photo_by, item.uploaderName),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                val current = media.getOrNull(pagerState.currentPage)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.5f))
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.event_media_close))
                    }
                    if (current != null) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = current.uploaderName.ifBlank { stringResource(R.string.event_media_someone) },
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = DateUtils.getRelativeTimeSpanString(current.createdMillis).toString(),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (current.canDelete) {
                            IconButton(onClick = { confirmDelete = current }) {
                                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.event_media_delete))
                            }
                        }
                    }
                }
            }
        }

        confirmDelete?.let { item ->
            AlertDialog(
                onDismissRequest = { confirmDelete = null },
                title = {
                    Text(stringResource(if (item.isVideo) R.string.event_media_delete_video else R.string.event_media_delete_photo))
                },
                text = { Text(stringResource(R.string.event_media_delete_body)) },
                confirmButton = {
                    TextButton(onClick = { confirmDelete = null; onDelete(item) }) {
                        Text(stringResource(R.string.event_media_delete), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.action_cancel)) }
                }
            )
        }
    }
}

/** Streams a video with ExoPlayer; plays only while it's the page on screen. */
@Composable
private fun VideoPlayer(url: String, isCurrent: Boolean) {
    val context = LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    DisposableEffect(isCurrent) {
        player.playWhenReady = isCurrent
        onDispose { }
    }
    AndroidView(
        factory = { PlayerView(it).apply { this.player = player } },
        update = { it.player = player },
        modifier = Modifier.fillMaxSize().navigationBarsPadding().padding(top = 64.dp)
    )
}

private const val GRID_COLUMNS = 3
