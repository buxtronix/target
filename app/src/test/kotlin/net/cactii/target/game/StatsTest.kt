package net.cactii.target.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsTest {
    // Ten answers besides the nine-letter word: goals at 5, 8 and 11 words.
    private val words = listOf("NORTH", "THORN", "SHORT", "WORTH", "THROW", "STREW", "WREST", "THOSE", "OTHER", "THROE")

    private fun daily(n: Int, found: Int = 0, nine: Boolean = false) = GameState(
        Puzzle("NORTHWEST", "TSEWHONRT", words, source = "daily:$n"),
        playerWords = words.take(found) + if (nine) listOf("NORTHWEST") else emptyList(),
    )

    private fun random(found: Int, timed: Boolean = false, size: Int = 10) = GameState(
        Puzzle("NORTHWEST", "TSEWHONRT", (1..size).map { "W$it" }),
        playerWords = (1..found).map { "W$it" },
        timed = timed,
    )

    @Test fun aGameWithNoWordsIsntRecorded() {
        assertNull(Stats.record(null, daily(15), "2026-11-15"))
    }

    @Test fun recordsTheDayOfTheFirstWordAndOfEachGoal() {
        val day = DailyPuzzles.date(15)
        val first = Stats.record(null, daily(15, found = 2), day)!!
        assertEquals("daily:15", first.key)
        assertEquals(GameKind.DAILY, first.kind)
        assertEquals(day, first.puzzleDate)
        assertEquals(day, first.firstPlayed)
        assertTrue(first.playedOnDay)
        assertEquals(0, first.goalsReached)

        val good = Stats.record(first, daily(15, found = 5), day)!!
        assertEquals(1, good.goalsReached)
        assertTrue(good.goalOnDay(0))

        // Very good the next day: the first goal keeps its date, the second gets the new one.
        val veryGood = Stats.record(good, daily(15, found = 7, nine = true), "2026-11-16")!!
        assertEquals(2, veryGood.goalsReached)
        assertEquals(listOf(day, "2026-11-16"), veryGood.goalDates)
        assertTrue(veryGood.goalOnDay(0))
        assertFalse(veryGood.goalOnDay(1))
        assertEquals(day, veryGood.firstPlayed)
        assertEquals("2026-11-16", veryGood.lastPlayed)
        assertTrue(veryGood.nineLetter)
        assertEquals("NORTHWEST", veryGood.longest)
        assertEquals(listOf("Good", "Very good", "Excellent"), veryGood.goalNames)
    }

    @Test fun anUnchangedGameKeepsItsRecord() {
        val r = Stats.record(null, daily(15, found = 3), "2026-11-15")!!
        assertSame(r, Stats.record(r, daily(15, found = 3), "2026-11-17"))
    }

    @Test fun aFrozenRecordStaysAsItWas() {
        val r = Stats.freeze(Stats.record(null, daily(15, found = 6), "2026-11-15")!!)
        assertSame(r, Stats.record(r, daily(15, found = 1), "2026-11-15"))
    }

    @Test fun keysForEachKind() {
        assertEquals("smh:2026-11-09", Stats.key(Puzzle("NORTHWEST", "TSEWHONRT", words, date = "2026-11-09")))
        assertEquals("random:NORTHWEST:H", Stats.key(random(1).puzzle))
    }

    @Test fun seededDatesAreOnlyKnownOnThePuzzlesDay() {
        val day = DailyPuzzles.date(15)
        val onDay = Stats.seed(daily(15, found = 6), day)!!
        assertEquals(day, onDay.firstPlayed)
        assertEquals(listOf(day), onDay.goalDates)
        val later = Stats.seed(daily(15, found = 6), "2026-11-20")!!
        assertEquals("", later.firstPlayed)
        assertEquals(listOf(""), later.goalDates)
        assertFalse(later.playedOnDay)
        assertEquals("2026-11-20", later.lastPlayed)
    }

    @Test fun roundTrips() {
        val smh = GameState(
            Puzzle("NORTHWEST", "TSEWHONRT", words, date = "2026-11-09",
                customTargets = listOf(Target("Average", 3), Target("Good", 6), Target("Excellent", 11))),
            playerWords = words.take(4),
        )
        val records = listOf(
            Stats.record(null, daily(15, found = 6, nine = true), "2026-11-15")!!,
            Stats.seed(daily(14, found = 2), "2026-11-20")!!,
            Stats.freeze(Stats.record(null, smh, "2026-11-10")!!),
            Stats.record(null, random(7, timed = true), "2026-11-16")!!,
        )
        val decoded = Stats.decode(Stats.encode(records))
        assertEquals(records.sortedBy { it.key }, decoded)
        assertEquals(listOf("Average", "Good", "Excellent"), decoded.single { it.kind == GameKind.SMH }.goalNames)
    }

    @Test fun unreadableTextGivesNoRecords() {
        assertEquals(emptyList<GameRecord>(), Stats.decode("something else\nkey=x"))
        // A damaged line is skipped, the rest kept.
        val good = Stats.encode(listOf(Stats.record(null, daily(15, found = 1), "2026-11-15")!!))
        assertEquals(1, Stats.decode(good + "key=broken\tsize=x\n").size)
    }

    @Test fun summary() {
        val records = listOf(
            Stats.record(null, daily(10, found = 2), "2026-11-10")!!,
            Stats.record(null, daily(11, found = 5), "2026-11-11")!!,
            Stats.record(null, daily(12, found = 9, nine = true), "2026-11-12")!!,
            Stats.record(null, daily(13, found = 10, nine = true), "2026-11-13")!!,
            Stats.record(null, random(5), "2026-11-14")!!,
            Stats.record(null, random(8, timed = true), "2026-11-14")!!,
            Stats.record(null, random(40, size = 50), "2026-11-09")!!,
        )
        val s = Stats.summary(records)
        assertEquals(4, s.daily.played)
        assertEquals(listOf("" to 1, "Good" to 1, "Very good" to 1, "Excellent" to 1), s.daily.distribution)
        assertEquals(2, s.daily.nineLetter)
        assertEquals("daily:13", s.daily.best!!.key)
        assertEquals((2.0 + 5 + 10 + 11) / 44, s.daily.averageShare, 1e-9)
        assertEquals(0, s.smh.played)
        assertEquals(listOf("" to 0, "Good" to 0, "Very good" to 0, "Excellent" to 0), s.smh.distribution)

        val easy = s.random.single { it.difficulty == Difficulty.EASY }
        assertEquals(2, easy.played)
        assertEquals(8.0 / 11, easy.bestShare, 1e-9)
        assertEquals(1, easy.timedPlayed)
        assertEquals(8, easy.timedMostWords)
        assertEquals(1, s.random.single { it.difficulty == Difficulty.MEDIUM }.played)

        assertEquals(2 + 5 + 10 + 11 + 5 + 8 + 40, s.records.wordsFound)
        assertEquals(2, s.records.nineLetterWords)
        assertEquals("2026-11-09", s.since)
    }

    @Test fun anOldGameCountsFromItsOwnDay() {
        // Saved on the 20th, but it's the daily for the 14th.
        val s = Stats.summary(listOf(Stats.seed(daily(14, found = 2), "2026-11-20")!!))
        assertEquals(DailyPuzzles.date(14), s.since)
    }

    // ---- Time ----

    @Test fun recordsActiveTimeToTheFirstWordAndEachGoal() {
        val day = DailyPuzzles.date(15)
        // Under a second with no words: nothing worth keeping.
        assertNull(Stats.record(null, daily(15), day, 500))
        // Time spent before the first word is kept, but it isn't a played game yet.
        val looking = Stats.record(null, daily(15), day, 5_000)!!
        assertFalse(looking.hasWords)
        assertEquals("", looking.firstPlayed)
        assertEquals(5_000L, looking.activeMs)

        val first = Stats.record(looking, daily(15, found = 2), day, 20_000)!!
        assertEquals(20_000L, first.firstWordMs)
        assertEquals(day, first.firstPlayed)
        val good = Stats.record(first, daily(15, found = 5), day, 60_000)!!
        assertEquals(listOf<Long?>(60_000), good.goalMs)
        val veryGood = Stats.record(good, daily(15, found = 8, nine = true), day, 90_000)!!
        assertEquals(listOf<Long?>(60_000, 90_000), veryGood.goalMs)
        assertEquals(90_000L, veryGood.nineMs)
        assertEquals(20_000L, veryGood.firstWordMs)
        // A later save keeps the goal times and moves the total on.
        val later = Stats.record(veryGood, daily(15, found = 8, nine = true), day, 95_000)!!
        assertEquals(listOf<Long?>(60_000, 90_000), later.goalMs)
        assertEquals(95_000L, later.activeMs)
        assertEquals(Stats.decode(Stats.encode(listOf(later))).single(), later)
    }

    @Test fun aGameFromBeforeTimesWereKeptStaysUntimed() {
        val seeded = Stats.seed(daily(15, found = 2), DailyPuzzles.date(15))!!
        assertNull(seeded.activeMs)
        val next = Stats.record(seeded, daily(15, found = 6), DailyPuzzles.date(15), 30_000)!!
        assertNull(next.activeMs)
        assertEquals(emptyList<Long?>(), next.goalMs)
        assertNull(Stats.timeLine(next))
    }

    @Test fun aRestartedPuzzleIsntTimed() {
        val frozen = Stats.freeze(Stats.record(null, daily(15, found = 6), "2026-11-15", 40_000)!!)
        assertSame(frozen, Stats.record(frozen, daily(15, found = 7), "2026-11-15", 99_000))
    }

    @Test fun timeSummaries() {
        // Good (5 words) reached at 1:00, 2:00 ... 8:00 over eight days.
        val records = (1..8).map { n ->
            val first = Stats.record(null, daily(n, found = 1), DailyPuzzles.date(n), 10_000)!!
            Stats.record(first, daily(n, found = 5), DailyPuzzles.date(n), n * 60_000L)!!
        } + Stats.record(null, daily(20), DailyPuzzles.date(20), 5_000)!! // No words: not counted.
        val s = Stats.summary(records)
        assertEquals(8, s.daily.played)
        val good = s.daily.goalTimes.first()
        assertEquals("Good", good.name)
        assertEquals(8, good.games)
        assertEquals(270_000L, good.typicalMs)
        assertEquals(60_000L, good.bestMs)
        assertEquals(0, s.daily.goalTimes[1].games)
        // Too few games to compare halves yet.
        assertNull(s.daily.trend)
    }

    @Test fun aTrendComparesTheLatestGamesWithThoseBefore() {
        // Twenty days: the first ten take 5:00 to reach Good, the last ten 3:00.
        val records = (1..20).map { n ->
            Stats.record(null, daily(n, found = 5), DailyPuzzles.date(n), if (n <= 10) 300_000L else 180_000L)!!
        }
        val trend = Stats.summary(records).daily.trend!!
        assertEquals(180_000L, trend.recentMs)
        assertEquals(300_000L, trend.earlierMs)
    }

    @Test fun formatsTimesAndTheWordSheetLine() {
        assertEquals("0:05", Stats.formatTime(5_400))
        assertEquals("14:20", Stats.formatTime(860_000))
        assertEquals("1:02:05", Stats.formatTime(3_725_000))
        val day = DailyPuzzles.date(15)
        val a = Stats.record(null, daily(15, found = 5), day, 185_000)!!
        val b = Stats.record(a, daily(15, found = 8), day, 580_000)!!
        val c = Stats.record(b, daily(15, found = 8), day, 860_000)!!
        assertEquals("Good in 3:05 · Very good in 9:40 · 14:20 in all", Stats.timeLine(c))
        assertEquals(580_000L, Stats.shareTime(c))
        val none = Stats.record(null, daily(15, found = 2), day, 65_000)!!
        assertEquals("1:05 in all", Stats.timeLine(none))
        // Finished on reaching a goal: no repeated total.
        val atGoal = Stats.record(a, daily(15, found = 8), day, 580_000)!!
        assertEquals("Good in 3:05 · Very good in 9:40", Stats.timeLine(atGoal))
        assertEquals(65_000L, Stats.shareTime(none))
    }

    @Test fun bestGoalTimesCompareLikeWithLike() {
        fun timedDaily(n: Int, goodAt: Long) = Stats.record(
            Stats.record(null, daily(n, found = 1), DailyPuzzles.date(n), 1_000)!!,
            daily(n, found = 5), DailyPuzzles.date(n), goodAt,
        )!!
        val records = listOf(
            timedDaily(10, 120_000), timedDaily(11, 90_000), timedDaily(12, 150_000),
            // Restarted: doesn't count.
            Stats.freeze(timedDaily(13, 10_000)),
            // A random game isn't compared with dailies.
            Stats.record(Stats.record(null, random(1), "2026-11-14", 1_000)!!, random(6), "2026-11-14", 5_000)!!,
        )
        val bests = Stats.bestGoalTimes(records + timedDaily(14, 1_000), daily(14).puzzle)
        assertEquals(Stats.BestTime(90_000, 3), bests[0])
        assertNull(bests[1])

        // Random puzzles only against the same word count.
        // (A different random puzzle: the same puzzle would be the game itself, and left out.)
        fun other(size: Int) = Puzzle("HIRELINGS", "SGNILERIH", (1..size).map { "W$it" })
        val small = Stats.bestGoalTimes(records, other(10))
        assertEquals(Stats.BestTime(5_000, 1), small[0])
        assertTrue(Stats.bestGoalTimes(records, other(50)).isEmpty())
        assertTrue(Stats.bestGoalTimes(records, random(0).puzzle).isEmpty())
    }
}
