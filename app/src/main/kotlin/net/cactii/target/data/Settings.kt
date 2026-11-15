package net.cactii.target.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import net.cactii.target.game.Spelling

enum class ThemeMode(val prefValue: String, val label: String) {
    /** Newspaper when the phone is in light mode, Dark when it's in dark mode. */
    SYSTEM("system", "System default"),
    // "light" was the paper look before the clean light theme existed, so it stays Newspaper.
    NEWSPAPER("light", "Newspaper"),
    LIGHT("clean", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromPref(value: String?) = entries.firstOrNull { it.prefValue == value } ?: SYSTEM
    }
}

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val spelling: Spelling = Spelling.BRITISH,
    /** False until the player has picked a spelling (the old "2" value). */
    val spellingChosen: Boolean = false,
    val keepScreenOn: Boolean = true,
    val sounds: Boolean = true,
    /** Vibrate on taps, submissions and goals. */
    val haptics: Boolean = true,
    /** Show how many words of each length there are, and how many are found. */
    val lengthHints: Boolean = true,
    /** In landscape, put the grid on the right instead of the left. */
    val gridOnRight: Boolean = false,
    /** Whether words not in the word list stay in the player's list (struck through). */
    val showIncorrectWords: Boolean = true,
    val timedGame: Boolean = true,
    /** The first-time tour of the game screen has been shown (or skipped). */
    val tourSeen: Boolean = false,
)

/**
 * The app's settings, kept in the same SharedPreferences keys as 1.x so
 * existing choices carry over on upgrade.
 */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(context.packageName + "_preferences", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private fun read(): Settings {
        val dict = prefs.getString("dictpref", "2")
        return Settings(
            theme = ThemeMode.fromPref(prefs.getString("theme", null)),
            spelling = Spelling.fromPref(dict),
            spellingChosen = dict != "2",
            keepScreenOn = prefs.getBoolean("wakelock", true),
            sounds = prefs.getBoolean("sounds", true),
            haptics = prefs.getBoolean("haptics", true),
            lengthHints = prefs.getBoolean("length_hints", true),
            gridOnRight = prefs.getBoolean("grid_right", false),
            showIncorrectWords = prefs.getBoolean("show_incorrect", true),
            timedGame = prefs.getBoolean("timed_game", true),
            tourSeen = prefs.getBoolean("tour_seen", false),
        )
    }

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _settings.value = read()
    }

    fun setSpelling(spelling: Spelling) = edit { putString("dictpref", spelling.prefValue) }
    fun setTheme(theme: ThemeMode) = edit { putString("theme", theme.prefValue) }
    fun setKeepScreenOn(on: Boolean) = edit { putBoolean("wakelock", on) }
    fun setSounds(on: Boolean) = edit { putBoolean("sounds", on) }
    fun setHaptics(on: Boolean) = edit { putBoolean("haptics", on) }
    fun setLengthHints(on: Boolean) = edit { putBoolean("length_hints", on) }
    fun setGridOnRight(on: Boolean) = edit { putBoolean("grid_right", on) }
    fun setShowIncorrectWords(on: Boolean) = edit { putBoolean("show_incorrect", on) }
    fun setTimedGame(on: Boolean) = edit { putBoolean("timed_game", on) }
    fun setTourSeen(seen: Boolean) = edit { putBoolean("tour_seen", seen) }

    /**
     * Where the player last was: [SCREEN_GAME] or [SCREEN_LOBBY]. The app opens
     * on the game if it was left from an unfinished game. Missing means the
     * game, so players updating from earlier versions start where they used to.
     */
    var lastScreen: String
        get() = prefs.getString("last_screen", SCREEN_GAME) ?: SCREEN_GAME
        set(value) {
            if (value != lastScreen) prefs.edit().putString("last_screen", value).apply()
        }

    companion object {
        const val SCREEN_GAME = "game"
        const val SCREEN_LOBBY = "lobby"
    }

    /** Version code last run, used to show the changelog once after an update. */
    var lastVersionSeen: Int
        get() = prefs.getInt("currentversion", -1)
        set(value) = prefs.edit().putInt("currentversion", value).apply()
}
