package edu.virginia.cs4720.sgw5ne.finalproject

import android.app.Application
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import edu.virginia.cs4720.sgw5ne.finalproject.data.ProfilePhotos
import edu.virginia.cs4720.sgw5ne.finalproject.data.ProfileRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserProfile
import edu.virginia.cs4720.sgw5ne.finalproject.data.firebaseErrorMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditProfileUiState(
    /** Your profile as saved; null until loaded. The form starts from the first one loaded. */
    val profile: UserProfile? = null,
    val isLoading: Boolean = true,
    /** Your profile picture, live; null = none. */
    val photo: ByteArray? = null,
    @StringRes val loadErrorRes: Int? = null,
    val isSaving: Boolean = false,
    /** A new picture is uploading, or the old one is being removed. */
    val isChangingPhoto: Boolean = false,
    /** Something failed, shown once, then cleared. */
    @StringRes val messageRes: Int? = null,
    /** Saved: the screen goes back. */
    val isSaved: Boolean = false,
)

/** Your profile picture, display name, pronouns and bio. The picture saves as soon as it's picked. */
class EditProfileViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ProfileRepository()

    private val _uiState = MutableStateFlow(EditProfileUiState())
    val uiState: StateFlow<EditProfileUiState> = _uiState.asStateFlow()

    init {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            _uiState.update { it.copy(isLoading = false, loadErrorRes = R.string.error_permission) }
        } else {
            viewModelScope.launch {
                repository.observeProfile(uid)
                    .catch { e -> _uiState.update { it.copy(isLoading = false, loadErrorRes = firebaseErrorMessage(e)) } }
                    .collect { profile -> _uiState.update { it.copy(profile = profile, isLoading = false) } }
            }
            viewModelScope.launch {
                ProfilePhotos.observe(uid).collect { photo -> _uiState.update { it.copy(photo = photo) } }
            }
        }
    }

    fun save(displayName: String, pronouns: String, bio: String) {
        val error = when {
            displayName.trim().length > ProfileRepository.MAX_DISPLAY_NAME_LENGTH -> R.string.edit_profile_name_too_long
            pronouns.trim().length > ProfileRepository.MAX_PRONOUNS_LENGTH -> R.string.edit_profile_pronouns_too_long
            bio.trim().length > ProfileRepository.MAX_BIO_LENGTH -> R.string.edit_profile_bio_too_long
            else -> null
        }
        if (error != null) {
            _uiState.update { it.copy(messageRes = error) }
            return
        }
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                repository.updateDetails(displayName, pronouns, bio)
                _uiState.update { it.copy(isSaving = false, isSaved = true) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, messageRes = firebaseErrorMessage(e)) }
            }
        }
    }

    fun uploadPhoto(uri: Uri) = changePhoto {
        repository.uploadPhoto(getApplication<Application>().contentResolver, uri)
    }

    fun removePhoto() = changePhoto { repository.removePhoto() }

    private fun changePhoto(action: suspend () -> Unit) {
        if (_uiState.value.isChangingPhoto) return
        _uiState.update { it.copy(isChangingPhoto = true) }
        viewModelScope.launch {
            try {
                action()
                _uiState.update { it.copy(isChangingPhoto = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isChangingPhoto = false, messageRes = firebaseErrorMessage(e)) }
            }
        }
    }

    fun messageShown() {
        _uiState.update { it.copy(messageRes = null) }
    }
}
