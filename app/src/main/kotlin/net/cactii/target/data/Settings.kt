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

/** When the screen is kept on while a game is being played. */
enum class KeepScreen(val prefValue: String, val label: String) {
    NEVER("never", "Never"),
    ALWAYS("always", "Always"),
    TWO_MINUTES("2min", "For 2 minutes after a touch");

    companion object {
        /** How long [TWO_MINUTES] keeps the screen on after the last touch. */
        const val IDLE_MS = 2 * 60_000L
    }
}

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val spelling: Spelling = Spelling.BRITISH,
    /** False until the player has picked a spelling (the old "2" value). */
    val spellingChosen: Boolean = false,
    val keepScreen: KeepScreen = KeepScreen.TWO_MINUTES,
    /** Show a clock counting up on untimed games. */
    val showElapsed: Boolean = false,
    /** Add the time to shared results. */
    val shareTime: Boolean = false,
    /** Offer the SMH Target Time puzzle (downloaded from smh.com.au). Opt-in. */
    val smhEnabled: Boolean = false,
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
    /** The first-time tour of the lobby has been shown (or skipped). */
    val lobbyTourSeen: Boolean = false,
    /** The "change it in Options" hint for a word in the other spelling has been shown (since the spelling was last changed). */
    val spellingHintShown: Boolean = false,
)

/**
 * The app's settings, kept in the same SharedPreferences keys as 1.x so
 * existing choices carry over on upgrade.
 */
class SettingsStore(context: Context) {
    /**
     * Whether this phone already has SMH games, from before the puzzle was
     * opt-in: the SMH setting then starts on, so it doesn't vanish on update.
     */
    private val hasSmhGames: Boolean =
        java.io.File(context.filesDir, "daily").list()?.any { !it.endsWith(".tmp") } == true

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
            keepScreen = readKeepScreen(),
            showElapsed = prefs.getBoolean("show_elapsed", false),
            shareTime = prefs.getBoolean("share_time", false),
            smhEnabled = prefs.getBoolean("smh_enabled", hasSmhGames),
            sounds = prefs.getBoolean("sounds", true),
            haptics = prefs.getBoolean("haptics", true),
            lengthHints = prefs.getBoolean("length_hints", true),
            gridOnRight = prefs.getBoolean("grid_right", false),
            showIncorrectWords = prefs.getBoolean("show_incorrect", true),
            timedGame = prefs.getBoolean("timed_game", true),
            tourSeen = prefs.getBoolean("tour_seen", false),
            lobbyTourSeen = prefs.getBoolean("lobby_tour_seen", false),
            spellingHintShown = prefs.getBoolean("spelling_hint_shown", false),
        )
    }

    /**
     * "keep_screen" once chosen. Before that, the 1.x on/off "wakelock" pref if
     * the player set it (on = Always, off = Never), else 2 minutes.
     */
    private fun readKeepScreen(): KeepScreen {
        prefs.getString("keep_screen", null)?.let { v -> KeepScreen.entries.firstOrNull { it.prefValue == v }?.let { return it } }
        if (prefs.contains("wakelock")) return if (prefs.getBoolean("wakelock", true)) KeepScreen.ALWAYS else KeepScreen.NEVER
        return KeepScreen.TWO_MINUTES
    }

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _settings.value = read()
    }

    // A new spelling brings the "change it in Options" hint back once.
    fun setSpelling(spelling: Spelling) = edit { putString("dictpref", spelling.prefValue).remove("spelling_hint_shown") }

    fun setSpellingHintShown() = edit { putBoolean("spelling_hint_shown", true) }
    fun setTheme(theme: ThemeMode) = edit { putString("theme", theme.prefValue) }
    // "wakelock" is kept up to date too, for older versions.
    fun setKeepScreen(mode: KeepScreen) = edit {
        putString("keep_screen", mode.prefValue)
        putBoolean("wakelock", mode != KeepScreen.NEVER)
    }
    fun setShowElapsed(on: Boolean) = edit { putBoolean("show_elapsed", on) }
    fun setShareTime(on: Boolean) = edit { putBoolean("share_time", on) }
    fun setSmhEnabled(on: Boolean) = edit { putBoolean("smh_enabled", on) }
    fun setSounds(on: Boolean) = edit { putBoolean("sounds", on) }
    fun setHaptics(on: Boolean) = edit { putBoolean("haptics", on) }
    fun setLengthHints(on: Boolean) = edit { putBoolean("length_hints", on) }
    fun setGridOnRight(on: Boolean) = edit { putBoolean("grid_right", on) }
    fun setShowIncorrectWords(on: Boolean) = edit { putBoolean("show_incorrect", on) }
    fun setTimedGame(on: Boolean) = edit { putBoolean("timed_game", on) }
    fun setTourSeen(seen: Boolean) = edit { putBoolean("tour_seen", seen) }
    fun setLobbyTourSeen(seen: Boolean) = edit { putBoolean("lobby_tour_seen", seen) }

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

    /** Shields already mentioned, as "kind:date" (see GameViewModel.refreshStreaks). */
    var shieldNotices: Set<String>
        get() = prefs.getStringSet("shield_notices", emptySet()).orEmpty()
        // Only the last few matter.
        set(value) = prefs.edit().putStringSet("shield_notices", value.sorted().takeLast(6).toSet()).apply()

    /** Version code last run, used to show the changelog once after an update. */
    var lastVersionSeen: Int
        get() = prefs.getInt("currentversion", -1)
        set(value) = prefs.edit().putInt("currentversion", value).apply()
}
