package edu.virginia.cs4720.sgw5ne.finalproject

import android.app.Application
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import edu.virginia.cs4720.sgw5ne.finalproject.data.Event
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventMedia
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventMediaRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EventDetailsUiState(
    val event: Event? = null,
    val isLoading: Boolean = true,
    /** A join / leave / delete request is in flight. */
    val isWorking: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** Set after this user deletes the event; the screen goes back when it sees this. */
    val isDeleted: Boolean = false,
    /** Photos and videos on a group event, newest first. */
    val media: List<EventMedia> = emptyList(),
    val isMediaLoading: Boolean = true,
    @StringRes val mediaErrorRes: Int? = null,
    /** Uploads in progress, or null when none. */
    val upload: UploadProgress? = null,
    /** A one-off message about uploading or deleting media, shown once. */
    @StringRes val mediaMessageRes: Int? = null,
)

/** Uploading item [current] of [total]; [fraction] (0..1) of the current file is sent. */
data class UploadProgress(val current: Int, val total: Int, val fraction: Float)

/** Event Details. The event id comes from the navigation route ("event/{eventId}"). */
class EventDetailsViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val repository = EventRepository()
    private val mediaRepository = EventMediaRepository()
    private val eventId: String = checkNotNull(savedStateHandle[ARG_EVENT_ID])

    private val _uiState = MutableStateFlow(EventDetailsUiState())
    val uiState: StateFlow<EventDetailsUiState> = _uiState.asStateFlow()

    private val listener: Job = viewModelScope.launch {
        repository.observeEvent(eventId)
            .catch { e ->
                // After our own delete, the listener can lose read access; that's expected, not an error.
                if (!_uiState.value.isDeleted) {
                    _uiState.update { it.copy(isLoading = false, errorRes = firebaseErrorMessage(e)) }
                }
            }
            // Live: "going" counts update as other people join or leave.
            .collect { event -> _uiState.update { it.copy(event = event, isLoading = false) } }
    }

    // Media are only on group events, and who may delete them depends on organizing the event.
    // Wait for the event to know both, then listen.
    private val mediaListener: Job = viewModelScope.launch {
        val event = _uiState.map { it.event }.filterNotNull().first()
        if (event.groupId == null) {
            _uiState.update { it.copy(isMediaLoading = false) }
            return@launch
        }
        mediaRepository.observeMedia(eventId, canDeleteAll = event.isOrganizer)
            .catch { e ->
                if (!_uiState.value.isDeleted) {
                    _uiState.update { it.copy(isMediaLoading = false, mediaErrorRes = firebaseErrorMessage(e)) }
                }
            }
            .collect { media -> _uiState.update { it.copy(media = media, isMediaLoading = false, mediaErrorRes = null) } }
    }

    /** Files waiting to upload, in order; one upload runs at a time. */
    private val uploadQueue = ArrayDeque<Uri>()
    private var uploadsInBatch = 0
    private var uploadsDone = 0
    private var uploadJob: Job? = null

    /** Uploads photos or videos (from the picker or the camera) to this event. */
    fun upload(uris: List<Uri>) {
        if (uris.isEmpty()) return
        uploadQueue.addAll(uris)
        uploadsInBatch += uris.size
        if (uploadJob?.isActive == true) {
            _uiState.update { it.copy(upload = it.upload?.copy(total = uploadsInBatch)) }
            return
        }
        uploadJob = viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            var failure: Int? = null
            while (uploadQueue.isNotEmpty()) {
                val uri = uploadQueue.removeFirst()
                _uiState.update { it.copy(upload = UploadProgress(uploadsDone + 1, uploadsInBatch, 0f)) }
                try {
                    mediaRepository.upload(resolver, eventId, uri) { fraction ->
                        _uiState.update { it.copy(upload = it.upload?.copy(fraction = fraction)) }
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Keep going with the rest; say what went wrong at the end.
                    failure = firebaseErrorMessage(e)
                } finally {
                    deleteCameraFile(uri)
                }
                uploadsDone++
            }
            uploadsInBatch = 0
            uploadsDone = 0
            _uiState.update { it.copy(upload = null, mediaMessageRes = failure ?: R.string.event_media_uploaded) }
        }
    }

    fun deleteMedia(media: EventMedia) {
        viewModelScope.launch {
            try {
                mediaRepository.delete(eventId, media)
            } catch (e: Exception) {
                _uiState.update { it.copy(mediaMessageRes = firebaseErrorMessage(e)) }
            }
        }
    }

    fun mediaMessageShown() {
        _uiState.update { it.copy(mediaMessageRes = null) }
    }

    /** Photos and videos taken with the camera are temporary copies; the upload is the keeper. */
    private fun deleteCameraFile(uri: Uri) {
        val app = getApplication<Application>()
        if (uri.authority == MediaCapture.authority(app)) {
            runCatching { app.contentResolver.delete(uri, null, null) }
        }
    }

    fun join() = runAction { repository.join(eventId) }

    fun leave() = runAction { repository.leave(eventId) }

    fun delete() = runAction {
        listener.cancel()
        mediaListener.cancel()
        uploadJob?.cancel()
        repository.delete(eventId)
        _uiState.update { it.copy(isDeleted = true) }
    }

    private fun runAction(action: suspend () -> Unit) {
        if (_uiState.value.isWorking) return
        _uiState.update { it.copy(isWorking = true, errorRes = null) }
        viewModelScope.launch {
            try {
                action()
                _uiState.update { it.copy(isWorking = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isWorking = false, errorRes = firebaseErrorMessage(e)) }
            }
        }
    }

    companion object {
        const val ARG_EVENT_ID = "eventId"
    }
}
