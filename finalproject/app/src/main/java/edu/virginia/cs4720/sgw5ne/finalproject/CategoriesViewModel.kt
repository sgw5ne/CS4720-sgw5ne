package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.virginia.cs4720.sgw5ne.finalproject.data.Category
import edu.virginia.cs4720.sgw5ne.finalproject.data.CategoryRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.Group
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CategoriesUiState(
    val categories: List<Category> = emptyList(),
    /** Your groups, offered as places to share a category with. */
    val groups: List<Group> = emptyList(),
    val isLoading: Boolean = true,
    @StringRes val loadErrorRes: Int? = null,
    /** The category being edited (id blank = new); null = editor closed. */
    val editing: Category? = null,
    val isSaving: Boolean = false,
    @StringRes val editErrorRes: Int? = null,
)

/** Categories page: create, edit (name, color, who sees it) and delete calendar categories. */
class CategoriesViewModel(
    private val repository: CategoryRepository = CategoryRepository(),
    groupRepository: GroupRepository = GroupRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(CategoriesUiState())
    val uiState: StateFlow<CategoriesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeCategories()
                .catch { e -> _uiState.update { it.copy(isLoading = false, loadErrorRes = firebaseErrorMessage(e)) } }
                .collect { list -> _uiState.update { it.copy(categories = list, isLoading = false, loadErrorRes = null) } }
        }
        viewModelScope.launch {
            groupRepository.observeMyGroups()
                .catch { emit(emptyList()) }
                .collect { groups -> _uiState.update { it.copy(groups = groups) } }
        }
    }

    fun newCategory() {
        // Pick the first color not already used, so new categories look different.
        val used = _uiState.value.categories.map { it.colorIndex }.toSet()
        val color = CategoryColors.all.indices.firstOrNull { it !in used } ?: 0
        _uiState.update { it.copy(editing = Category(id = "", name = "", colorIndex = color), editErrorRes = null) }
    }

    fun edit(category: Category) {
        _uiState.update { it.copy(editing = category, editErrorRes = null) }
    }

    fun dismissEditor() {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(editing = null, editErrorRes = null) }
    }

    fun save(category: Category) {
        val trimmed = category.copy(name = category.name.trim())
        val validationError = when {
            trimmed.name.isEmpty() -> R.string.categories_error_name_required
            trimmed.name.length > CategoryRepository.MAX_NAME_LENGTH -> R.string.categories_error_name_too_long
            trimmed.sharedGroupIds.size > CategoryRepository.MAX_SHARED_GROUPS -> R.string.categories_error_too_many_groups
            else -> null
        }
        if (validationError != null) {
            _uiState.update { it.copy(editErrorRes = validationError) }
            return
        }
        runEdit { repository.save(trimmed) }
    }

    fun delete(category: Category) = runEdit { repository.delete(category) }

    /** Saves or deletes, then closes the editor (or shows the error in it). */
    private fun runEdit(action: suspend () -> Unit) {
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
