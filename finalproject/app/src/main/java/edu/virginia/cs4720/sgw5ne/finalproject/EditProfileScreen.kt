package edu.virginia.cs4720.sgw5ne.finalproject

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.ProfileRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserProfile

/**
 * Edit your profile: picture (from your photos or taken with the in-app camera; saved as soon as
 * you choose one), display name, pronouns and bio (saved with Save). Your username is changed
 * separately, from the Profile menu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileScreen(
    uiState: EditProfileUiState,
    onBackClick: () -> Unit,
    onPhotoPicked: (Uri) -> Unit,
    onRemovePhoto: () -> Unit,
    onSave: (displayName: String, pronouns: String, bio: String) -> Unit,
    onMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val message = uiState.messageRes?.let { stringResource(it) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onMessageShown()
        }
    }
    val context = LocalContext.current
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPhotoPicked(uri)
    }
    var photoSheetOpen by rememberSaveable { mutableStateOf(false) }
    var cameraOpen by rememberSaveable { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize().imePadding()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 32.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 16.dp)) {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
                Text(
                    stringResource(R.string.edit_profile_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(start = 8.dp).semantics { heading() }
                )
            }

            val profile = uiState.profile
            when {
                uiState.loadErrorRes != null -> Text(
                    stringResource(uiState.loadErrorRes),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp)
                )
                uiState.isLoading || profile == null -> Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth().padding(48.dp)
                ) { CircularProgressIndicator() }
                else -> EditProfileForm(
                    profile = profile,
                    uiState = uiState,
                    onPickPhoto = { photoSheetOpen = true },
                    onRemovePhoto = onRemovePhoto,
                    onSave = onSave
                )
            }
        }
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }

    // Where the new picture comes from: your photos, or the in-app camera.
    if (photoSheetOpen) {
        ModalBottomSheet(onDismissRequest = { photoSheetOpen = false }) {
            Column(modifier = Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
                PhotoSourceOption(R.string.event_media_from_photos) {
                    photoSheetOpen = false
                    pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                if (MediaCapture.hasCamera(context)) {
                    PhotoSourceOption(R.string.event_media_take_photo) { photoSheetOpen = false; cameraOpen = true }
                }
            }
        }
    }
    if (cameraOpen) {
        InAppCamera(
            onCaptured = { uri -> cameraOpen = false; onPhotoPicked(uri) },
            onDismiss = { cameraOpen = false },
            startWithFront = true
        )
    }
}

@Composable
private fun PhotoSourceOption(labelRes: Int, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(labelRes)) },
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
    )
}

@Composable
private fun EditProfileForm(
    profile: UserProfile,
    uiState: EditProfileUiState,
    onPickPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onSave: (String, String, String) -> Unit,
) {
    // The form starts from the profile as first loaded; a new picture doesn't reset typing.
    var displayName by rememberSaveable { mutableStateOf(profile.displayName) }
    var pronouns by rememberSaveable { mutableStateOf(profile.pronouns) }
    var bio by rememberSaveable { mutableStateOf(profile.bio) }
    val busy = uiState.isSaving

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(contentAlignment = Alignment.Center) {
            ProfileAvatar(profile.username, uiState.photo, size = 112)
            if (uiState.isChangingPhoto) CircularProgressIndicator()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onPickPhoto,
                enabled = !uiState.isChangingPhoto,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(if (uiState.photo == null) R.string.edit_profile_add_photo else R.string.edit_profile_change_photo))
            }
            if (uiState.photo != null) {
                TextButton(
                    onClick = onRemovePhoto,
                    enabled = !uiState.isChangingPhoto,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text(stringResource(R.string.edit_profile_remove_photo), color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    LimitedField(
        value = displayName,
        onValueChange = { displayName = it },
        labelRes = R.string.edit_profile_display_name,
        max = ProfileRepository.MAX_DISPLAY_NAME_LENGTH,
        enabled = !busy,
        hint = stringResource(R.string.edit_profile_display_name_hint, profile.username),
    )
    LimitedField(
        value = pronouns,
        onValueChange = { pronouns = it },
        labelRes = R.string.edit_profile_pronouns,
        max = ProfileRepository.MAX_PRONOUNS_LENGTH,
        enabled = !busy,
        hint = stringResource(R.string.edit_profile_pronouns_hint),
        capitalization = KeyboardCapitalization.None,
    )
    LimitedField(
        value = bio,
        onValueChange = { bio = it },
        labelRes = R.string.edit_profile_bio,
        max = ProfileRepository.MAX_BIO_LENGTH,
        enabled = !busy,
        singleLine = false,
        capitalization = KeyboardCapitalization.Sentences,
    )

    Button(
        onClick = { onSave(displayName, pronouns, bio) },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) { LoadingButtonContent(busy, stringResource(R.string.edit_profile_save)) }
}

/** A text field with a "12/40" counter that turns red past [max]. */
@Composable
private fun LimitedField(
    value: String,
    onValueChange: (String) -> Unit,
    labelRes: Int,
    max: Int,
    enabled: Boolean,
    hint: String? = null,
    singleLine: Boolean = true,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Words,
) {
    val tooLong = value.trim().length > max
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(labelRes)) },
        placeholder = hint?.let { { Text(it) } },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        maxLines = if (singleLine) 1 else 6,
        enabled = enabled,
        isError = tooLong,
        keyboardOptions = KeyboardOptions(capitalization = capitalization),
        supportingText = { Text(stringResource(R.string.edit_profile_count, value.trim().length, max)) },
        modifier = Modifier.fillMaxWidth()
    )
}
