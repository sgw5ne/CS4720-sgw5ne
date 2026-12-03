package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.AvailabilityBlock
import edu.virginia.cs4720.sgw5ne.finalproject.data.AvailabilityLevel
import edu.virginia.cs4720.sgw5ne.finalproject.data.AvailabilityRepository
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/**
 * My availability: mark times busy (can't do anything), flexible (rather not) or available
 * (count me in, even over calendar events), once or every week. Groups see only the level.
 */
@Composable
fun AvailabilityScreen(
    uiState: AvailabilityUiState,
    onBackClick: () -> Unit,
    onNewBlockClick: () -> Unit,
    onBlockClick: (AvailabilityBlock) -> Unit,
    onSave: (
        id: String, level: AvailabilityLevel, dateUtcMillis: Long, startMinute: Int, endMinute: Int,
        repeatWeekly: Boolean, note: String
    ) -> Unit,
    onDelete: (AvailabilityBlock) -> Unit,
    onDismissEditor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewBlockClick,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) }, // label says it
                text = { Text(stringResource(R.string.availability_new)) },
                modifier = Modifier.fabLabel(stringResource(R.string.availability_new))
            )
        },
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
            item(key = "header") {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 16.dp)) {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                    Text(
                        text = stringResource(R.string.availability_title),
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                }
            }
            item(key = "explainer") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(
                        text = stringResource(R.string.availability_explainer),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AvailabilityLegend()
                }
            }

            when {
                uiState.isLoading -> item(key = "loading") {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(32.dp)) {
                        CircularProgressIndicator()
                    }
                }
                uiState.loadErrorRes != null -> item(key = "error") {
                    Text(
                        text = stringResource(uiState.loadErrorRes),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(8.dp)
                    )
                }
                uiState.weekly.isEmpty() && uiState.upcoming.isEmpty() -> item(key = "empty") {
                    Text(
                        text = stringResource(R.string.availability_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp)
                    )
                }
                else -> {
                    if (uiState.weekly.isNotEmpty()) {
                        item(key = "weekly-header") { ListHeader(R.string.availability_weekly) }
                        items(uiState.weekly, key = { it.id }) { BlockRow(it, onClick = { onBlockClick(it) }) }
                    }
                    if (uiState.upcoming.isNotEmpty()) {
                        item(key = "once-header") { ListHeader(R.string.availability_one_time) }
                        items(uiState.upcoming, key = { it.id }) { BlockRow(it, onClick = { onBlockClick(it) }) }
                    }
                }
            }
        }
    }

    uiState.editing?.let { editing ->
        // A fresh editor per block, so its fields start from that block.
        key(editing.id, editing.startMillis) {
            BlockEditor(
                block = editing,
                isSaving = uiState.isSaving,
                errorRes = uiState.editErrorRes,
                onSave = onSave,
                onDelete = { onDelete(editing) },
                onDismiss = onDismissEditor
            )
        }
    }
}

@Composable
private fun ListHeader(textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, start = 8.dp).semantics { heading() }
    )
}

@Composable
private fun BlockRow(block: AvailabilityBlock, onClick: () -> Unit) {
    val levelLabel = stringResource(block.level.labelRes())
    ListItem(
        leadingContent = { LevelSwatch(block.level, size = 24.dp) },
        headlineContent = { Text(if (block.note.isBlank()) levelLabel else "$levelLabel · ${block.note}") },
        supportingContent = { Text(describeWhen(block)) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.availability_edit), onClick = onClick)
    )
}

/** "Every Tuesday, 9:00 – 10:30 AM" or "Tue, Dec 8, 9:00 – 10:30 AM". */
@Composable
private fun describeWhen(block: AvailabilityBlock): String {
    val zone = ZoneId.systemDefault()
    val start = Instant.ofEpochMilli(block.startMillis).atZone(zone)
    val end = Instant.ofEpochMilli(block.endMillis).atZone(zone)
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    val times = stringResource(R.string.profile_time_range, start.format(time), end.format(time))
    return if (block.repeatWeekly) {
        stringResource(R.string.availability_every, start.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()), times)
    } else {
        stringResource(
            R.string.availability_on,
            start.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())),
            times
        )
    }
}

private enum class BlockPicker { NONE, DATE, START, END }

