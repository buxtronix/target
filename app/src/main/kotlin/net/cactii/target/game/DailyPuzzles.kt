package net.cactii.target.game

import java.security.MessageDigest
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * The word counts the built-in daily puzzles come in. Unlike [Difficulty]
 * these don't overlap, so each pool word belongs to one band. Must match
 * BANDS in tools/wordlist/build_daily_pool.py.
 */
enum class DailyBand(val key: String, val label: String, val range: IntRange) {
    EASY("easy", "10–30", 10..30),
    MEDIUM("medium", "31–75", 31..75),
    HARD("hard", "76+", 76..250);

    companion object {
        fun fromKey(key: String) = entries.firstOrNull { it.key == key }
    }
}

/**
 * One built-in daily puzzle: puzzle [number] (1 on [DailyPuzzles.EPOCH]) in
 * [band]. Saved games record it as [source], e.g. "daily:medium:72".
 */
data class DailyId(val number: Int, val band: DailyBand) {
    val source: String get() = "$PREFIX${band.key}:$number"

    /** The file name its progress is kept under, e.g. "72-medium". */
    val key: String get() = "$number-${band.key}"

    /** e.g. "Daily #72 · 31–75". */
    val title: String get() = "Daily #$number · ${band.label}"

    companion object {
        private const val PREFIX = "daily:"

        fun parse(source: String?): DailyId? {
            if (source == null || !source.startsWith(PREFIX)) return null
            val parts = source.removePrefix(PREFIX).split(':')
            if (parts.size != 2) return null
            val band = DailyBand.fromKey(parts[0]) ?: return null
            val number = parts[1].toIntOrNull()?.takeIf { it >= 1 } ?: return null
            return DailyId(number, band)
        }
    }
}

/** A daily puzzle's nine-letter word, its centre letter's index in the word, and the grid. */
data class DailyPick(val word: String, val centreIndex: Int, val letters: String) {
    val centre: Char get() = word[centreIndex]
}

/** Reads the frozen word pools from res/raw (daily_v1_easy and so on), each line WORD:centreIndex. */
class DailyPools(private val files: WordFiles) {
    private val cache = HashMap<String, List<Pair<String, Int>>>()

    fun pool(version: Int, band: DailyBand): List<Pair<String, Int>> = synchronized(cache) {
        cache.getOrPut("$version-${band.key}") {
            files.open("daily_v${version}_${band.key}").bufferedReader().useLines { lines ->
                lines.map(String::trim).filter(String::isNotEmpty).map { line ->
                    line.substringBefore(':') to line.substringAfter(':').toInt()
                }.toList()
            }
        }
    }
}

/**
 * The built-in daily puzzles: three a day, one per [DailyBand], the same for
 * every player without a server.
 *
 * Each band's pool is shuffled once per pass through it ("cycle"), and day N
 * of the cycle takes entry N, so nothing repeats until the pool runs out.
 * The shuffle uses [SplitMix64] seeded from SHA-256 of a fixed string, never
 * kotlin.random or java.util.Random, whose output may change between
 * versions. **Nothing here may change once released**, or players on
 * different versions would get different puzzles; pin new behaviour to a new
 * pool version starting on a later day.
 */
object DailyPuzzles {
    /** Daily #1. Days before it have no puzzle. */
    const val EPOCH = "2026-11-01"

    /** A pool version and the first puzzle number that uses it. Append only. */
    private data class PoolVersion(val version: Int, val firstNumber: Int)

    private val VERSIONS = listOf(PoolVersion(version = 1, firstNumber = 1))

    private val EPOCH_DAY = epochDay(EPOCH)

    /** Today's date (yyyy-MM-dd) where the player is; a new puzzle starts at local midnight. */
    fun today(nowMillis: Long = System.currentTimeMillis(), zone: TimeZone = TimeZone.getDefault()): String {
        val c = Calendar.getInstance(zone, Locale.ROOT).apply { timeInMillis = nowMillis }
        return "%04d-%02d-%02d".format(
            Locale.ROOT, c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
        )
    }

    /** The puzzle number for a date: 1 on [EPOCH], counted in calendar days. Zero or less before it. */
    fun number(date: String): Int = (epochDay(date) - EPOCH_DAY + 1).toInt()

    /** The date of puzzle [number]. */
    fun date(number: Int): String = civil(EPOCH_DAY + number - 1)

