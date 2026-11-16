package net.cactii.target.data

import java.io.File
import java.io.IOException
import net.cactii.target.game.GameState
import net.cactii.target.game.SaveFormat

/**
 * A game kept for the lobby's "Your games" list: an unfinished random game
 * kept automatically, or a locked game kept until deleted.
 */
data class KeptGame(val key: String, val state: GameState, val lastPlayed: Long) {
    val locked: Boolean get() = SaveStore.isLocked(key)
}

/**
 * Stores the current game and the games kept for later, all in the 1.x format:
 *
 * - `savedgame`: the current game, as in 1.x.
 * - `savedgame_0`, `savedgame_1`, ...: locked games. 1.x called these saved
 *   games, so games saved by earlier versions become locked games.
 * - `recent/<n>`: unlocked random games. The [MAX_RECENT] most recently played
 *   unfinished ones are kept (a file's modified time is when it was last played).
 * - `savedgame.home`: the key of the file the current game belongs to, so each
 *   save updates it too. Empty for daily and newspaper puzzles, which keep
 *   their own per-day copies.
 *
 * Keys are file paths relative to the store's directory, e.g. "recent/17" or
 * "savedgame_2".
 */
class SaveStore(private val dir: File, private val clock: () -> Long = System::currentTimeMillis) {
    private val current = File(dir, "savedgame")
    private val homeFile = File(dir, "savedgame.home")
    private val recentDir = File(dir, RECENT_DIR)

    private var homeCache: String? = null
    private var homeLoaded = false

    /** The key of the kept file the current game belongs to, or null. */
    @get:Synchronized
    val home: String?
        get() {
            if (!homeLoaded) {
                homeCache = homeFile.takeIf { it.exists() }?.readText()?.trim()?.ifEmpty { null }
                homeLoaded = true
            }
            return homeCache
        }

    @Synchronized
    private fun setHome(key: String?) {
        homeCache = key
        homeLoaded = true
        try {
            if (key == null) homeFile.delete() else homeFile.writeText(key)
        } catch (e: IOException) {
            warn("Could not save ${homeFile.name}", e)
        }
    }

    /**
     * Loads the current game. A random game with no kept file of its own (from
     * an earlier version, or played on one after a downgrade) gets one.
     */
    @Synchronized
    fun loadCurrent(): GameState? {
        val game = read(current)
        if (game == null) {
            if (home != null) setHome(null)
            return null
        }
        val homeGame = home?.let { read(file(it)) }
        if (homeGame != null && samePuzzle(homeGame, game)) return game
        setHome(if (game.puzzle.isRandom) newRecent(game) else null)
        return game
    }

    /** Saves the current game, and its kept file if it has one. */
    @Synchronized
    fun saveCurrent(state: GameState) {
        write(current, state)
        home?.let { write(file(it), state) }
    }

    /** When the current game was last saved (0 if there's none). */
    fun currentModified(): Long = current.lastModified()

    fun clearCurrent() {
        current.delete()
        setHome(null)
    }

    /**
     * Makes [state] the current game. [key] is its kept file, or null for a
     * daily or newspaper puzzle. The previous game's file is dropped if it was
     * a finished, unlocked random game. Returns the games dropped to keep to
     * [MAX_RECENT].
     */
    @Synchronized
    fun switchTo(state: GameState, key: String?): List<KeptGame> {
        retireCurrent(except = key)
        setHome(key)
        saveCurrent(state)
        return trim()
    }

    /** Starts a new random game, keeping it as a recent game. See [switchTo]. */
    @Synchronized
    fun startRandom(state: GameState): List<KeptGame> = switchTo(state, newRecent(state))

    /** Makes the kept game [key] the current game, or returns null if it can't be read. */
    @Synchronized
    fun open(key: String): Pair<GameState, List<KeptGame>>? {
        val state = read(file(key)) ?: return null
        return state to switchTo(state, key)
    }

    /** Kept games, besides the current one: unfinished first, then finished; most recently played first. */
    @Synchronized
    fun kept(): List<KeptGame> = (recentFiles() + lockedFiles())
        .filter { key(it) != home }
        .mapNotNull { f -> read(f)?.let { KeptGame(key(f), it, f.lastModified()) } }
        .sortedWith(compareBy<KeptGame> { it.state.finished }.thenByDescending { it.lastPlayed })

    /** Locks a recent game so it's kept until deleted. Returns its new key. */
    @Synchronized
    fun lock(key: String): String {
        if (isLocked(key)) return key
        val index = generateSequence(0) { it + 1 }.first { !File(dir, "savedgame_$it").exists() }
        return move(key, "savedgame_$index")
    }

