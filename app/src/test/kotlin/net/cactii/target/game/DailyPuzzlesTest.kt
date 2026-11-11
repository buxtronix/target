package net.cactii.target.game

import java.io.File
import java.util.TimeZone
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs against the real pool and word files bundled with the app. */
class DailyPuzzlesTest {
    private val files = WordFiles { name -> File("src/main/res/raw/$name").inputStream() }
    private val pools = DailyPools(files)

    @Test fun splitMix64MatchesTheReferenceOutput() {
        // Reference values for seed 0 from the published algorithm.
        val rng = SplitMix64(0)
        assertEquals(0xE220A8397B1DCDAFuL.toLong(), rng.nextLong())
        assertEquals(0x6E789E6AA1B965F4uL.toLong(), rng.nextLong())
        assertEquals(0x06C45D188009454FuL.toLong(), rng.nextLong())
    }

    @Test fun seedIsTheStartOfSha256() {
        // SHA-256("abc") = ba7816bf8f01cfea...
        assertEquals(0xBA7816BF8F01CFEAuL.toLong(), DailyPuzzles.seed("abc"))
    }

    /**
     * Pinned puzzles. These must never change once released: every player on
     * every version has to get the same grid on the same day.
     */
    @Test fun pinnedPuzzlesNeverChange() {
        val expected = listOf(
            DailyId(1, DailyBand.EASY) to PINNED_1_EASY,
            DailyId(1, DailyBand.MEDIUM) to PINNED_1_MEDIUM,
            DailyId(1, DailyBand.HARD) to PINNED_1_HARD,
            DailyId(500, DailyBand.MEDIUM) to PINNED_500_MEDIUM,
            DailyId(5000, DailyBand.HARD) to PINNED_5000_HARD,
        )
        for ((id, pinned) in expected) {
            val pick = DailyPuzzles.pick(id, pools)
            assertEquals("${id.title}", pinned, "${pick.word}:${pick.centreIndex}:${pick.letters}")
        }
    }

    @Test fun samePuzzleEveryTime() {
        val id = DailyId(42, DailyBand.MEDIUM)
        assertEquals(DailyPuzzles.pick(id, pools), DailyPuzzles.pick(id, DailyPools(files)))
    }

    @Test fun gridHasTheWordsLettersWithTheCentreInTheMiddle() {
        for (n in 1..60) for (band in DailyBand.entries) {
            val pick = DailyPuzzles.pick(DailyId(n, band), pools)
            assertEquals(pick.word.toList().sorted(), pick.letters.toList().sorted())
            assertEquals(pick.centre, pick.letters[4])
        }
    }

    @Test fun aDaysThreePuzzlesAreDifferentWords() {
        val words = DailyBand.entries.map { band -> pools.pool(1, band).map { it.first }.toSet() }
        for (i in words.indices) for (j in i + 1 until words.size) {
            assertTrue("pools ${DailyBand.entries[i]} and ${DailyBand.entries[j]} overlap", words[i].intersect(words[j]).isEmpty())
        }
        for (n in 1..100) {
            assertEquals(3, DailyBand.entries.map { DailyPuzzles.pick(DailyId(n, it), pools).word }.toSet().size)
        }
    }

    @Test fun noRepeatsWithinACycle() {
        for (band in DailyBand.entries) {
            val size = pools.pool(1, band).size
            assertTrue("$band pool is big enough for years", size > 2_000)
            // The first cycle and the second each use every word once.
            for (cycle in 0..1) {
                val words = (1..size).map { DailyPuzzles.pick(DailyId(cycle * size + it, band), pools).word }
                assertEquals("$band cycle $cycle", size, words.toSet().size)
            }
        }
    }

    @Test fun poolEntriesFitTheirBandInBothSpellings() {
        val british = Dictionary(files, Spelling.BRITISH)
        val american = Dictionary(files, Spelling.AMERICAN)
        val common = Dictionary(files, Spelling.BRITISH).nineLetterWords.map { it.word }.toSet()
        val random = Random(7)
        for (band in DailyBand.entries) {
            val pool = pools.pool(1, band)
            assertEquals("$band pool is sorted", pool.sortedBy { it.first }, pool)
            for ((word, centre) in pool.shuffled(random).take(25)) {
                assertTrue("$word is a shared nine-letter word", word in common)
                for (dictionary in listOf(british, american)) {
                    val count = dictionary.answersFor(word, word[centre]).size
                    assertTrue("$word centre ${word[centre]} gives $count, not ${band.range}", count in band.range)
                }
            }
        }
    }

    @Test fun puzzleUsesThePlayersSpelling() {
        val id = DailyId(3, DailyBand.HARD)
        val puzzle = DailyPuzzles.puzzle(id, pools, Dictionary(files, Spelling.BRITISH))
        assertEquals(id.source, puzzle.source)
        assertEquals(DailyPuzzles.pick(id, pools).letters, puzzle.letters)
        assertTrue(puzzle.answers.size - 1 in DailyBand.HARD.range)
    }

