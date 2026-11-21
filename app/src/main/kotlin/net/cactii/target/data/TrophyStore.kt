package net.cactii.target.data

import java.io.File
import java.io.IOException
import net.cactii.target.game.Tier
import net.cactii.target.game.Trophy
import net.cactii.target.game.TrophyAward
import net.cactii.target.game.TrophyFormat

/**
 * Which tier each trophy has been awarded and seen, in `files/trophies` (see
 * [TrophyFormat]). The tiers themselves are worked out from the stats each
 * time; this only remembers what's been celebrated and looked at.
 */
class TrophyStore(dir: File) {
    private val file = File(dir, "trophies")
    private var cache: MutableMap<Trophy, TrophyAward>? = null

    @Synchronized
    fun all(): Map<Trophy, TrophyAward> = awards().toMap()

    /** Records [tier] for [trophy], reached on [date], if it's higher than before. */
    @Synchronized
    fun award(trophy: Trophy, tier: Tier, date: String) {
        val awards = awards()
        val next = TrophyFormat.raise(awards[trophy], trophy, tier, date)
        if (next == awards[trophy]) return
        awards[trophy] = next
        write()
    }

    /** The player has seen every tier awarded so far. */
    @Synchronized
    fun markSeen() {
        val awards = awards()
        if (awards.values.all { it.seen == it.tier }) return
        for ((t, a) in awards.toMap()) awards[t] = a.copy(seen = a.tier)
        write()
    }

    private fun awards(): MutableMap<Trophy, TrophyAward> = cache ?: run {
        val text = try {
            if (file.exists()) file.readText() else ""
        } catch (e: IOException) {
            ""
        }
        TrophyFormat.decode(text).associateBy { it.trophy }.toMutableMap().also { cache = it }
    }

    private fun write() {
        try {
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.writeText(TrophyFormat.encode(awards().values))
            if (!temp.renameTo(file)) {
                file.delete()
                temp.renameTo(file)
            }
        } catch (e: IOException) {
            runCatching { android.util.Log.w("Target", "Could not save trophies", e) }
        }
    }
}