    /**
     * Unlocks a locked random game, making it the most recently played recent
     * game. Returns its new key (null if it isn't a random game, which can't be
     * unlocked) and any games dropped to keep to [MAX_RECENT].
     */
    @Synchronized
    fun unlock(key: String): Pair<String, List<KeptGame>>? {
        if (!isLocked(key)) return key to emptyList()
        val state = read(file(key)) ?: return null
        if (!state.puzzle.isRandom) return null
        recentDir.mkdirs()
        val newKey = move(key, key(newRecentFile()))
        if (newKey != key) file(newKey).setLastModified(clock())
        return newKey to trim()
    }

    /** Deletes a kept game other than the current one, returning its contents so it can be put back. */
    @Synchronized
    fun delete(key: String): String? {
        if (key == home) return null
        val f = file(key)
        val text = try { f.readText() } catch (e: IOException) { null }
        f.delete()
        return text
    }

    /** Puts back a game removed by [delete]. */
    @Synchronized
    fun undoDelete(key: String, text: String) {
        file(key).parentFile?.mkdirs()
        writeText(file(key), text)
    }

    private fun move(from: String, to: String): String {
        val source = file(from)
        val target = file(to)
        target.parentFile?.mkdirs()
        if (!source.renameTo(target)) return from
        if (home == from) setHome(to)
        return to
    }

    /** Drops the old current game's file if it was a finished, unlocked random game. */
    private fun retireCurrent(except: String?) {
        val key = home ?: return
        if (key == except || isLocked(key)) return
        val game = read(file(key))
        if (game == null || game.finished) file(key).delete()
    }

    /** Keeps the [MAX_RECENT] most recently played unfinished recent games, counting the current one. */
    private fun trim(): List<KeptGame> {
        val currentKey = home
        val others = recentFiles().filter { key(it) != currentKey }
            .mapNotNull { f -> read(f)?.let { KeptGame(key(f), it, f.lastModified()) } }
        others.filter { it.state.finished }.forEach { file(it.key).delete() }
        val room = MAX_RECENT - if (currentKey != null && !isLocked(currentKey)) 1 else 0
        val dropped = others.filter { !it.state.finished }.sortedByDescending { it.lastPlayed }.drop(room)
        dropped.forEach { file(it.key).delete() }
        return dropped
    }

    private fun newRecent(state: GameState): String {
        val f = newRecentFile()
        write(f, state)
        return key(f)
    }

    private fun newRecentFile(): File {
        recentDir.mkdirs()
        var n = clock()
        while (File(recentDir, n.toString()).exists()) n++
        return File(recentDir, n.toString())
    }

    private fun recentFiles(): List<File> =
        (recentDir.listFiles { f -> f.isFile && !f.name.endsWith(".tmp") } ?: emptyArray()).toList()

    private fun lockedFiles(): List<File> =
        (dir.listFiles { f -> f.isFile && f.name.startsWith("savedgame_") && !f.name.endsWith(".tmp") } ?: emptyArray()).toList()

    private fun file(key: String) = File(dir, key)

    private fun key(f: File): String = f.relativeTo(dir).invariantSeparatorsPath

    private fun read(file: File): GameState? = try {
        if (file.exists()) SaveFormat.decode(file.readText()) else null
    } catch (e: IOException) {
        warn("Could not read ${file.name}", e)
        null
    }

    // Synchronized: the view model saves on a background queue, but its final
    // save when the app closes runs on the main thread. Both write the same
    // temporary file, so they must not overlap; the final save waits its turn.
    @Synchronized
    private fun write(file: File, state: GameState) = writeText(file, SaveFormat.encode(state))

    @Synchronized
    private fun writeText(file: File, text: String) {
        try {
            // Write then rename, so a crash mid-save can't corrupt the game.
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.writeText(text)
            if (!temp.renameTo(file)) {
                file.delete()
                temp.renameTo(file)
            }
            file.setLastModified(clock())
        } catch (e: IOException) {
            warn("Could not save ${file.name}", e)
        }
    }

    private fun warn(message: String, e: Exception) {
        // android.util.Log isn't available in JVM tests.
        runCatching { android.util.Log.w("Target", message, e) }
    }

    companion object {
        /** Unfinished, unlocked random games kept, counting the current one. */
        const val MAX_RECENT = 5
        private const val RECENT_DIR = "recent"

        fun isLocked(key: String) = key.startsWith("savedgame_")

        /** Whether two saves are of the same puzzle (the grid may have been shuffled). */
        fun samePuzzle(a: GameState, b: GameState) =
            a.puzzle.word == b.puzzle.word &&
                a.puzzle.letters.toList().sorted() == b.puzzle.letters.toList().sorted() &&
                a.puzzle.centre == b.puzzle.centre &&
                a.puzzle.date == b.puzzle.date &&
                a.puzzle.source == b.puzzle.source
    }
}
