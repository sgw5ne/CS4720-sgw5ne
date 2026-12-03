package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.virginia.cs4720.sgw5ne.finalproject.data.Group
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the Groups screen shows. Lives in the ViewModel, so it survives rotation. */
data class GroupsUiState(
    val groups: List<Group> = emptyList(),
    val isLoading: Boolean = true,
    @StringRes val loadErrorRes: Int? = null,
    // New group dialog
    val showCreateDialog: Boolean = false,
    val isCreating: Boolean = false,
    @StringRes val createErrorRes: Int? = null,
    /** Name of a just-created group, shown once in a snackbar, then cleared. */
    val createdGroupName: String? = null,
)

class GroupsViewModel(
    private val repository: GroupRepository = GroupRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(GroupsUiState())
    val uiState: StateFlow<GroupsUiState> = _uiState.asStateFlow()

    init {
        // Stays subscribed while the screen is in the back stack; new groups appear automatically.
        viewModelScope.launch {
            repository.observeMyGroups()
                .catch { e -> _uiState.update { it.copy(isLoading = false, loadErrorRes = firebaseErrorMessage(e)) } }
                .collect { groups ->
                    _uiState.update { it.copy(groups = groups, isLoading = false, loadErrorRes = null) }
                }
        }
    }

    fun openCreateDialog() {
        _uiState.update { it.copy(showCreateDialog = true, createErrorRes = null) }
    }

    /** The name was edited: an error about the old name no longer applies. */
    fun createNameChanged() {
        if (_uiState.value.createErrorRes != null) _uiState.update { it.copy(createErrorRes = null) }
    }

    fun dismissCreateDialog() {
        // Don't let the dialog close mid-request; the result would have nowhere to show.
        if (_uiState.value.isCreating) return
        _uiState.update { it.copy(showCreateDialog = false, createErrorRes = null) }
    }

    fun createGroup(name: String) {
        val trimmedName = name.trim()
        val validationError = when {
            trimmedName.isEmpty() -> R.string.groups_error_name_required
            trimmedName.length > GroupRepository.MAX_NAME_LENGTH -> R.string.groups_error_name_too_long
            else -> null
        }
        if (validationError != null) {
            _uiState.update { it.copy(createErrorRes = validationError) }
            return
        }

        _uiState.update { it.copy(isCreating = true, createErrorRes = null) }
        viewModelScope.launch {
            try {
                repository.createGroup(trimmedName)
                _uiState.update {
                    it.copy(isCreating = false, showCreateDialog = false, createdGroupName = trimmedName)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isCreating = false, createErrorRes = firebaseErrorMessage(e)) }
            }
        }
    }

    fun onCreatedMessageShown() {
        _uiState.update { it.copy(createdGroupName = null) }
    }
}
