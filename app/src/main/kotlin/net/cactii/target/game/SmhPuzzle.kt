package net.cactii.target.game

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Reads the Sydney Morning Herald's daily "Target Time" puzzle from its web page.
 *
 * The page embeds its data as `window.INITIAL_STATE = JSON.parse("…")`; the
 * puzzle is at `targetTime.targets[] { date, game { letters, targets, solution } }`,
 * where letters are in grid order with the centre letter at index 4, and the
 * solution lists every accepted word including the nine-letter one(s).
 */
object SmhPuzzle {
    const val SOURCE_NAME = "SMH Target Time"
    private const val STATE_PREFIX = "window.INITIAL_STATE = JSON.parse("

    fun url(date: String) = "https://www.smh.com.au/puzzles/target-time/$date"

    /** Parses the puzzle for [date] from the page's HTML, or returns null if it isn't there or doesn't make sense. */
    fun parse(html: String, date: String): Puzzle? {
        val state = try {
            JSONObject(embeddedState(html) ?: return null)
        } catch (e: JSONException) {
            return null
        }
        val entries = state.optJSONObject("targetTime")?.optJSONArray("targets") ?: return null
        for (i in 0 until entries.length()) {
            val entry = entries.optJSONObject(i) ?: continue
            if (entry.optString("date") != date) continue
            return toPuzzle(entry.optJSONObject("game") ?: return null, date)
        }
        return null
    }

    /** Extracts and unescapes the string literal passed to JSON.parse. */
    private fun embeddedState(html: String): String? {
        val start = html.indexOf(STATE_PREFIX)
        if (start < 0) return null
        var i = start + STATE_PREFIX.length
        if (html.getOrNull(i) != '"') return null
        // Find the closing quote, skipping escaped characters.
        var end = i + 1
        while (end < html.length) {
            when (html[end]) {
                '\\' -> end += 2
                '"' -> break
                else -> end++
            }
        }
        if (end >= html.length) return null
        // A JS string literal like this one is also a valid JSON string.
        return try {
            JSONArray("[" + html.substring(i, end + 1) + "]").getString(0)
        } catch (e: JSONException) {
            null
        }
    }

    private fun toPuzzle(game: JSONObject, date: String): Puzzle? {
        val letters = game.optString("letters").uppercase(Locale.ROOT)
        if (letters.length != 9 || !letters.all { it in 'A'..'Z' }) return null
        val centre = letters[4]

        val solution = game.optJSONArray("solution") ?: return null
        val words = (0 until solution.length())
            .map { solution.optString(it).trim().uppercase(Locale.ROOT) }
            .filter(String::isNotEmpty)
            .distinct()
        // Every word must fit the grid, or something about the page has changed.
        if (words.isEmpty() || !words.all { it.length >= MIN_WORD_LENGTH && canMake(it, letters, centre) }) return null
        val nineLetter = words.firstOrNull { it.length == 9 } ?: return null

        val targetsJson = game.optJSONArray("targets")
        val targets = (0 until (targetsJson?.length() ?: 0)).mapNotNull { i ->
            val t = targetsJson!!.optJSONObject(i) ?: return@mapNotNull null
            val label = t.optString("label").trim()
            val value = t.optInt("value", -1)
            if (label.isEmpty() || value < 0) null else Target(label, value)
        }.sortedBy { it.words }

        return Puzzle(
            word = nineLetter,
            letters = letters,
            validWords = words - nineLetter,
            customTargets = targets.ifEmpty { null },
            date = date,
        )
    }
}

/** Dates for the daily puzzle, as yyyy-MM-dd strings in Sydney time. */
object PuzzleDates {
    private val SYDNEY: TimeZone = TimeZone.getTimeZone("Australia/Sydney")
    private val UTC: TimeZone = TimeZone.getTimeZone("UTC")

    /** How many days of puzzles are offered: the latest and the six before it. */
    const val DAYS = 7

    /** Today's date in Sydney, which is the latest puzzle SMH has published for everyone. */
    fun latest(nowMillis: Long = System.currentTimeMillis()): String =
        format(nowMillis, SYDNEY)

    /** [latest] followed by the days before it, newest first. */
    fun recent(latest: String, days: Int = DAYS): List<String> {
        val cal = Calendar.getInstance(UTC).apply { time = parser().parse(latest)!! }
        return (0 until days).map { offset ->
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_MONTH, -offset)
            format(c.timeInMillis, UTC)
        }
    }

    /** The date [days] after [date] (before, if negative), counted as calendar days. */
    fun addDays(date: String, days: Int): String {
        val c = Calendar.getInstance(UTC).apply { time = parser().parse(date)!! }
        c.add(Calendar.DAY_OF_MONTH, days)
        return format(c.timeInMillis, UTC)
    }

    /** e.g. "Sunday 8 November". */
    fun label(date: String, locale: Locale = Locale.getDefault()): String =
        SimpleDateFormat("EEEE d MMMM", locale).apply { timeZone = UTC }.format(parser().parse(date)!!)

    private fun parser() = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = UTC; isLenient = false }

    private fun format(millis: Long, zone: TimeZone) =
        SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = zone }.format(millis)
}
