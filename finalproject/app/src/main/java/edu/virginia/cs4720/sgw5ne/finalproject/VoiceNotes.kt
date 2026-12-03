package edu.virginia.cs4720.sgw5ne.finalproject

import android.content.Context
import android.media.MediaPlayer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.FirebaseFirestore
import edu.virginia.cs4720.sgw5ne.finalproject.data.PhotoStore
import edu.virginia.cs4720.sgw5ne.finalproject.data.VoiceNote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Plays voice notes, one at a time: starting one stops any other. The audio is downloaded from
 * Firestore the first time, saved in the cache, then played from there.
 */
object VoicePlayback {
    private var player: MediaPlayer? = null
    private val _playing = MutableStateFlow<String?>(null)
    /** The audio path playing now, if any. */
    val playing = _playing.asStateFlow()
    private val _loading = MutableStateFlow<String?>(null)
    /** The audio path being downloaded to play, if any. */
    val loading = _loading.asStateFlow()

    /** Plays [audioPath], or stops it if it's the one playing. */
    suspend fun toggle(context: Context, audioPath: String) {
        if (_playing.value == audioPath) {
            stop()
            return
        }
        stop()
        _loading.value = audioPath
        try {
            val file = File(File(context.cacheDir, "voice").apply { mkdirs() }, "play_${audioPath.hashCode()}.m4a")
            if (!file.exists()) {
                val bytes = PhotoStore.load(FirebaseFirestore.getInstance(), audioPath) ?: return
                withContext(Dispatchers.IO) { file.writeBytes(bytes) }
            }
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener { stop() }
                start()
            }
            _playing.value = audioPath
        } finally {
            _loading.value = null
        }
    }

    fun stop() {
        player?.release()
        player = null
        _playing.value = null
    }

    fun positionMs(): Long = runCatching { player?.currentPosition?.toLong() }.getOrNull() ?: 0L
}

/** "1:05" */
fun formatDuration(millis: Long): String {
    val seconds = millis / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

/** A voice note in a message bubble: play / pause, progress, and its length. */
@Composable
fun VoiceNoteContent(voice: VoiceNote, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playingPath by VoicePlayback.playing.collectAsState()
    val loadingPath by VoicePlayback.loading.collectAsState()
    val isPlaying = playingPath == voice.audioPath
    val isLoading = loadingPath == voice.audioPath
    var positionMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            positionMs = VoicePlayback.positionMs()
            delay(100)
        }
        positionMs = 0L
    }
    val duration = voice.durationMs.coerceAtLeast(1L)

    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.padding(end = 12.dp)) {
        IconButton(onClick = { scope.launch { runCatching { VoicePlayback.toggle(context, voice.audioPath) } } }) {
            when {
                isLoading -> CircularProgressIndicator(
                    color = LocalContentColor.current,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp)
                )
                isPlaying -> Icon(PauseIcon, contentDescription = stringResource(R.string.chat_voice_pause))
                else -> Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.chat_voice_play, formatDuration(voice.durationMs))
                )
            }
        }
        LinearProgressIndicator(
            progress = { (positionMs.toFloat() / duration).coerceIn(0f, 1f) },
            color = LocalContentColor.current,
            trackColor = LocalContentColor.current.copy(alpha = 0.3f),
            modifier = Modifier.width(120.dp)
        )
        Text(
            text = formatDuration(if (isPlaying) positionMs else voice.durationMs),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

/** Material's microphone and pause icons (not in the core icon set this app uses). */
val MicIcon: ImageVector = materialIcon(
    "Mic",
    "M12,14c1.66,0 2.99,-1.34 2.99,-3L15,5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3z" +
        "M17.3,11c0,3 -2.54,5.1 -5.3,5.1S6.7,14 6.7,11L5,11c0,3.41 2.72,6.23 6,6.72L11,21h2v-3.28" +
        "c3.28,-0.48 6,-3.3 6,-6.72h-1.7z"
)
val PauseIcon: ImageVector = materialIcon("Pause", "M6,19h4L10,5L6,5v14zM14,5v14h4L18,5h-4z")

private fun materialIcon(name: String, pathData: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(pathData = addPathNodes(pathData), fill = SolidColor(Color.Black))
        .build()
