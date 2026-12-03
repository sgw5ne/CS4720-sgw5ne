package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.virginia.cs4720.sgw5ne.finalproject.data.AvailabilityBlock
import edu.virginia.cs4720.sgw5ne.finalproject.data.AvailabilityLevel
import edu.virginia.cs4720.sgw5ne.finalproject.data.AvailabilityRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

data class AvailabilityUiState(
    /** Weekly blocks, by weekday and time. */
    val weekly: List<AvailabilityBlock> = emptyList(),
    /** One-time blocks that haven't ended, soonest first. */
    val upcoming: List<AvailabilityBlock> = emptyList(),
    val isLoading: Boolean = true,
    @StringRes val loadErrorRes: Int? = null,
    /** The block being edited (blank id = new); null = editor closed. */
    val editing: AvailabilityBlock? = null,
    val isSaving: Boolean = false,
    @StringRes val editErrorRes: Int? = null,
)

/** My availability: times you mark as busy, flexible or available for your groups to see. */
class AvailabilityViewModel(
    private val repository: AvailabilityRepository = AvailabilityRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(AvailabilityUiState())
    val uiState: StateFlow<AvailabilityUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeBlocks()
                .catch { e -> _uiState.update { it.copy(isLoading = false, loadErrorRes = firebaseErrorMessage(e)) } }
                .collect { blocks ->
                    val zone = ZoneId.systemDefault()
                    val now = System.currentTimeMillis()
                    val (weekly, once) = blocks.partition { it.repeatWeekly }
                    _uiState.update {
                        it.copy(
                            weekly = weekly.sortedBy { block ->
                                val start = Instant.ofEpochMilli(block.startMillis).atZone(zone)
                                start.dayOfWeek.value * 24 * 60 + start.hour * 60 + start.minute
                            },
                            upcoming = once.filter { block -> block.endMillis > now },
                            isLoading = false,
                            loadErrorRes = null,
                        )
                    }
                }
        }
    }

    /** Opens the editor for a new block: busy, today, the next whole hour for an hour. */
    fun newBlock() {
        val zone = ZoneId.systemDefault()
        val hour = (LocalTime.now().hour + 1).coerceAtMost(22)
        val start = LocalDate.now().atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        _uiState.update {
            it.copy(
                editing = AvailabilityBlock("", start, start + 60 * 60 * 1000L, AvailabilityLevel.BUSY),
                editErrorRes = null
            )
        }
    }

    fun edit(block: AvailabilityBlock) {
        _uiState.update { it.copy(editing = block, editErrorRes = null) }
    }

    fun dismissEditor() {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(editing = null, editErrorRes = null) }
    }

    /**
     * Saves the editor's block.
     * @param dateUtcMillis the DatePicker's selection (midnight UTC of the chosen day)
     * @param startMinute / endMinute minutes after local midnight; the block ends the same day
     */
    fun save(
        id: String,
        level: AvailabilityLevel,
        dateUtcMillis: Long,
        startMinute: Int,
        endMinute: Int,
        repeatWeekly: Boolean,
        note: String,
    ) {
        val trimmedNote = note.trim()
        val error = when {
            endMinute <= startMinute -> R.string.add_event_error_end_before_start
            trimmedNote.length > AvailabilityRepository.MAX_NOTE_LENGTH -> R.string.availability_error_note_too_long
            else -> null
        }
        if (error != null) {
            _uiState.update { it.copy(editErrorRes = error) }
            return
        }
        val zone = ZoneId.systemDefault()
        val date = Instant.ofEpochMilli(dateUtcMillis).atZone(ZoneOffset.UTC).toLocalDate()
        fun at(minute: Int) = date.atTime(minute / 60, minute % 60).atZone(zone).toInstant().toEpochMilli()
        val block = AvailabilityBlock(id, at(startMinute), at(endMinute), level, repeatWeekly, trimmedNote)
        run { repository.saveBlock(block) }
    }

    fun delete(block: AvailabilityBlock) = run { repository.deleteBlock(block.id) }

    private fun run(action: suspend () -> Unit) {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true, editErrorRes = null) }
        viewModelScope.launch {
            try {
                action()
                _uiState.update { it.copy(isSaving = false, editing = null) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, editErrorRes = firebaseErrorMessage(e)) }
            }
        }
    }
}
