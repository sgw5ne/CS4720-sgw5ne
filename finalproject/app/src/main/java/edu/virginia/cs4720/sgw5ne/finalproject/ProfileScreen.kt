package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.Event
import edu.virginia.cs4720.sgw5ne.finalproject.ui.theme.FinalprojectTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Profile: "@username" with a Settings menu, a friends count (opens the friends list),
 * then today's events from your calendar. Tapping the calendar card opens the full calendar.
 */
@Composable
fun ProfileScreen(
    uiState: ProfileUiState,
    onAddEventClick: () -> Unit,
    onLogOutClick: () -> Unit,
    onEventClick: (Event) -> Unit,
    onFriendsClick: () -> Unit,
    onCalendarClick: () -> Unit,
    modifier: Modifier = Modifier,
    onChangeUsernameClick: () -> Unit = {},
    onSaveUsername: (String) -> Unit = {},
    onDismissUsername: () -> Unit = {},
    onEditProfileClick: () -> Unit = {},
    onAppSettingsClick: () -> Unit = {},
    onDeleteAccountClick: () -> Unit = {},
    onConfirmDeleteAccount: (password: String) -> Unit = {},
    /** Google accounts confirm by picking their Google account again instead of a password. */
    onConfirmDeleteWithGoogle: () -> Unit = {},
    onDismissDeleteAccount: () -> Unit = {},
) {
    val username = uiState.username

    if (uiState.isConfirmingDelete) {
        DeleteAccountDialog(
            uiState,
            onConfirm = { if (uiState.usesGoogle) onConfirmDeleteWithGoogle() else onConfirmDeleteAccount(it) },
            onDismiss = onDismissDeleteAccount
        )
    }

    if (uiState.isEditingUsername) {
        var draft by rememberSaveable { mutableStateOf(username.orEmpty()) }
        AlertDialog(
            onDismissRequest = onDismissUsername,
            title = { Text(stringResource(R.string.profile_change_username)) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text(stringResource(R.string.profile_username_field)) },
                    prefix = { Text("@") },
                    singleLine = true,
                    enabled = !uiState.isSavingUsername,
                    isError = uiState.usernameErrorRes != null,
                    supportingText = {
                        Text(stringResource(uiState.usernameErrorRes ?: R.string.profile_username_rules))
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = { onSaveUsername(draft) }, enabled = !uiState.isSavingUsername) {
                    LoadingButtonContent(uiState.isSavingUsername, stringResource(R.string.categories_save))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissUsername, enabled = !uiState.isSavingUsername) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    Scaffold(
        modifier = modifier,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddEventClick,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) }, // label says it
                text = { Text(stringResource(R.string.profile_add_event)) },
                modifier = Modifier.fabLabel(stringResource(R.string.profile_add_event)),
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary
            )
        },
        // The outer app Scaffold already handles system bar insets.
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                // Extra bottom padding so the calendar card can scroll clear of the FAB.
                .padding(bottom = 96.dp)
        ) {
            // Header row: settings menu on the right; your picture, names and bio below it.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 16.dp, top = 16.dp)
            ) {
                Spacer(Modifier.weight(1f))
                var menuOpen by rememberSaveable { mutableStateOf(false) }
                Box {
                    FilledTonalIconButton(onClick = { menuOpen = true }) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.profile_settings)
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.edit_profile_title)) },
                            onClick = {
                                menuOpen = false
                                onEditProfileClick()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.profile_change_username)) },
                            onClick = {
                                menuOpen = false
                                onChangeUsernameClick()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.settings_title)) },
                            onClick = {
                                menuOpen = false
                                onAppSettingsClick()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.profile_log_out)) },
                            onClick = {
                                menuOpen = false
                                onLogOutClick()
                            }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = {
                                Text(stringResource(R.string.profile_delete_account), color = MaterialTheme.colorScheme.error)
                            },
                            onClick = {
                                menuOpen = false
                                onDeleteAccountClick()
                            }
                        )
                    }
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                val profile = uiState.profile
                if (profile != null) UserAvatar(profile.uid, profile.username, size = 96, live = true)
                else InitialsAvatar(username.orEmpty(), size = 96)
                if (username.isNullOrBlank()) {
                    Text(
                        stringResource(R.string.tab_profile),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() }
                    )
                } else {
                    ProfileNames(profile = uiState.profile, username = username)
                }
                OutlinedButton(onClick = onEditProfileClick, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.edit_profile_title))
                }
            }

            FriendsCountCard(
                count = uiState.friendCount,
                onClick = onFriendsClick,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            TodayCalendarCard(
                uiState = uiState,
                onEventClick = onEventClick,
                onOpenCalendar = onCalendarClick,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

/**
 * Asks for your password, or for Google accounts has you pick the account again (Firebase needs
 * a recent sign-in to delete an account), and spells out what goes. If you own groups with other members, lists them instead of deleting.
 */
@Composable
private fun DeleteAccountDialog(
    uiState: ProfileUiState,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by rememberSaveable { mutableStateOf("") }
    val busy = uiState.isDeletingAccount
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.profile_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.profile_delete_body))
                if (uiState.deleteBlockedBy.isNotEmpty()) {
                    Text(
                        stringResource(R.string.profile_delete_owns_groups, uiState.deleteBlockedBy.joinToString(", ")),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (uiState.usesGoogle) {
                    Text(stringResource(R.string.profile_delete_google))
                    uiState.deleteErrorRes?.let {
                        Text(stringResource(it), color = MaterialTheme.colorScheme.error)
                    }
                } else OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.profile_delete_password)) },
                    singleLine = true,
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = uiState.deleteErrorRes != null,
                    supportingText = uiState.deleteErrorRes?.let { { Text(stringResource(it)) } },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(password) }, enabled = !busy) {
                if (busy) LoadingButtonContent(true, stringResource(R.string.profile_delete_account))
                else Text(stringResource(R.string.profile_delete_account), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

/** "12 friends ›". Opens the friends list. */
@Composable
private fun FriendsCountCard(count: Int?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(
                text = if (count == null) stringResource(R.string.profile_friends)
                else pluralStringResource(R.plurals.profile_friend_count, count, count),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null, // the card's text says where it goes
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * The calendar's collapsed form: today's date and today's events. Tapping the card (or
 * "Open calendar") expands it into the full calendar page; tapping an event opens it.
 */
@Composable
private fun TodayCalendarCard(
    uiState: ProfileUiState,
    onEventClick: (Event) -> Unit,
    onOpenCalendar: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onOpenCalendar,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.DateRange,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.profile_my_calendar),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = stringResource(
                            R.string.profile_today,
                            LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null, // the card's action is "Open calendar", below
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(12.dp))

            when {
                uiState.isLoading -> Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                ) { CircularProgressIndicator() }
                uiState.loadErrorRes != null -> Text(
                    text = stringResource(uiState.loadErrorRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                uiState.todayEvents.isEmpty() -> Text(
                    text = stringResource(R.string.profile_nothing_today),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                else -> Column(verticalArrangement = CalendarRowSpacing) {
                    uiState.todayEvents.forEach { event ->
                        CalendarEventRow(event = event, onClick = { onEventClick(event) })
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.profile_open_calendar),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.End).padding(top = 4.dp)
            )
        }
    }
}

// Sample data is for previews only; the real app loads events from Firestore.
private val previewToday = listOf(
    Event("1", "Dentist", "", "Elm St. Dental", "Tuesday, Oct 26", "9:00 AM", "10:00 AM",
        isPersonal = true, categoryName = "Health", colorIndex = 2),
    Event("4", "Mobile Apps", "Mobile Apps", "Campus Library, Room 2", "Tuesday, Oct 26", "3:30 PM", "4:45 PM"),
)

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun ProfileScreenPreview() {
    FinalprojectTheme {
        Scaffold(
            bottomBar = { AppBottomBar(currentTab = TopLevelTab.PROFILE, onTabSelected = {}) }
        ) { padding ->
            ProfileScreen(
                uiState = ProfileUiState(
                    username = "lcgwilliam", friendCount = 12, todayEvents = previewToday, isLoading = false
                ),
                onAddEventClick = {},
                onLogOutClick = {},
                onEventClick = {},
                onFriendsClick = {},
                onCalendarClick = {},
                modifier = Modifier.padding(padding)
            )
        }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ProfileScreenEmptyDarkPreview() {
    FinalprojectTheme(darkTheme = true) {
        Scaffold(
            bottomBar = { AppBottomBar(currentTab = TopLevelTab.PROFILE, onTabSelected = {}) }
        ) { padding ->
            ProfileScreen(
                uiState = ProfileUiState(friendCount = 0, isLoading = false),
                onAddEventClick = {},
                onLogOutClick = {},
                onEventClick = {},
                onFriendsClick = {},
                onCalendarClick = {},
                modifier = Modifier.padding(padding)
            )
        }
    }
}
