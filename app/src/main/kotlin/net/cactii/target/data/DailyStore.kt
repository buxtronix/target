package net.cactii.target.data

import java.io.File
import net.cactii.target.game.GameState
import net.cactii.target.game.SaveFormat

/**
 * Keeps each day's puzzle and the player's progress on it, one file per
 * puzzle in [dirName] under the app's files directory, so a day can be
 * resumed (and, for newspaper puzzles, needn't be downloaded again).
 *
 * Newspaper puzzles live in "daily/" keyed by date ("daily/2026-11-08");
 * built-in daily puzzles in "target_daily/" keyed by puzzle number
 * ("target_daily/72").
 */
class DailyStore(filesDir: File, dirName: String) {
    private val dir = File(filesDir, dirName)

    fun load(key: String): GameState? {
        val file = File(dir, key)
        return if (file.exists()) runCatching { SaveFormat.decode(file.readText()) }.getOrNull() else null
    }

    /** Synchronized for the same reason as SaveStore's writes. */
    @Synchronized
    fun save(key: String, state: GameState) {
        dir.mkdirs()
        val temp = File(dir, "$key.tmp")
        temp.writeText(SaveFormat.encode(state))
        if (!temp.renameTo(File(dir, key))) {
            File(dir, key).delete()
            temp.renameTo(File(dir, key))
        }
    }

    /** Every stored day's game, with when it was last saved. */
    fun all(): List<Pair<GameState, Long>> =
        (dir.listFiles { f -> f.isFile && !f.name.endsWith(".tmp") } ?: emptyArray()).mapNotNull { f ->
            load(f.name)?.let { it to f.lastModified() }
        }

    /** Deletes puzzles that are no longer offered. */
    fun keepOnly(keys: Collection<String>) = deleteIf { it !in keys }

    /** Deletes the files whose names match [stale]. */
    fun deleteIf(stale: (String) -> Boolean) {
        dir.listFiles()?.filter { stale(it.name) }?.forEach(File::delete)
    }
}
