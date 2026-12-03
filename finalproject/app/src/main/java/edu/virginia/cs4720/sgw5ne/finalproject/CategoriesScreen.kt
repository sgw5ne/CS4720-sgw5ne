package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.Category
import edu.virginia.cs4720.sgw5ne.finalproject.data.CategoryRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.Group
import edu.virginia.cs4720.sgw5ne.finalproject.ui.theme.FinalprojectTheme

/**
 * Categories: your calendar categories, each with its color and who can see its events
 * (only you, your friends, and/or chosen groups). Tap one to edit it; "New category" adds one.
 */
@Composable
fun CategoriesScreen(
    uiState: CategoriesUiState,
    onBackClick: () -> Unit,
    onNewCategoryClick: () -> Unit,
    onCategoryClick: (Category) -> Unit,
    onSave: (Category) -> Unit,
    onDelete: (Category) -> Unit,
    onDismissEditor: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewCategoryClick,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) }, // label says it
                text = { Text(stringResource(R.string.categories_new)) },
                modifier = Modifier.fabLabel(stringResource(R.string.categories_new)),
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary
            )
        },
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 24.dp, top = 16.dp)
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
                Text(
                    text = stringResource(R.string.calendar_categories),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() }
                )
            }
            Text(
                text = stringResource(R.string.categories_explainer),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )

            when {
                uiState.isLoading -> Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    CircularProgressIndicator()
                }
                uiState.categories.isEmpty() -> Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize().padding(32.dp)
                ) {
                    Text(
                        text = stringResource(uiState.loadErrorRes ?: R.string.categories_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (uiState.loadErrorRes != null) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(uiState.categories, key = { it.id }) { category ->
                        CategoryCard(
                            category = category,
                            sharingText = sharingSummary(category, uiState.groups),
                            onClick = { onCategoryClick(category) }
                        )
                    }
                }
            }
        }
    }

    val editing = uiState.editing
    if (editing != null) {
        // Keyed by id so opening a different category starts from its values.
        key(editing.id) {
            CategoryEditor(
                initial = editing,
                groups = uiState.groups,
                isSaving = uiState.isSaving,
                errorRes = uiState.editErrorRes,
                onSave = onSave,
                onDelete = onDelete,
                onDismiss = onDismissEditor
            )
        }
    }
}

