package net.cactii.target.data

import java.io.File
import java.io.IOException
import net.cactii.target.game.DailyPuzzles
import net.cactii.target.game.GameRecord
import net.cactii.target.game.GameState
import net.cactii.target.game.Stats

/**
 * Keeps a record of each game played, for stats and streaks, in `files/stats`
 * (see [Stats.encode]). Save files aren't touched.
 *
 * [today] and [dateOf] give the player's local date, now and at a time.
 */
class StatsStore(
    dir: File,
    private val today: () -> String = { DailyPuzzles.today() },
    private val dateOf: (Long) -> String = { DailyPuzzles.today(it) },
) {
    private val file = File(dir, "stats")
    private var cache: MutableMap<String, GameRecord>? = null

    /** False until records have been kept, so the first run can start them from saved games. */
    @Synchronized
    fun exists(): Boolean = file.exists()

    @Synchronized
    fun all(): List<GameRecord> = records().values.toList()

    /** Records [game]'s progress, with its active time if it's being counted. Returns its record. */
    @Synchronized
    fun update(game: GameState, elapsedMs: Long? = null): GameRecord? {
        val records = records()
        val key = Stats.key(game.puzzle)
        val previous = records[key]
        val next = Stats.record(previous, game, today(), elapsedMs) ?: return null
        if (next == previous) return next
        records[key] = next
        write()
        return next
    }

    /** The record for [key] (see [Stats.key]), if there is one. */
    @Synchronized
    fun get(key: String): GameRecord? = records()[key]

    /** The game with record [key] (see [Stats.key]) is being restarted: only the first attempt counts. */
    @Synchronized
    fun restarted(key: String) {
        val records = records()
        val record = records[key]?.takeUnless { it.frozen } ?: return
        records[key] = Stats.freeze(record)
        write()
    }

    /**
     * Starts the records from games saved before stats were kept, each with
     * when it was last saved. Does nothing once records exist.
     */
    @Synchronized
    fun seed(games: List<Pair<GameState, Long>>) {
        if (file.exists()) return
        val records = mutableMapOf<String, GameRecord>()
        for ((game, modified) in games) {
            val record = Stats.seed(game, dateOf(modified)) ?: continue
            val old = records[record.key]
            if (old == null || record.found > old.found) records[record.key] = record
        }
        cache = records
        write()
    }

    private fun records(): MutableMap<String, GameRecord> = cache ?: run {
        val text = try {
            if (file.exists()) file.readText() else ""
        } catch (e: IOException) {
            ""
        }
        Stats.decode(text).associateBy { it.key }.toMutableMap().also { cache = it }
    }

    private fun write() {
        try {
            // Write then rename, so a crash mid-save can't lose the records.
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.writeText(Stats.encode(records().values))
            if (!temp.renameTo(file)) {
                file.delete()
                temp.renameTo(file)
            }
        } catch (e: IOException) {
            runCatching { android.util.Log.w("Target", "Could not save stats", e) }
        }
    }
}
