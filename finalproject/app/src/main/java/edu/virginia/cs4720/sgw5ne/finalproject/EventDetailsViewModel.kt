package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.virginia.cs4720.sgw5ne.finalproject.data.Event
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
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
)

/** Event Details. The event id comes from the navigation route ("event/{eventId}"). */
class EventDetailsViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val repository = EventRepository()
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

    fun join() = runAction { repository.join(eventId) }

    fun leave() = runAction { repository.leave(eventId) }

    fun delete() = runAction {
        listener.cancel()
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
