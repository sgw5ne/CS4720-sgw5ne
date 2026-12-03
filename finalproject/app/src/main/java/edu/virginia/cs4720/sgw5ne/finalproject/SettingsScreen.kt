package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import edu.virginia.cs4720.sgw5ne.finalproject.data.HomeEvents
import edu.virginia.cs4720.sgw5ne.finalproject.data.ThemeMode
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserSettings
import edu.virginia.cs4720.sgw5ne.finalproject.data.WeekStart
import java.time.format.TextStyle
import java.util.Locale

/** App settings (theme, first day of the week, what Home lists), saved on the device with DataStore. */
@Composable
fun SettingsScreen(
    settings: UserSettings,
    onBackClick: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onWeekStartChange: (WeekStart) -> Unit,
    onHomeEventsChange: (HomeEvents) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)
        ) {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
            Text(
                stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(start = 8.dp).semantics { heading() }
            )
        }
        Text(
            stringResource(R.string.settings_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
        )

        ChoiceSection(
            titleRes = R.string.settings_theme,
            options = ThemeMode.entries,
            selected = settings.theme,
            label = {
                stringResource(
                    when (it) {
                        ThemeMode.SYSTEM -> R.string.settings_theme_system
                        ThemeMode.LIGHT -> R.string.settings_theme_light
                        ThemeMode.DARK -> R.string.settings_theme_dark
                    }
                )
            },
            onSelect = onThemeChange
        )
        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
        ChoiceSection(
            titleRes = R.string.settings_week_start,
            options = WeekStart.entries,
            selected = settings.weekStart,
            label = {
                when (it) {
                    WeekStart.LOCALE -> stringResource(
                        R.string.settings_week_start_locale,
                        WeekStart.LOCALE.firstDay().getDisplayName(TextStyle.FULL, Locale.getDefault())
                    )
                    WeekStart.SUNDAY -> stringResource(R.string.settings_week_start_sunday)
                    WeekStart.MONDAY -> stringResource(R.string.settings_week_start_monday)
                }
            },
            onSelect = onWeekStartChange
        )
        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
        ChoiceSection(
            titleRes = R.string.settings_home_events,
            options = HomeEvents.entries,
            selected = settings.homeEvents,
            label = {
                stringResource(
                    when (it) {
                        HomeEvents.ALL -> R.string.settings_home_events_all
                        HomeEvents.GOING -> R.string.settings_home_events_going
                    }
                )
            },
            onSelect = onHomeEventsChange
        )

        OutlinedButton(
            onClick = onReset,
            enabled = settings != UserSettings(),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp).heightIn(min = 48.dp)
        ) { Text(stringResource(R.string.settings_reset)) }
    }
}

/** A heading and a group of radio buttons; the whole row is tappable. */
@Composable
private fun <T> ChoiceSection(
    @StringRes titleRes: Int,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(0.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
    ) {
        Text(
            stringResource(titleRes),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() }
        )
        Column(modifier = Modifier.selectableGroup()) {
            options.forEach { option ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(selected = option == selected, role = Role.RadioButton, onClick = { onSelect(option) })
                        .padding(horizontal = 12.dp)
                ) {
                    RadioButton(selected = option == selected, onClick = null)
                    Text(label(option), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
    }
}
