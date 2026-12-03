package edu.virginia.cs4720.sgw5ne.finalproject

import android.app.Application
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import edu.virginia.cs4720.sgw5ne.finalproject.data.HomeEvents
import edu.virginia.cs4720.sgw5ne.finalproject.data.SettingsRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.ThemeMode
import edu.virginia.cs4720.sgw5ne.finalproject.data.UserSettings
import edu.virginia.cs4720.sgw5ne.finalproject.data.WeekStart
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The app's settings for screens that read them (the theme, calendars). Provided by MainActivity. */
val LocalUserSettings = staticCompositionLocalOf { UserSettings() }

/** Reads and changes the settings saved in DataStore. */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SettingsRepository(application)

    /** null until DataStore has been read the first time (a few milliseconds at launch). */
    val settings: StateFlow<UserSettings?> =
        repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setTheme(value: ThemeMode) = launch { repository.setTheme(value) }
    fun setWeekStart(value: WeekStart) = launch { repository.setWeekStart(value) }
    fun setHomeEvents(value: HomeEvents) = launch { repository.setHomeEvents(value) }
    fun reset() = launch { repository.reset() }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
