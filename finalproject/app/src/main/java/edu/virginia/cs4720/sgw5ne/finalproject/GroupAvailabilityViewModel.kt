package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import edu.virginia.cs4720.sgw5ne.finalproject.data.AvailabilityRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.MemberAvailability
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** One member's row: their published schedule, or null if they haven't published one yet. */
data class MemberSchedule(
    val uid: String,
    val username: String,
    val isMe: Boolean,
    val schedule: MemberAvailability?,
)

data class GroupAvailabilityUiState(
    val groupName: String = "",
    val date: LocalDate = LocalDate.now(),
    /** You first, then everyone else by name. */
    val members: List<MemberSchedule> = emptyList(),
    val isLoading: Boolean = true,
    @StringRes val errorRes: Int? = null,
)

/** When's everyone free: a day at a time, each group member's busy/free times. */
class GroupAvailabilityViewModel(private val savedStateHandle: SavedStateHandle) : ViewModel() {

    private val groupId: String = checkNotNull(savedStateHandle[GroupDetailViewModel.ARG_GROUP_ID])
    private val myUid = FirebaseAuth.getInstance().currentUser?.uid
    private val userRepository = UserRepository()

    private val _uiState = MutableStateFlow(
        GroupAvailabilityUiState(
            date = savedStateHandle.get<Long>(KEY_DAY)?.let(LocalDate::ofEpochDay) ?: LocalDate.now()
        )
    )
    val uiState: StateFlow<GroupAvailabilityUiState> = _uiState.asStateFlow()

    private var memberIds: List<String> = emptyList()
    private var names: Map<String, String> = emptyMap()
    private var schedules: Map<String, MemberAvailability> = emptyMap()

    init {
        viewModelScope.launch {
            GroupRepository().observeGroup(groupId)
                .catch { e -> _uiState.update { it.copy(isLoading = false, errorRes = firebaseErrorMessage(e)) } }
                .collect { group ->
                    if (group == null) {
                        _uiState.update { it.copy(isLoading = false, errorRes = R.string.group_missing) }
                        return@collect
                    }
                    _uiState.update { it.copy(groupName = group.name) }
                    if (group.memberIds != memberIds) {
                        memberIds = group.memberIds
                        names = runCatching { userRepository.usernames(memberIds) }.getOrDefault(names)
                    }
                    publishRows(loaded = true)
                }
        }
        viewModelScope.launch {
            AvailabilityRepository().observeGroupSchedules(groupId)
                .catch { e -> _uiState.update { it.copy(isLoading = false, errorRes = firebaseErrorMessage(e)) } }
                .collect { list ->
                    schedules = list.associateBy { it.uid }
                    publishRows(loaded = false)
                }
        }
    }

    private fun publishRows(loaded: Boolean) {
        // People who left keep a stale schedule document; only current members are shown.
        val rows = memberIds.map { uid ->
            MemberSchedule(uid, names[uid].orEmpty(), uid == myUid, schedules[uid])
        }.sortedWith(compareBy({ !it.isMe }, { it.username.lowercase() }))
        _uiState.update { it.copy(members = rows, isLoading = it.isLoading && !loaded) }
    }

    fun showDate(date: LocalDate) {
        savedStateHandle[KEY_DAY] = date.toEpochDay()
        _uiState.update { it.copy(date = date) }
    }

    companion object {
        private const val KEY_DAY = "availabilityDay"
    }
}