@Composable
private fun CategoryCard(category: Category, sharingText: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
            ColorDot(CategoryColors.of(category.colorIndex), size = 16)
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = sharingText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** "Only you", "Friends", "Friends · Fun Group 1, Mobile Apps", ... */
@Composable
private fun sharingSummary(category: Category, groups: List<Group>): String {
    if (category.isPrivate) return stringResource(R.string.categories_only_you)
    val parts = mutableListOf<String>()
    if (category.shareWithFriends) parts += stringResource(R.string.categories_friends)
    val groupNames = category.sharedGroupIds.mapNotNull { id -> groups.firstOrNull { it.id == id }?.name }
    if (groupNames.isNotEmpty()) parts += groupNames.joinToString(", ")
    return parts.joinToString(" · ").ifEmpty { stringResource(R.string.categories_only_you) }
}

/** New / edit category: name, color, and who sees its events. Delete is offered when editing. */
@Composable
private fun CategoryEditor(
    initial: Category,
    groups: List<Group>,
    isSaving: Boolean,
    @StringRes errorRes: Int?,
    onSave: (Category) -> Unit,
    onDelete: (Category) -> Unit,
    onDismiss: () -> Unit
) {
    val isNew = initial.id.isBlank()
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var colorIndex by rememberSaveable { mutableStateOf(initial.colorIndex) }
    var shareWithFriends by rememberSaveable { mutableStateOf(initial.shareWithFriends) }
    var sharedGroupIds by rememberSaveable { mutableStateOf(initial.sharedGroupIds) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val enabled = !isSaving

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.categories_delete_title, initial.name)) },
            text = { Text(stringResource(R.string.categories_delete_body)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete(initial) }) {
                    Text(stringResource(R.string.categories_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isNew) R.string.categories_new else R.string.categories_edit)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.categories_field_name)) },
                    singleLine = true,
                    enabled = enabled,
                    isError = name.trim().length > CategoryRepository.MAX_NAME_LENGTH,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth()
                )

                SubHeading(R.string.categories_color)
                ColorPicker(selected = colorIndex, enabled = enabled, onSelect = { colorIndex = it })

                SubHeading(R.string.categories_who_sees)
                ToggleRow(
                    title = stringResource(R.string.categories_share_friends),
                    checked = shareWithFriends,
                    enabled = enabled,
                    isSwitch = true,
                    onChange = { shareWithFriends = it }
                )
                if (groups.isEmpty()) {
                    Text(
                        text = stringResource(R.string.categories_no_groups),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = stringResource(R.string.categories_share_groups),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    groups.forEach { group ->
                        ToggleRow(
                            title = group.name,
                            checked = group.id in sharedGroupIds,
                            enabled = enabled,
                            isSwitch = false,
                            onChange = { checked ->
                                sharedGroupIds = if (checked) sharedGroupIds + group.id else sharedGroupIds - group.id
                            }
                        )
                    }
                }
                if (!shareWithFriends && sharedGroupIds.isEmpty()) {
                    Text(
                        text = stringResource(R.string.categories_private_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (errorRes != null) {
                    Text(
                        text = stringResource(errorRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }

                if (!isNew) {
                    TextButton(onClick = { confirmDelete = true }, enabled = enabled) {
                        Text(stringResource(R.string.categories_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        initial.copy(
                            name = name,
                            colorIndex = colorIndex,
                            shareWithFriends = shareWithFriends,
                            // Drop groups you've since left.
                            sharedGroupIds = sharedGroupIds.filter { id -> groups.any { it.id == id } },
                        )
                    )
                },
                enabled = enabled
            ) {
                LoadingButtonContent(isSaving, stringResource(R.string.categories_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = enabled) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
private fun SubHeading(@StringRes textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.semantics { heading() }
    )
}

/** Swatches; the selected one has a check mark and a ring. Each swatch is named for TalkBack. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorPicker(selected: Int, enabled: Boolean, onSelect: (Int) -> Unit) {
    val names = listOf(
        R.string.color_blue, R.string.color_green, R.string.color_red, R.string.color_orange,
        R.string.color_purple, R.string.color_teal, R.string.color_pink, R.string.color_brown,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CategoryColors.all.forEachIndexed { index, color ->
            val isSelected = index == selected
            val name = stringResource(names[index])
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .border(
                        width = 2.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                        shape = CircleShape
                    )
                    .padding(4.dp)
                    .selectable(selected = isSelected, enabled = enabled, role = Role.RadioButton) { onSelect(index) }
                    .semantics { contentDescription = name }
            ) {
                ColorDot(color, size = 32)
                if (isSelected) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White)
            }
        }
    }
}

/** A full-width row that toggles a switch or checkbox: large touch target, one announcement. */
@Composable
private fun ToggleRow(title: String, checked: Boolean, enabled: Boolean, isSwitch: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = if (isSwitch) Role.Switch else Role.Checkbox,
                onValueChange = onChange
            )
    ) {
        if (!isSwitch) {
            Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (isSwitch) Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun CategoriesScreenPreview() {
    val groups = listOf(Group("g1", "Fun Group 1", 4), Group("g2", "Mobile Apps", 20))
    FinalprojectTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            CategoriesScreen(
                uiState = CategoriesUiState(
                    categories = listOf(
                        Category("1", "Fitness", 1, shareWithFriends = true),
                        Category("2", "School", 0, sharedGroupIds = listOf("g2")),
                        Category("3", "Health", 2),
                    ),
                    groups = groups,
                    isLoading = false,
                ),
                onBackClick = {},
                onNewCategoryClick = {},
                onCategoryClick = {},
                onSave = {},
                onDelete = {},
                onDismissEditor = {}
            )
        }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CategoryEditorDarkPreview() {
    val groups = listOf(Group("g1", "Fun Group 1", 4), Group("g2", "Mobile Apps", 20))
    FinalprojectTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            CategoriesScreen(
                uiState = CategoriesUiState(
                    groups = groups,
                    isLoading = false,
                    editing = Category("1", "Fitness", 1, shareWithFriends = true, sharedGroupIds = listOf("g1")),
                ),
                onBackClick = {},
                onNewCategoryClick = {},
                onCategoryClick = {},
                onSave = {},
                onDelete = {},
                onDismissEditor = {}
            )
        }
    }
}
