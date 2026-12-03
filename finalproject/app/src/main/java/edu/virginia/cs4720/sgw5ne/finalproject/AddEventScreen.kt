package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventRepository
import edu.virginia.cs4720.sgw5ne.finalproject.ui.theme.FinalprojectTheme
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Add event: title, optional location, date, start and end time, then Save.
 * Saves a personal event to the user's own schedule (shown on Profile).
 */
@Composable
fun AddEventScreen(
    uiState: AddEventUiState,
    onSaveClick: (
        title: String, location: String, groupId: String?, categoryId: String?,
        dateUtcMillis: Long?, startMinute: Int?, endMinute: Int?
    ) -> Unit,
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier,
    onGroupChange: (String?) -> Unit = {},
    onSeeAvailabilityClick: (groupId: String) -> Unit = {},
) {
    // Editing: wait for the event, so the form starts with its values.
    if (uiState.isLoadingEvent) {
        Box(contentAlignment = Alignment.Center, modifier = modifier.fillMaxSize()) { CircularProgressIndicator() }
        return
    }
    val initial = uiState.initial
    val isEditing = uiState.editingEventId != null

    // All saveable, so a half-filled form (and an open picker) survives rotation.
    var title by rememberSaveable { mutableStateOf(initial?.title.orEmpty()) }
    var location by rememberSaveable { mutableStateOf(initial?.location.orEmpty()) }
    // null = "Just me" (a personal event)
    var groupId by rememberSaveable { mutableStateOf(uiState.initialGroupId) }
    var groupMenuOpen by rememberSaveable { mutableStateOf(false) }
    // null = no category. Only used for personal events.
    var categoryId by rememberSaveable { mutableStateOf(initial?.categoryId) }
    var categoryMenuOpen by rememberSaveable { mutableStateOf(false) }
    var dateUtcMillis by rememberSaveable { mutableStateOf(initial?.dateUtcMillis) }
    var startMinute by rememberSaveable { mutableStateOf(initial?.startMinute) }
    var endMinute by rememberSaveable { mutableStateOf(initial?.endMinute) }
    var openPicker by rememberSaveable { mutableStateOf(Picker.NONE) }
    val enabled = !uiState.isSaving

    // Suggested times follow the chosen group.
    LaunchedEffect(groupId) { onGroupChange(groupId) }

    val timeFormat = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    fun formatMinute(minute: Int?) = minute?.let { LocalTime.of(it / 60, it % 60).format(timeFormat) }.orEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp)
        ) {
            Text(
                text = stringResource(if (isEditing) R.string.edit_event_title else R.string.profile_add_event),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(bottom = 8.dp).semantics { heading() }
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(stringResource(R.string.add_event_field_title)) },
                singleLine = true,
                enabled = enabled,
                isError = title.trim().length > EventRepository.MAX_TITLE_LENGTH,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text(stringResource(R.string.add_event_field_location)) },
                singleLine = true,
                enabled = enabled,
                isError = location.trim().length > EventRepository.MAX_LOCATION_LENGTH,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Who the event is for: just you, or one of your groups.
            Box {
                val selectedGroupName = uiState.groups.firstOrNull { it.id == groupId }?.name
                PickerField(
                    label = stringResource(R.string.add_event_field_group),
                    value = selectedGroupName ?: stringResource(R.string.add_event_just_me),
                    icon = if (isEditing) null else Icons.Filled.ArrowDropDown,
                    // An event stays in its group (or stays personal) once it's made.
                    enabled = enabled && !isEditing,
                    onClick = { groupMenuOpen = true },
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownMenu(expanded = groupMenuOpen, onDismissRequest = { groupMenuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.add_event_just_me)) },
                        onClick = { groupId = null; groupMenuOpen = false }
                    )
                    uiState.groups.forEach { group ->
                        DropdownMenuItem(
                            text = { Text(group.name) },
                            onClick = { groupId = group.id; groupMenuOpen = false }
                        )
                    }
                }
            }

            // Group events: times when most of the group is free, from everyone's published schedules.
            groupId?.let { id ->
                SuggestedTimes(
                    uiState = uiState,
                    dateUtcMillis = dateUtcMillis,
                    startMinute = startMinute,
                    endMinute = endMinute,
                    enabled = enabled,
                    onPick = { date, start, end ->
                        dateUtcMillis = date
                        startMinute = start
                        endMinute = end
                    },
                    onSeeAvailabilityClick = { onSeeAvailabilityClick(id) }
                )
            }

            // Personal events can go in one of your calendar categories, which decides who sees them.
            if (groupId == null) {
                Box {
                    val selected = uiState.categories.firstOrNull { it.id == categoryId }
                    PickerField(
                        label = stringResource(R.string.add_event_field_category),
                        value = selected?.name ?: stringResource(R.string.add_event_no_category),
                        icon = Icons.Filled.ArrowDropDown,
                        enabled = enabled,
                        onClick = { categoryMenuOpen = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(expanded = categoryMenuOpen, onDismissRequest = { categoryMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.add_event_no_category)) },
                            onClick = { categoryId = null; categoryMenuOpen = false }
                        )
                        uiState.categories.forEach { category ->
                            DropdownMenuItem(
                                text = { Text(category.name) },
                                leadingIcon = { ColorDot(CategoryColors.of(category.colorIndex), size = 12) },
                                onClick = { categoryId = category.id; categoryMenuOpen = false }
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(
                        if (uiState.categories.firstOrNull { it.id == categoryId }?.isPrivate == false)
                            R.string.add_event_category_shared_note
                        else R.string.add_event_category_private_note
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            PickerField(
                label = stringResource(R.string.add_event_field_date),
                value = dateUtcMillis?.let {
                    Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
                }.orEmpty(),
                icon = Icons.Filled.DateRange,
                enabled = enabled,
                onClick = { openPicker = Picker.DATE },
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PickerField(
                    label = stringResource(R.string.add_event_field_start),
                    value = formatMinute(startMinute),
                    enabled = enabled,
                    onClick = { openPicker = Picker.START },
                    modifier = Modifier.weight(1f)
                )
                PickerField(
                    label = stringResource(R.string.add_event_field_end),
                    value = formatMinute(endMinute),
                    enabled = enabled,
                    onClick = { openPicker = Picker.END },
                    modifier = Modifier.weight(1f)
                )
            }

            if (uiState.errorRes != null) {
                Text(
                    text = stringResource(uiState.errorRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }

            Spacer(Modifier.height(8.dp))

            Button(
                onClick = { onSaveClick(title, location, groupId, categoryId, dateUtcMillis, startMinute, endMinute) },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                LoadingButtonContent(
                    uiState.isSaving,
                    stringResource(if (isEditing) R.string.edit_event_save else R.string.add_event_save)
                )
            }

            TextButton(onClick = onCancelClick, enabled = enabled) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    }

    when (openPicker) {
        Picker.DATE -> EventDatePickerDialog(
            initialUtcMillis = dateUtcMillis,
            onConfirm = { dateUtcMillis = it; openPicker = Picker.NONE },
            onDismiss = { openPicker = Picker.NONE }
        )
        Picker.START -> EventTimePickerDialog(
            title = stringResource(R.string.add_event_field_start),
            initialMinute = startMinute,
            onConfirm = { minute ->
                startMinute = minute
                // Convenience: default the end time to an hour later if it isn't set yet.
                if (endMinute == null && minute + 60 < 24 * 60) endMinute = minute + 60
                openPicker = Picker.NONE
            },
            onDismiss = { openPicker = Picker.NONE }
        )
        Picker.END -> EventTimePickerDialog(
            title = stringResource(R.string.add_event_field_end),
            initialMinute = endMinute ?: startMinute,
            onConfirm = { endMinute = it; openPicker = Picker.NONE },
            onDismiss = { openPicker = Picker.NONE }
        )
        Picker.NONE -> Unit
    }
}

private enum class Picker { NONE, DATE, START, END }

/**
 * Looks like a text field but opens a picker when tapped. A transparent overlay takes
 * the tap so the keyboard never opens. For TalkBack (and UI tests) the overlay is the one
 * element: a button named by the label and current value, e.g. "Date, Dec 3, 2026"; the
 * read-only text field underneath is hidden from accessibility.
 */
@Composable
internal fun PickerField(
    label: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    Box(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = icon?.let { { Icon(it, contentDescription = null) } },
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics { }
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
                .semantics { contentDescription = if (value.isBlank()) label else "$label, $value" }
        )
    }
}

@Composable
internal fun EventDatePickerDialog(
    initialUtcMillis: Long?,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    // DatePicker works in UTC midnights; only today and later can be picked.
    val todayUtcMillis = remember {
        LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialUtcMillis ?: todayUtcMillis,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= todayUtcMillis
            override fun isSelectableYear(year: Int) = year >= LocalDate.now().year
        }
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let(onConfirm) },
                enabled = state.selectedDateMillis != null
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    ) {
        DatePicker(state = state)
    }
}

// TimePicker is still marked experimental in Material 3.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EventTimePickerDialog(
    title: String,
    initialMinute: Int?,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val state = rememberTimePickerState(
        initialHour = (initialMinute ?: (LocalTime.now().hour + 1).coerceAtMost(23) * 60) / 60,
        initialMinute = (initialMinute ?: 0) % 60,
        is24Hour = DateFormat.is24HourFormat(context) // match the phone's clock setting
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun AddEventScreenPreview() {
    FinalprojectTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            AddEventScreen(
                uiState = AddEventUiState(errorRes = R.string.add_event_error_end_before_start),
                onSaveClick = { _, _, _, _, _, _, _ -> },
                onCancelClick = {}
            )
        }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AddEventScreenDarkPreview() {
    FinalprojectTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            AddEventScreen(
                uiState = AddEventUiState(),
                onSaveClick = { _, _, _, _, _, _, _ -> },
                onCancelClick = {}
            )
        }
    }
}
