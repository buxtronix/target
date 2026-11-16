package net.cactii.target.game

import java.io.File
import java.util.Calendar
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
     * Pinned puzzles (word:centreIndex:grid), also computed by an independent
     * Python version of the algorithm. These must never change once released:
     * every player on every version has to get the same grid on the same day.
     */
    @Test fun pinnedPuzzlesNeverChange() {
        val expected = mapOf(
            1 to "PRESBYTER:1:EBTSRPEYR",
            11 to "BACKLIGHT:8:CGLITHKBA",
            500 to "RELATABLE:0:EBEARTLAL",
            5000 to "PREBIOTIC:8:ITBRCPOEI",
            20000 to "GENERALLY:8:ALENYRGLE",
        )
        for ((number, pinned) in expected) {
            val pick = DailyPuzzles.pick(DailyId(number), pools)
            assertEquals("Daily #$number", pinned, "${pick.word}:${pick.centreIndex}:${pick.letters}")
        }
    }

    @Test fun samePuzzleEveryTime() {
        val id = DailyId(42)
        assertEquals(DailyPuzzles.pick(id, pools), DailyPuzzles.pick(id, DailyPools(files)))
    }

    @Test fun gridHasTheWordsLettersWithTheCentreInTheMiddle() {
        for (n in 1..200) {
            val pick = DailyPuzzles.pick(DailyId(n), pools)
            assertEquals(pick.word.toList().sorted(), pick.letters.toList().sorted())
            assertEquals(pick.centre, pick.letters[4])
        }
    }

    @Test fun noRepeatsWithinACycle() {
        val size = pools.pool(1).size
        assertTrue("pool is big enough for years", size > 3_000)
        // The first cycle and the second each use every word once.
        for (cycle in 0..1) {
            val words = (1..size).map { DailyPuzzles.pick(DailyId(cycle * size + it), pools).word }
            assertEquals("cycle $cycle", size, words.toSet().size)
        }
    }

    @Test fun poolEntriesGiveTheWordCountInBothSpellings() {
        val british = Dictionary(files, Spelling.BRITISH)
        val american = Dictionary(files, Spelling.AMERICAN)
        val common = british.nineLetterWords.map { it.word }.toSet()
        val pool = pools.pool(1)
        assertEquals("pool is sorted", pool.sortedBy { it.first }, pool)
        for ((word, centre) in pool.shuffled(Random(7)).take(60)) {
            assertTrue("$word is a shared nine-letter word", word in common)
            for (dictionary in listOf(british, american)) {
                val count = dictionary.answersFor(word, word[centre]).size
                assertTrue("$word centre ${word[centre]} gives $count", count in DailyPuzzles.WORD_COUNT)
            }
        }
    }

    @Test fun puzzleUsesThePlayersSpelling() {
        val id = DailyId(3)
        val puzzle = DailyPuzzles.puzzle(id, pools, Dictionary(files, Spelling.AMERICAN))
        assertEquals(id.source, puzzle.source)
        assertEquals(DailyPuzzles.pick(id, pools).letters, puzzle.letters)
        assertTrue(puzzle.validWords.size in DailyPuzzles.WORD_COUNT)
        assertTrue("daily puzzles come with their bonus words", puzzle.bonusWords.isNotEmpty())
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
            var millis = Calendar.getInstance(tz).apply {
                clear()
                val (y, m, d) = start.split('-').map(String::toInt)
                set(y, m - 1, d, 12, 0)
            }.timeInMillis
            var last = DailyPuzzles.number(DailyPuzzles.today(millis, tz))
            repeat(4) {
                // Just after midnight each following day.
                val c = Calendar.getInstance(tz).apply { timeInMillis = millis; add(Calendar.DAY_OF_MONTH, 1) }
                c.set(Calendar.HOUR_OF_DAY, 0)
                c.set(Calendar.MINUTE, 1)
                millis = c.timeInMillis
                val n = DailyPuzzles.number(DailyPuzzles.today(millis, tz))
                assertEquals("$zone after #$last", last + 1, n)
                last = n
            }
        }
    }

    @Test fun ids() {
        val id = DailyId(72)
        assertEquals("daily:72", id.source)
        assertEquals("72", id.key)
        assertEquals("Daily #72", id.title)
        assertEquals(id, DailyId.parse(id.source))
        assertNull(DailyId.parse(null))
        assertNull(DailyId.parse("daily:"))
        assertNull(DailyId.parse("daily:0"))
        // Test builds saved "daily:<word count>:<number>"; those play on as ordinary games.
        assertNull(DailyId.parse("daily:easy:11"))
        assertNull(DailyId.parse("smh:2026-11-11"))
    }

    @Test fun shareText() {
        val puzzle = Puzzle("ABCDEFGHI", "ABCDEFGHI", listOf("ONE", "TWO", "THREE"), source = "daily:72")
        val state = GameState(puzzle, playerWords = listOf("ONE", "TWO", "WRONG", "THREE"))
        assertEquals("Target Daily #72: 3/4 ★ Very good", DailyPuzzles.shareText(state))
        val all = state.copy(playerWords = state.playerWords + "ABCDEFGHI")
        assertEquals("Target Daily #72: 4/4 ★ Excellent · found the nine-letter word", DailyPuzzles.shareText(all))
        val bonus = GameState(puzzle.copy(bonusWords = setOf("RARE", "ODD")), playerWords = listOf("ONE", "RARE", "ODD"))
        assertEquals("Target Daily #72: 1/4 · 2 bonus", DailyPuzzles.shareText(bonus))
        assertNull(DailyPuzzles.shareText(GameState(puzzle.copy(source = null))))
        // With the time, when the player chose to share it.
        assertEquals("Target Daily #72: 3/4 ★ Very good in 9:40", DailyPuzzles.shareText(state, 580_000))
        assertEquals("Target Daily #72: 1/4 · 1:05 · 2 bonus", DailyPuzzles.shareText(bonus, 65_000))
    }
}
