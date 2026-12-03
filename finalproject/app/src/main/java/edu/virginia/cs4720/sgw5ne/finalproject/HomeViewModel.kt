package edu.virginia.cs4720.sgw5ne.finalproject

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import edu.virginia.cs4720.sgw5ne.finalproject.data.Event
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.HomeEvents
import edu.virginia.cs4720.sgw5ne.finalproject.data.SettingsRepository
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
    /** Settings → Home shows: only events you're going to. */
    val onlyGoing: Boolean = false,
)

/**
 * Home's "Upcoming Events": every event that hasn't ended in every group you belong to,
 * plus your own personal events, soonest first. All live; events drop off within a minute
 * of ending. Past events stay on the group's page and on your calendar. With Settings → Home
 * shows → "Only events I'm going to", events you haven't joined are left out.
 */
class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val groupRepository = GroupRepository()
    private val eventRepository = EventRepository()
    private val settingsRepository = SettingsRepository(application)

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                eventRepository.observeMySchedule(),
                groupEvents(),
                EventRepository.minuteTicker(),
                settingsRepository.settings.map { it.homeEvents == HomeEvents.GOING }.distinctUntilChanged()
            ) { mine, fromGroups, now, onlyGoing ->
                val events = (mine + fromGroups)
                    .distinctBy { it.id } // a group event you're going to appears in both lists
                    .filterNot { it.hasEnded(now) }
                    .filter { !onlyGoing || it.isGoing || it.isPersonal }
                    .sortedBy { it.startMillis }
                events to onlyGoing
            }
                .catch { e -> _uiState.update { it.copy(isLoading = false, errorRes = firebaseErrorMessage(e)) } }
                .collect { (events, onlyGoing) ->
                    _uiState.update { it.copy(events = events, isLoading = false, errorRes = null, onlyGoing = onlyGoing) }
                }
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
