package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.virginia.cs4720.sgw5ne.finalproject.data.Event
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.SharedCalendarRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class CalendarUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val month: YearMonth = YearMonth.now(),
    val myEvents: List<Event> = emptyList(),
    /** Friends' and group members' events shared with you. */
    val sharedEvents: List<Event> = emptyList(),
    val showMine: Boolean = true,
    val showShared: Boolean = true,
    val isLoading: Boolean = true,
    @StringRes val errorRes: Int? = null,
) {
    /** The events being shown (per the filters), by the day they start. */
    val eventsByDay: Map<LocalDate, List<Event>>
        get() {
            val zone = ZoneId.systemDefault()
            val shown = (if (showMine) myEvents else emptyList()) + (if (showShared) sharedEvents else emptyList())
            return shown
                .sortedBy { it.startMillis }
                .groupBy { Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalDate() }
        }
}

/** The full calendar page: a month grid and the selected day's events. */
class CalendarViewModel(private val savedStateHandle: SavedStateHandle) : ViewModel() {

    private val eventRepository = EventRepository()
    private val sharedRepository = SharedCalendarRepository()

    private val _uiState = MutableStateFlow(
        // The selected day survives rotation and process death; the month follows it.
        savedStateHandle.get<Long>(KEY_SELECTED_DAY)?.let { LocalDate.ofEpochDay(it) }
            ?.let { CalendarUiState(selectedDate = it, month = YearMonth.from(it)) }
            ?: CalendarUiState()
    )
    val uiState: StateFlow<CalendarUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            eventRepository.observeMyCalendar()
                .catch { e -> _uiState.update { it.copy(isLoading = false, errorRes = firebaseErrorMessage(e)) } }
                .collect { events -> _uiState.update { it.copy(myEvents = events, isLoading = false, errorRes = null) } }
        }
        viewModelScope.launch {
            sharedRepository.observeSharedWithMe()
                .catch { emit(emptyList()) }
                .collect { events -> _uiState.update { it.copy(sharedEvents = events) } }
        }
    }

    fun selectDate(date: LocalDate) {
        savedStateHandle[KEY_SELECTED_DAY] = date.toEpochDay()
        _uiState.update { it.copy(selectedDate = date, month = YearMonth.from(date)) }
    }

    fun showMonth(month: YearMonth) {
        _uiState.update { it.copy(month = month) }
    }

    fun goToToday() = selectDate(LocalDate.now())

    fun setShowMine(show: Boolean) = _uiState.update { it.copy(showMine = show) }

    fun setShowShared(show: Boolean) = _uiState.update { it.copy(showShared = show) }

    private companion object {
        const val KEY_SELECTED_DAY = "selectedDay"
    }
}