    /** The word and grid for [id]. */
    fun pick(id: DailyId, pools: DailyPools): DailyPick {
        require(id.number >= 1) { "No daily puzzle before #1" }
        val v = VERSIONS.last { it.firstNumber <= id.number }
        val pool = pools.pool(v.version, id.band)
        val day = id.number - v.firstNumber
        val cycle = day / pool.size
        val order = pool.indices.toMutableList()
        shuffle(order, SplitMix64(seed("target-daily:v${v.version}:${id.band.key}:cycle:$cycle")))
        val (word, centreIndex) = pool[order[day % pool.size]]

        val outer = word.filterIndexed { i, _ -> i != centreIndex }.toMutableList()
        shuffle(outer, SplitMix64(seed("target-daily:v${v.version}:${id.band.key}:day:${id.number}")))
        val letters = (outer.take(4) + word[centreIndex] + outer.drop(4)).joinToString("")
        return DailyPick(word, centreIndex, letters)
    }

    /** The puzzle for [id], with answers from [dictionary] (the player's own spelling). */
    fun puzzle(id: DailyId, pools: DailyPools, dictionary: Dictionary): Puzzle {
        val pick = pick(id, pools)
        return Puzzle(pick.word, pick.letters, dictionary.answersFor(pick.word, pick.centre), source = id.source)
    }

    /**
     * A line to share a result, e.g. "Target Daily #72 (31–75): 41/57 ★ Very good",
     * or null if [state] isn't a daily puzzle.
     */
    fun shareText(state: GameState): String? {
        val id = DailyId.parse(state.puzzle.source) ?: return null
        val score = "${state.correctCount}/${state.puzzle.answers.size}"
        val rating = state.rating?.let { " ★ ${it.label}" } ?: ""
        val nine = if (state.puzzle.word in state.playerWords) " · found the nine-letter word" else ""
        return "Target Daily #${id.number} (${id.band.label}): $score$rating$nine"
    }

    /** Fisher–Yates, from the last element down, j = [SplitMix64.nextInt] (i + 1). */
    private fun <T> shuffle(list: MutableList<T>, rng: SplitMix64) {
        for (i in list.size - 1 downTo 1) {
            val j = rng.nextInt(i + 1)
            val t = list[i]
            list[i] = list[j]
            list[j] = t
        }
    }

    /** The first eight bytes of SHA-256 of [text] (UTF-8), big-endian. */
    internal fun seed(text: String): Long {
        val hash = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        var seed = 0L
        for (i in 0 until 8) seed = (seed shl 8) or (hash[i].toLong() and 0xFF)
        return seed
    }

    // Calendar-day arithmetic without java.time (minSdk 24) or time zones:
    // Howard Hinnant's days_from_civil and civil_from_days.

    internal fun epochDay(date: String): Long {
        val parts = date.split('-')
        require(parts.size == 3) { "Not a yyyy-MM-dd date: $date" }
        val y0 = parts[0].toLong()
        val m = parts[1].toLong()
        val d = parts[2].toLong()
        val y = if (m <= 2) y0 - 1 else y0
        val era = Math.floorDiv(y, 400L)
        val yoe = y - era * 400
        val doy = (153 * (if (m > 2) m - 3 else m + 9) + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    internal fun civil(epochDay: Long): String {
        val z = epochDay + 719468
        val era = Math.floorDiv(z, 146097L)
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = if (mp < 10) mp + 3 else mp - 9
        val y = yoe + era * 400 + (if (m <= 2) 1 else 0)
        return "%04d-%02d-%02d".format(Locale.ROOT, y, m, d)
    }
}

/**
 * SplitMix64 (Steele, Lea and Flood, 2014), written out so its output can
 * never change under us.
 */
class SplitMix64(private var state: Long) {
    fun nextLong(): Long {
        state += GOLDEN_GAMMA
        var z = state
        z = (z xor (z ushr 30)) * MIX_1
        z = (z xor (z ushr 27)) * MIX_2
        return z xor (z ushr 31)
    }

    /** A number in 0 until [bound]: the top 63 bits modulo [bound] (the bias is negligible for small bounds). */
    fun nextInt(bound: Int): Int {
        require(bound > 0)
        return ((nextLong() ushr 1) % bound).toInt()
    }

    private companion object {
        val GOLDEN_GAMMA = 0x9E3779B97F4A7C15uL.toLong()
        val MIX_1 = 0xBF58476D1CE4E5B9uL.toLong()
        val MIX_2 = 0x94D049BB133111EBuL.toLong()
    }
}
