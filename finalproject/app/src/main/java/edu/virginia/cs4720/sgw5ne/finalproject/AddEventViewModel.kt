package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.virginia.cs4720.sgw5ne.finalproject.data.Category
import edu.virginia.cs4720.sgw5ne.finalproject.data.CategoryRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.Group
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

data class AddEventUiState(
    /** Groups the user can add the event to (in addition to "Just me"). */
    val groups: List<Group> = emptyList(),
    /** Your calendar categories, offered for personal events. */
    val categories: List<Category> = emptyList(),
    /** Group to preselect, from the route (set when opened from a group page). */
    val initialGroupId: String? = null,
    val isSaving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** Set once the event is saved; the screen goes back when it sees this. */
    val isSaved: Boolean = false,
)

/** Add event. An optional group id comes from the route ("add_event?groupId=..."). */
class AddEventViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val eventRepository = EventRepository()
    private val groupRepository = GroupRepository()
    private val categoryRepository = CategoryRepository()

    private val _uiState = MutableStateFlow(
        AddEventUiState(initialGroupId = savedStateHandle[ARG_GROUP_ID])
    )
    val uiState: StateFlow<AddEventUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            groupRepository.observeMyGroups()
                // If groups can't load, the form still works for personal events.
                .catch { }
                .collect { groups -> _uiState.update { it.copy(groups = groups) } }
        }
        viewModelScope.launch {
            categoryRepository.observeCategories()
                // Without categories, personal events are just uncategorized.
                .catch { }
                .collect { categories -> _uiState.update { it.copy(categories = categories) } }
        }
    }

    /**
     * @param groupId the chosen group, or null for a personal event
     * @param categoryId personal events only: the chosen category, or null for none
     * @param dateUtcMillis the DatePicker's selection (midnight UTC of the chosen day)
     * @param startMinute / endMinute minutes after midnight, from the TimePickers
     */
    fun save(
        title: String,
        location: String,
        groupId: String?,
        categoryId: String?,
        dateUtcMillis: Long?,
        startMinute: Int?,
        endMinute: Int?
    ) {
        val trimmedTitle = title.trim()
        val trimmedLocation = location.trim()
        val zone = ZoneId.systemDefault()

        fun toInstant(date: LocalDate, minute: Int): Instant =
            LocalDateTime.of(date, LocalTime.of(minute / 60, minute % 60)).atZone(zone).toInstant()

        val date = dateUtcMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
        val start = if (date != null && startMinute != null) toInstant(date, startMinute) else null
        val end = if (date != null && endMinute != null) toInstant(date, endMinute) else null
        val group = groupId?.let { id -> _uiState.value.groups.firstOrNull { it.id == id } }
        // Categories are for personal events; a deleted category just means none.
        val category = if (groupId != null) null
        else categoryId?.let { id -> _uiState.value.categories.firstOrNull { it.id == id } }

        val validationError = when {
            trimmedTitle.isEmpty() -> R.string.add_event_error_title_required
            trimmedTitle.length > EventRepository.MAX_TITLE_LENGTH -> R.string.add_event_error_title_too_long
            trimmedLocation.length > EventRepository.MAX_LOCATION_LENGTH -> R.string.add_event_error_location_too_long
            groupId != null && group == null -> R.string.add_event_error_group_unavailable
            start == null || end == null -> R.string.add_event_error_pick_date_time
            !end.isAfter(start) -> R.string.add_event_error_end_before_start
            start.isBefore(Instant.now()) -> R.string.add_event_error_in_past
            else -> null
        }
        if (validationError != null || start == null || end == null) {
            _uiState.update { it.copy(errorRes = validationError) }
            return
        }

        _uiState.update { it.copy(isSaving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                eventRepository.createEvent(trimmedTitle, trimmedLocation, start, end, group, category)
                _uiState.update { it.copy(isSaving = false, isSaved = true) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, errorRes = firebaseErrorMessage(e)) }
            }
        }
    }

    companion object {
        const val ARG_GROUP_ID = "groupId"
    }
}