@Composable
private fun BlockEditor(
    block: AvailabilityBlock,
    isSaving: Boolean,
    errorRes: Int?,
    onSave: (String, AvailabilityLevel, Long, Int, Int, Boolean, String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val start = remember { Instant.ofEpochMilli(block.startMillis).atZone(zone) }
    val end = remember { Instant.ofEpochMilli(block.endMillis).atZone(zone) }

    var level by rememberSaveable { mutableStateOf(block.level) }
    var dateUtcMillis by rememberSaveable {
        mutableStateOf(start.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    }
    var startMinute by rememberSaveable { mutableStateOf(start.hour * 60 + start.minute) }
    var endMinute by rememberSaveable { mutableStateOf(end.hour * 60 + end.minute) }
    var repeatWeekly by rememberSaveable { mutableStateOf(block.repeatWeekly) }
    var note by rememberSaveable { mutableStateOf(block.note) }
    var openPicker by rememberSaveable { mutableStateOf(BlockPicker.NONE) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    val timeFormat = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    fun formatMinute(minute: Int) = LocalTime.of(minute / 60, minute % 60).format(timeFormat)
    val isNew = block.id.isBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isNew) R.string.availability_new else R.string.availability_edit)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                // Level: radio rows with a swatch and what it means.
                Column(modifier = Modifier.selectableGroup()) {
                    AvailabilityLevel.entries.forEach { option ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = level == option,
                                    enabled = !isSaving,
                                    role = Role.RadioButton,
                                    onClick = { level = option }
                                )
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(selected = level == option, onClick = null, enabled = !isSaving)
                            LevelSwatch(option, modifier = Modifier.padding(horizontal = 8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(option.labelRes()), style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    stringResource(option.descriptionRes()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                PickerField(
                    label = stringResource(if (repeatWeekly) R.string.availability_starting else R.string.add_event_field_date),
                    value = Instant.ofEpochMilli(dateUtcMillis).atZone(ZoneOffset.UTC).toLocalDate()
                        .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                    icon = Icons.Filled.DateRange,
                    enabled = !isSaving,
                    onClick = { openPicker = BlockPicker.DATE },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PickerField(
                        label = stringResource(R.string.add_event_field_start),
                        value = formatMinute(startMinute),
                        enabled = !isSaving,
                        onClick = { openPicker = BlockPicker.START },
                        modifier = Modifier.weight(1f)
                    )
                    PickerField(
                        label = stringResource(R.string.add_event_field_end),
                        value = formatMinute(endMinute),
                        enabled = !isSaving,
                        onClick = { openPicker = BlockPicker.END },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = repeatWeekly,
                            enabled = !isSaving,
                            role = Role.Switch,
                            onClick = { repeatWeekly = !repeatWeekly }
                        )
                ) {
                    Text(stringResource(R.string.availability_repeat_weekly), modifier = Modifier.weight(1f))
                    Switch(checked = repeatWeekly, onCheckedChange = null, enabled = !isSaving)
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.availability_note)) },
                    supportingText = { Text(stringResource(R.string.availability_note_private)) },
                    singleLine = true,
                    enabled = !isSaving,
                    isError = note.trim().length > AvailabilityRepository.MAX_NOTE_LENGTH,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorRes != null) {
                    Text(stringResource(errorRes), color = MaterialTheme.colorScheme.error)
                }

                if (!isNew) {
                    TextButton(onClick = { confirmDelete = true }, enabled = !isSaving) {
                        Text(stringResource(R.string.availability_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(block.id, level, dateUtcMillis, startMinute, endMinute, repeatWeekly, note) },
                enabled = !isSaving
            ) { Text(stringResource(R.string.categories_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) { Text(stringResource(R.string.action_cancel)) }
        }
    )

    when (openPicker) {
        BlockPicker.DATE -> EventDatePickerDialog(
            initialUtcMillis = dateUtcMillis,
            onConfirm = { dateUtcMillis = it; openPicker = BlockPicker.NONE },
            onDismiss = { openPicker = BlockPicker.NONE }
        )
        BlockPicker.START -> EventTimePickerDialog(
            title = stringResource(R.string.add_event_field_start),
            initialMinute = startMinute,
            onConfirm = { minute ->
                // Keep the same length when the start moves, as long as it fits in the day.
                val length = endMinute - startMinute
                startMinute = minute
                if (length > 0 && minute + length < 24 * 60) endMinute = minute + length
                openPicker = BlockPicker.NONE
            },
            onDismiss = { openPicker = BlockPicker.NONE }
        )
        BlockPicker.END -> EventTimePickerDialog(
            title = stringResource(R.string.add_event_field_end),
            initialMinute = endMinute,
            onConfirm = { endMinute = it; openPicker = BlockPicker.NONE },
            onDismiss = { openPicker = BlockPicker.NONE }
        )
        BlockPicker.NONE -> Unit
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            text = { Text(stringResource(R.string.availability_delete_body)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text(stringResource(R.string.availability_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}