    @Test fun calendarDayArithmetic() {
        assertEquals(0L, DailyPuzzles.epochDay("1970-01-01"))
        assertEquals(11_016L, DailyPuzzles.epochDay("2000-02-29"))
        assertEquals(-1L, DailyPuzzles.epochDay("1969-12-31"))
        for (day in -1_000L..100_000L step 7) assertEquals(day, DailyPuzzles.epochDay(DailyPuzzles.civil(day)))
        assertEquals("2028-02-29", DailyPuzzles.civil(DailyPuzzles.epochDay("2028-02-28") + 1))
        assertEquals("2027-03-01", DailyPuzzles.civil(DailyPuzzles.epochDay("2027-02-28") + 1))
    }

    @Test fun numbering() {
        assertEquals(1, DailyPuzzles.number(DailyPuzzles.EPOCH))
        assertEquals(DailyPuzzles.EPOCH, DailyPuzzles.date(1))
        assertEquals(0, DailyPuzzles.number("2026-10-31"))
        assertEquals(11, DailyPuzzles.number("2026-11-11"))
        assertEquals(62, DailyPuzzles.number("2027-01-01"))
        assertEquals("2027-01-01", DailyPuzzles.date(62))
    }

    @Test fun theDayFollowsLocalMidnight() {
        // 2026-11-11 13:30 UTC is already the 12th in Sydney but still the 11th in New York.
        val instant = 1_794_403_800_000L
        assertEquals("2026-11-11", DailyPuzzles.today(instant, TimeZone.getTimeZone("UTC")))
        assertEquals("2026-11-12", DailyPuzzles.today(instant, TimeZone.getTimeZone("Australia/Sydney")))
        assertEquals("2026-11-11", DailyPuzzles.today(instant, TimeZone.getTimeZone("America/New_York")))
    }

    @Test fun daylightSavingDaysAreStillOneNumberApart() {
        // Sydney's clocks went forward on 4 October 2026 (a 23-hour day) and London's
        // go back on 25 October 2026 (25 hours). Each day still gets the next number.
        for ((zone, start) in listOf("Australia/Sydney" to "2026-10-03", "Europe/London" to "2026-10-24")) {
            val tz = TimeZone.getTimeZone(zone)
            var millis = java.util.Calendar.getInstance(tz).apply {
                clear()
                val (y, m, d) = start.split('-').map(String::toInt)
                set(y, m - 1, d, 12, 0)
            }.timeInMillis
            var last = DailyPuzzles.number(DailyPuzzles.today(millis, tz))
            repeat(4) {
                // Just after midnight each following day.
                val c = java.util.Calendar.getInstance(tz).apply { timeInMillis = millis; add(java.util.Calendar.DAY_OF_MONTH, 1) }
                c.set(java.util.Calendar.HOUR_OF_DAY, 0)
                c.set(java.util.Calendar.MINUTE, 1)
                millis = c.timeInMillis
                val n = DailyPuzzles.number(DailyPuzzles.today(millis, tz))
                assertEquals("$zone after #$last", last + 1, n)
                last = n
            }
        }
    }

    @Test fun ids() {
        val id = DailyId(72, DailyBand.MEDIUM)
        assertEquals("daily:medium:72", id.source)
        assertEquals("72-medium", id.key)
        assertEquals("Daily #72 · 31–75", id.title)
        assertEquals(id, DailyId.parse(id.source))
        assertNull(DailyId.parse(null))
        assertNull(DailyId.parse("daily:medium"))
        assertNull(DailyId.parse("daily:tricky:3"))
        assertNull(DailyId.parse("daily:easy:0"))
        assertNull(DailyId.parse("smh:2026-11-11"))
    }

    @Test fun shareText() {
        val puzzle = Puzzle("ABCDEFGHI", "ABCDEFGHI", listOf("ONE", "TWO", "THREE"), source = "daily:medium:72")
        val state = GameState(puzzle, playerWords = listOf("ONE", "TWO", "WRONG", "THREE"))
        assertEquals("Target Daily #72 (31–75): 3/4 ★ Very good", DailyPuzzles.shareText(state))
        val all = state.copy(playerWords = state.playerWords + "ABCDEFGHI")
        assertEquals("Target Daily #72 (31–75): 4/4 ★ Excellent · found the nine-letter word", DailyPuzzles.shareText(all))
        assertNull(DailyPuzzles.shareText(GameState(puzzle.copy(source = null))))
    }

    // word:centreIndex:grid, also checked against an independent Python
    // implementation of the same algorithm when they were pinned.
    private companion object {
        const val PINNED_1_EASY = "OMINOUSLY:5:MONOUSLYI"
        const val PINNED_1_MEDIUM = "DECADENCY:1:CEYDEANDC"
        const val PINNED_1_HARD = "ELOCUTION:5:ILUNTOECO"
        const val PINNED_500_MEDIUM = "MORTISING:8:TSOMGNIRI"
        const val PINNED_5000_HARD = "FASHIONER:1:NIOEARHFS"
    }
}
