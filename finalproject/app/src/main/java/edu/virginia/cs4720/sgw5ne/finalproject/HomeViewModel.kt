package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.virginia.cs4720.sgw5ne.finalproject.data.Event
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val events: List<Event> = emptyList(),
    val isLoading: Boolean = true,
    @StringRes val errorRes: Int? = null,
)

/**
 * Home's "Upcoming Events": every event that hasn't ended in every group you belong to,
 * plus your own personal events, soonest first. All live; events drop off within a minute
 * of ending. Past events stay on the group's page and on your calendar.
 */
class HomeViewModel : ViewModel() {

    private val groupRepository = GroupRepository()
    private val eventRepository = EventRepository()

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                eventRepository.observeMySchedule(),
                groupEvents(),
                EventRepository.minuteTicker()
            ) { mine, fromGroups, now ->
                (mine + fromGroups)
                    .distinctBy { it.id } // a group event you're going to appears in both lists
                    .filterNot { it.hasEnded(now) }
                    .sortedBy { it.startMillis }
            }
                .catch { e -> _uiState.update { it.copy(isLoading = false, errorRes = firebaseErrorMessage(e)) } }
                .collect { events -> _uiState.update { it.copy(events = events, isLoading = false, errorRes = null) } }
        }
    }

    /**
     * One live listener per group you're in. When you join or leave a group,
     * the listeners are swapped for the new set.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun groupEvents(): Flow<List<Event>> =
        groupRepository.observeMyGroups()
            .map { groups -> groups.map { it.id } }
            .distinctUntilChanged()
            .flatMapLatest { groupIds ->
                if (groupIds.isEmpty()) flowOf(emptyList())
                else combine(groupIds.map { eventRepository.observeGroupEvents(it) }) { lists -> lists.flatMap { it } }
            }
}
