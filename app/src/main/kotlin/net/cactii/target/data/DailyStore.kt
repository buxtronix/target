package net.cactii.target.data

import java.io.File
import net.cactii.target.game.GameState
import net.cactii.target.game.SaveFormat

/**
 * Keeps each newspaper puzzle and the player's progress on it, one file per
 * day ("daily/2026-11-08"), so a day can be resumed and needn't be downloaded again.
 */
class DailyStore(filesDir: File) {
    private val dir = File(filesDir, "daily")

    fun load(date: String): GameState? {
        val file = File(dir, date)
        return if (file.exists()) runCatching { SaveFormat.decode(file.readText()) }.getOrNull() else null
    }

    fun save(state: GameState) {
        val date = state.puzzle.date ?: return
        dir.mkdirs()
        val temp = File(dir, "$date.tmp")
        temp.writeText(SaveFormat.encode(state))
        if (!temp.renameTo(File(dir, date))) {
            File(dir, date).delete()
            temp.renameTo(File(dir, date))
        }
    }

    /** Deletes days that are no longer offered. */
    fun keepOnly(dates: Collection<String>) {
        dir.listFiles()?.filter { it.name !in dates }?.forEach(File::delete)
    }
}
