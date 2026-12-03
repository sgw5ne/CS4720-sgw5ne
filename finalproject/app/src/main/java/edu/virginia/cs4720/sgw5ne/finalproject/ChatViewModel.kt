package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import android.app.Application
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import edu.virginia.cs4720.sgw5ne.finalproject.data.ChatKey
import edu.virginia.cs4720.sgw5ne.finalproject.data.ChatMessage
import edu.virginia.cs4720.sgw5ne.finalproject.data.ChatRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.DirectChat
import edu.virginia.cs4720.sgw5ne.finalproject.data.FriendRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/** Where a direct chat stands, which decides the banner and whether you can type. */
enum class DirectState {
    /** Not a direct chat. */
    NONE,
    /** Friends, or an accepted request: chat away. */
    OPEN,
    /** Nothing sent yet and you aren't friends: your first message becomes a request. */
    NEW_REQUEST,
    /** You sent a request; they haven't accepted. You can keep writing. */
    REQUEST_SENT,
    /** They sent you a request: accept or delete it before replying. */
    REQUEST_RECEIVED,
}

data class ChatUiState(
    val title: String = "",
    val isGroup: Boolean = false,
    /** The other person (direct chats), for their picture. */
    val otherUid: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    /** uid → username, for showing who wrote what in group chats. */
    val names: Map<String, String> = emptyMap(),
    val myUid: String? = null,
    val directState: DirectState = DirectState.NONE,
    val isLoading: Boolean = true,
    /** The chat can't be shown (e.g. you left the group). */
    @StringRes val loadErrorRes: Int? = null,
    /** Accepting or deleting a request. */
    val isWorking: Boolean = false,
    /** Something failed (sending, accepting...), shown once, then cleared. */
    @StringRes val messageRes: Int? = null,
    /** The request was deleted; the screen goes back. */
    val isClosed: Boolean = false,
    /** A photo is being prepared and sent. */
    val isSendingPhoto: Boolean = false,
    /** Recording a voice note: how long so far. Null when not recording. */
    val recordingMillis: Long? = null,
    /** A voice note is being sent. */
    val isSendingVoice: Boolean = false,
) {
    val isSending: Boolean get() = isSendingPhoto || isSendingVoice

    /** Photos: in group chats, and direct chats once you're friends or it was accepted. */
    val canAttach: Boolean get() = isGroup || directState == DirectState.OPEN
}

