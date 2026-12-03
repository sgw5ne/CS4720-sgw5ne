package edu.virginia.cs4720.sgw5ne.finalproject.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.DayOfWeek
import java.time.temporal.WeekFields
import java.util.Locale

/** Light or dark colors: follow the phone, or always one or the other. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** The first day of the week on calendars: the region's usual one, Sunday, or Monday. */
enum class WeekStart {
    LOCALE, SUNDAY, MONDAY;

    fun firstDay(locale: Locale = Locale.getDefault()): DayOfWeek = when (this) {
        LOCALE -> WeekFields.of(locale).firstDayOfWeek
        SUNDAY -> DayOfWeek.SUNDAY
        MONDAY -> DayOfWeek.MONDAY
    }
}

/** Which events Home lists: everything coming up in your groups, or only what you're going to. */
enum class HomeEvents { ALL, GOING }

/** This device's app settings. Defaults: follow the phone's theme and region, show all events. */
data class UserSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val weekStart: WeekStart = WeekStart.LOCALE,
    val homeEvents: HomeEvents = HomeEvents.ALL,
)

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * App settings, stored on this device with Jetpack DataStore (Preferences). They belong to the
 * device, not the account: they stay the same when someone else signs in.
 */
class SettingsRepository(context: Context) {
    private val dataStore = context.applicationContext.settingsDataStore

    /** The settings, live; a value that can't be read falls back to its default. */
    val settings: Flow<UserSettings> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            UserSettings(
                theme = prefs[THEME].toEnum(ThemeMode.SYSTEM),
                weekStart = prefs[WEEK_START].toEnum(WeekStart.LOCALE),
                homeEvents = prefs[HOME_EVENTS].toEnum(HomeEvents.ALL),
            )
        }

    suspend fun setTheme(value: ThemeMode) = put(THEME, value)
    suspend fun setWeekStart(value: WeekStart) = put(WEEK_START, value)
    suspend fun setHomeEvents(value: HomeEvents) = put(HOME_EVENTS, value)

    /** Back to the defaults. */
    suspend fun reset() {
        dataStore.edit { it.clear() }
    }

    private suspend fun put(key: Preferences.Key<String>, value: Enum<*>) {
        dataStore.edit { it[key] = value.name }
    }

    private companion object {
        val THEME = stringPreferencesKey("theme")
        val WEEK_START = stringPreferencesKey("week_start")
        val HOME_EVENTS = stringPreferencesKey("home_events")

        inline fun <reified T : Enum<T>> String?.toEnum(default: T): T =
            enumValues<T>().firstOrNull { it.name == this } ?: default
    }
}
