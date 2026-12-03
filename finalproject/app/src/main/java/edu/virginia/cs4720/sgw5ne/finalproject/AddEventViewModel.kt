package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.virginia.cs4720.sgw5ne.finalproject.data.AvailabilityRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.Category
import edu.virginia.cs4720.sgw5ne.finalproject.data.CategoryRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.Group
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.MemberAvailability
import kotlinx.coroutines.Job
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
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
    /** For the chosen group: published schedules of its current members, for suggested times. */
    val schedules: List<MemberAvailability> = emptyList(),
    /** How many members the chosen group has. */
    val groupMemberCount: Int = 0,
    /** Editing this event (from the route), or null when adding a new one. */
    val editingEventId: String? = null,
    /** Editing: the event is still loading, so the form waits for its values. */
    val isLoadingEvent: Boolean = false,
    /** Editing: what the form starts with. */
    val initial: EventDraft? = null,
)

/** A form's worth of an event, in the pickers' units. */
data class EventDraft(
    val title: String,
    val location: String,
    val groupId: String?,
    val categoryId: String?,
    /** Midnight UTC of the event's (local) day, as the DatePicker uses. */
    val dateUtcMillis: Long,
    val startMinute: Int,
    val endMinute: Int,
    val startMillis: Long,
)

/** Add event. An optional group id comes from the route ("add_event?groupId=..."). */
class AddEventViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val eventRepository = EventRepository()
    private val groupRepository = GroupRepository()
    private val categoryRepository = CategoryRepository()

    private val editingEventId: String? = savedStateHandle[ARG_EVENT_ID]

    private val _uiState = MutableStateFlow(
        AddEventUiState(
            initialGroupId = savedStateHandle[ARG_GROUP_ID],
            editingEventId = editingEventId,
            isLoadingEvent = editingEventId != null,
        )
    )
    val uiState: StateFlow<AddEventUiState> = _uiState.asStateFlow()

    init {
        editingEventId?.let { id ->
            viewModelScope.launch {
                try {
                    val event = eventRepository.observeEvent(id).first()
                    if (event == null) {
                        _uiState.update { it.copy(isLoadingEvent = false, errorRes = R.string.event_missing) }
                        return@launch
                    }
                    val zone = ZoneId.systemDefault()
                    val start = Instant.ofEpochMilli(event.startMillis).atZone(zone)
                    val end = Instant.ofEpochMilli(event.endMillis).atZone(zone)
                    _uiState.update {
                        it.copy(
                            isLoadingEvent = false,
                            initialGroupId = event.groupId,
                            initial = EventDraft(
                                title = event.title,
                                location = event.location,
                                groupId = event.groupId,
                                categoryId = event.categoryId,
                                dateUtcMillis = start.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
                                startMinute = start.hour * 60 + start.minute,
                                endMinute = end.hour * 60 + end.minute,
                                startMillis = event.startMillis,
                            )
                        )
                    }
                } catch (e: Exception) {
                    _uiState.update { it.copy(isLoadingEvent = false, errorRes = firebaseErrorMessage(e)) }
                }
            }
        }
        viewModelScope.launch {
            groupRepository.observeMyGroups()
                // If groups can't load, the form still works for personal events.
                .catch { }
                .collect { groups ->
                    _uiState.update { it.copy(groups = groups) }
                    refreshSchedules()
                }
        }
        viewModelScope.launch {
            categoryRepository.observeCategories()
                // Without categories, personal events are just uncategorized.
                .catch { }
                .collect { categories -> _uiState.update { it.copy(categories = categories) } }
        }
    }

    private var scheduleJob: Job? = null
    private var watchedGroupId: String? = null
    private var watchedSchedules: List<MemberAvailability> = emptyList()

    /** Follows the chosen group's schedules so the form can suggest times (null = none). */
    fun watchGroup(groupId: String?) {
        if (groupId == watchedGroupId) return
        watchedGroupId = groupId
        scheduleJob?.cancel()
        watchedSchedules = emptyList()
        refreshSchedules()
        if (groupId == null) return
        scheduleJob = viewModelScope.launch {
            AvailabilityRepository().observeGroupSchedules(groupId)
                // Suggestions are a convenience; without them the form still works.
                .catch { emit(emptyList()) }
                .collect { schedules ->
                    watchedSchedules = schedules
                    refreshSchedules()
                }
        }
    }

    /** Only current members count (someone who left may still have an old schedule there). */
    private fun refreshSchedules() {
        val memberIds = _uiState.value.groups.firstOrNull { it.id == watchedGroupId }?.memberIds.orEmpty()
        _uiState.update { state ->
            state.copy(
                schedules = watchedSchedules.filter { it.uid in memberIds },
                groupMemberCount = memberIds.size
            )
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
            // Editing an event that already happened (e.g. fixing its title) is fine, as long
            // as it isn't moved into the past.
            start.isBefore(Instant.now()) && start.toEpochMilli() != _uiState.value.initial?.startMillis ->
                R.string.add_event_error_in_past
            else -> null
        }
        if (validationError != null || start == null || end == null) {
            _uiState.update { it.copy(errorRes = validationError) }
            return
        }

        _uiState.update { it.copy(isSaving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                if (editingEventId != null) {
                    eventRepository.updateEvent(editingEventId, trimmedTitle, trimmedLocation, start, end, category)
                } else {
                    eventRepository.createEvent(trimmedTitle, trimmedLocation, start, end, group, category)
                }
                _uiState.update { it.copy(isSaving = false, isSaved = true) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, errorRes = firebaseErrorMessage(e)) }
            }
        }
    }

    companion object {
        const val ARG_GROUP_ID = "groupId"
        const val ARG_EVENT_ID = "eventId"
    }
}