/** One chat. The route gives "group" + groupId, or "dm" + the other person's uid. */
class ChatViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val kind: String = checkNotNull(savedStateHandle[ARG_KIND])
    private val id: String = checkNotNull(savedStateHandle[ARG_ID])
    val key: ChatKey = if (kind == KIND_GROUP) ChatKey.Group(id) else ChatKey.Direct(id)

    private val myUid = FirebaseAuth.getInstance().currentUser?.uid
    private val repository = ChatRepository()

    private val _uiState = MutableStateFlow(ChatUiState(isGroup = kind == KIND_GROUP, myUid = myUid))
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var directChat: DirectChat? = null
    private var directLoaded = false
    private var isFriend = false

    init {
        viewModelScope.launch {
            repository.observeMessages(key)
                .catch { e -> _uiState.update { it.copy(isLoading = false, loadErrorRes = firebaseErrorMessage(e)) } }
                .collect { messages ->
                    _uiState.update { it.copy(messages = messages, isLoading = false) }
                    // You're looking at it, so it's read. (Not for a request you haven't accepted.)
                    if (_uiState.value.directState != DirectState.REQUEST_RECEIVED) {
                        runCatching { repository.markRead(key) }
                    }
                }
        }
        when (val k = key) {
            is ChatKey.Group -> viewModelScope.launch {
                GroupRepository().observeGroup(k.groupId)
                    .catch { e -> _uiState.update { it.copy(loadErrorRes = firebaseErrorMessage(e)) } }
                    .collect { group ->
                        if (group == null) {
                            _uiState.update { it.copy(loadErrorRes = R.string.group_missing) }
                        } else {
                            val names = repository.usernames(group.memberIds)
                            _uiState.update { it.copy(title = group.name, names = it.names + names) }
                        }
                    }
            }
            is ChatKey.Direct -> {
                viewModelScope.launch {
                    val names = repository.usernames(listOfNotNull(k.otherUid, myUid))
                    _uiState.update { it.copy(title = names[k.otherUid].orEmpty(), names = names) }
                }
                _uiState.update { it.copy(otherUid = k.otherUid) }
                viewModelScope.launch {
                    repository.observeDirectChat(k.otherUid)
                        .catch { e -> _uiState.update { it.copy(loadErrorRes = firebaseErrorMessage(e)) } }
                        .collect { chat ->
                            directChat = chat
                            directLoaded = true
                            refreshDirectState()
                        }
                }
                viewModelScope.launch {
                    FriendRepository().observeFriends().catch { }.collect { friends ->
                        isFriend = friends.any { it.uid == k.otherUid }
                        refreshDirectState()
                    }
                }
            }
        }
    }

    private fun refreshDirectState() {
        val chat = directChat
        val state = when {
            !directLoaded -> DirectState.OPEN
            chat == null -> if (isFriend) DirectState.OPEN else DirectState.NEW_REQUEST
            !chat.isRequest -> DirectState.OPEN
            chat.requesterId == myUid -> DirectState.REQUEST_SENT
            else -> DirectState.REQUEST_RECEIVED
        }
        _uiState.update { it.copy(directState = state) }
    }

    /** Sends [text] (trimmed). Returns false if there's nothing to send. */
    fun send(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.length > ChatRepository.MAX_MESSAGE_LENGTH) {
            _uiState.update { it.copy(messageRes = R.string.chat_too_long) }
            return false
        }
        viewModelScope.launch {
            try {
                when (val k = key) {
                    is ChatKey.Group -> repository.sendToGroup(k.groupId, trimmed)
                    is ChatKey.Direct -> repository.sendDirect(k.otherUid, trimmed)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(messageRes = R.string.chat_not_sent) }
            }
        }
        return true
    }

    /**
     * Sends the photo at [uri] with [caption]. Returns false (and sends nothing) if one is
     * already sending or this chat doesn't take photos.
     */
    fun sendPhoto(uri: Uri, caption: String): Boolean {
        val state = _uiState.value
        if (state.isSending || !state.canAttach) return false
        if (caption.trim().length > ChatRepository.MAX_MESSAGE_LENGTH) {
            _uiState.update { it.copy(messageRes = R.string.chat_too_long) }
            return false
        }
        val app = getApplication<Application>()
        _uiState.update { it.copy(isSendingPhoto = true) }
        viewModelScope.launch {
            try {
                repository.sendPhoto(
                    key = key,
                    resolver = app.contentResolver,
                    uri = uri,
                    caption = caption.trim(),
                    preview = app.getString(R.string.chat_preview_photo),
                )
                _uiState.update { it.copy(isSendingPhoto = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSendingPhoto = false, messageRes = firebaseErrorMessage(e)) }
            }
        }
        return true
    }

    // ---------------------------------------------------------------- voice notes
    // The recorder lives here, not in the screen, so rotating the phone doesn't cut a recording off.

    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var recordingStartedAt = 0L
    private var recordingTicker: Job? = null

    /**
     * Starts recording a voice note (the screen has already checked microphone permission).
     * Stops by itself at [ChatRepository.MAX_VOICE_MS] and sends what it has.
     */
    fun startRecording() {
        val state = _uiState.value
        if (recorder != null || state.isSending || !state.canAttach) return
        val app = getApplication<Application>()
        val file = File(File(app.cacheDir, "voice").apply { mkdirs() }, "voice_${System.currentTimeMillis()}.m4a")
        val newRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(app) else {
            @Suppress("DEPRECATION") MediaRecorder()
        }
        try {
            newRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(22_050)
                // About 4 KB a second: two minutes fits in one Firestore document.
                setAudioEncodingBitRate(32_000)
                setMaxDuration(ChatRepository.MAX_VOICE_MS.toInt())
                setOnInfoListener { _, what, _ ->
                    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) stopRecording(send = true)
                }
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
        } catch (e: Exception) {
            newRecorder.release()
            file.delete()
            _uiState.update { it.copy(messageRes = R.string.chat_voice_failed) }
            return
        }
        recorder = newRecorder
        recordingFile = file
        recordingStartedAt = SystemClock.elapsedRealtime()
        _uiState.update { it.copy(recordingMillis = 0L) }
        recordingTicker = viewModelScope.launch {
            while (true) {
                _uiState.update { it.copy(recordingMillis = SystemClock.elapsedRealtime() - recordingStartedAt) }
                delay(200)
            }
        }
    }

    /** Stops recording: [send] it, or throw it away. Very short recordings aren't sent. */
    fun stopRecording(send: Boolean) {
        val activeRecorder = recorder ?: return
        val file = recordingFile
        recorder = null
        recordingFile = null
        recordingTicker?.cancel()
        val durationMs = (SystemClock.elapsedRealtime() - recordingStartedAt).coerceAtMost(ChatRepository.MAX_VOICE_MS)
        // stop() throws if nothing usable was recorded (e.g. stopped right away).
        val recorded = runCatching { activeRecorder.stop() }.isSuccess
        activeRecorder.release()
        _uiState.update { it.copy(recordingMillis = null) }
        if (file == null) return
        if (!send || !recorded || durationMs < MIN_VOICE_MS) {
            file.delete()
            if (send) _uiState.update { it.copy(messageRes = R.string.chat_voice_too_short) }
            return
        }
        val preview = getApplication<Application>().getString(R.string.chat_preview_voice)
        _uiState.update { it.copy(isSendingVoice = true) }
        viewModelScope.launch {
            try {
                repository.sendVoice(key, file, durationMs, preview)
                _uiState.update { it.copy(isSendingVoice = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSendingVoice = false, messageRes = firebaseErrorMessage(e)) }
            } finally {
                file.delete()
            }
        }
    }

    override fun onCleared() {
        // Leaving the chat mid-recording throws the recording away.
        stopRecording(send = false)
    }

    fun acceptRequest() = runAction { repository.acceptRequest(id) }

    fun deleteRequest() = runAction {
        repository.deleteRequest(id)
        _uiState.update { it.copy(isClosed = true) }
    }

    fun messageShown() {
        _uiState.update { it.copy(messageRes = null) }
    }

    private fun runAction(action: suspend () -> Unit) {
        if (_uiState.value.isWorking) return
        _uiState.update { it.copy(isWorking = true) }
        viewModelScope.launch {
            try {
                action()
                _uiState.update { it.copy(isWorking = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isWorking = false, messageRes = firebaseErrorMessage(e)) }
            }
        }
    }

    companion object {
        const val ARG_KIND = "kind"
        const val ARG_ID = "id"
        const val KIND_GROUP = "group"
        const val KIND_DIRECT = "dm"
        private const val MIN_VOICE_MS = 1_000L
    }
}
