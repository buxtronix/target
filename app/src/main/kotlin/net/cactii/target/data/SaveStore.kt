package net.cactii.target.data

import android.util.Log
import java.io.File
import java.io.IOException
import net.cactii.target.game.GameState
import net.cactii.target.game.SaveFormat

/** A game saved for later, shown in the saved games list. */
data class SavedSlot(val file: File, val state: GameState, val savedAt: Long)

/**
 * Stores the game in progress ("savedgame") and any games saved for later
 * ("savedgame_0", "savedgame_1", ...), in the same files and format as 1.x.
 */
class SaveStore(private val dir: File) {
    private val current = File(dir, "savedgame")

    fun loadCurrent(): GameState? = read(current)

    fun saveCurrent(state: GameState) = write(current, state)

    fun clearCurrent() {
        current.delete()
    }

    fun slots(): List<SavedSlot> =
        (dir.listFiles { f -> f.name.startsWith("savedgame_") } ?: emptyArray())
            .mapNotNull { f -> read(f)?.let { SavedSlot(f, it, f.lastModified()) } }
            .sortedByDescending { it.savedAt }

    /** Saves [state] as a new slot. */
    fun saveSlot(state: GameState) {
        val index = generateSequence(0) { it + 1 }.first { !File(dir, "savedgame_$it").exists() }
        write(File(dir, "savedgame_$index"), state)
    }

    /** Loads a slot, removing it from the list (it becomes the current game). */
    fun takeSlot(slot: SavedSlot): GameState? = read(slot.file)?.also { slot.file.delete() }

    fun deleteSlot(slot: SavedSlot) {
        slot.file.delete()
    }

    private fun read(file: File): GameState? = try {
        if (file.exists()) SaveFormat.decode(file.readText()) else null
    } catch (e: IOException) {
        Log.w("Target", "Could not read ${file.name}", e)
        null
    }

    // Synchronized: the view model saves on a background queue, but its final
    // save when the app closes runs on the main thread. Both write the same
    // temporary file, so they must not overlap; the final save waits its turn.
    @Synchronized
    private fun write(file: File, state: GameState) {
        try {
            // Write then rename, so a crash mid-save can't corrupt the game.
            val temp = File(dir, file.name + ".tmp")
            temp.writeText(SaveFormat.encode(state))
            if (!temp.renameTo(file)) {
                file.delete()
                temp.renameTo(file)
            }
        } catch (e: IOException) {
            Log.w("Target", "Could not save ${file.name}", e)
        }
    }
}
