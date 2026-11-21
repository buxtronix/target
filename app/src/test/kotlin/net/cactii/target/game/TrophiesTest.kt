package net.cactii.target.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class TrophiesTest {
    // Ten answers besides the nine-letter word: goals at 5, 8 and 11 words.
    private val words = listOf("NORTH", "THORN", "SHORT", "WORTH", "THROW", "STREW", "WREST", "THOSE", "OTHER", "THROE")
    private val goals = listOf("Good", "Very good", "Excellent")

    private fun daily(n: Int, found: Int, nine: Boolean = false, on: String = DailyPuzzles.date(n), goodMs: Long? = null): GameRecord {
        val game = GameState(
            Puzzle("NORTHWEST", "TSEWHONRT", words, source = "daily:$n"),
            playerWords = words.take(found - if (nine) 1 else 0) + if (nine) listOf("NORTHWEST") else emptyList(),
        )
        return Stats.record(null, game, on, goodMs)!!
    }

    private fun value(p: List<TrophyProgress>, t: Trophy) = p.single { it.trophy == t }.value

    @Test fun tiersFromThresholds() {
        assertEquals(Tier.NONE, Trophy.WORDSMITH.tierFor(99))
        assertEquals(Tier.BRONZE, Trophy.WORDSMITH.tierFor(100))
        assertEquals(Tier.GOLD, Trophy.WORDSMITH.tierFor(24_999))
        assertEquals(Tier.PLATINUM, Trophy.WORDSMITH.tierFor(25_000))
        assertEquals(1_000, TrophyProgress(Trophy.WORDSMITH, 740).next)
        assertNull(TrophyProgress(Trophy.WORDSMITH, 30_000).next)
    }

    @Test fun wordingGetsKeenerNearTheNextTier() {
        assertEquals("260 / 1,000 for Silver", TrophyProgress(Trophy.WORDSMITH, 260).progressLine)
        assertEquals("740 / 1,000. Halfway to Silver", TrophyProgress(Trophy.WORDSMITH, 740).progressLine)
        assertEquals("960 / 1,000. Silver is close!", TrophyProgress(Trophy.WORDSMITH, 960).progressLine)
        assertEquals("Platinum. The top.", TrophyProgress(Trophy.WORDSMITH, 30_000).progressLine)
        assertEquals("740 more words for Silver", TrophyProgress(Trophy.WORDSMITH, 260).nextStep)
        assertEquals("A 30-day streak for Gold", TrophyProgress(Trophy.STREAKER, 13).nextStep)
        assertNull(TrophyProgress(Trophy.COLLECTOR, 5_000).nextStep)
    }

    @Test fun progressFromRecords() {
        val records = listOf(
            daily(1, found = 11, nine = true, goodMs = 200_000),
            daily(2, found = 6, goodMs = 400_000),
            // Played later than its day: not on the day for Regular.
            daily(3, found = 3, on = DailyPuzzles.date(5)),
        )
        val streaks = listOf(Streaks.summary(records, DailyPuzzles.date(3), goals))
        val p = Trophies.progress(records, streaks)
        assertEquals(20, value(p, Trophy.WORDSMITH))
        assertEquals(1, value(p, Trophy.NINE_LETTER))
        assertEquals(2, value(p, Trophy.REGULAR))
        assertEquals(2, value(p, Trophy.STREAKER))
        assertEquals(2, value(p, Trophy.STEADY_HAND))
        assertEquals(1, value(p, Trophy.PERFECTIONIST))
        // Good at 3:20 counts; at 6:40 doesn't. (The time passed is when it was reached.)
        assertEquals(1, value(p, Trophy.QUICK_THINKER))
        assertEquals(Tier.BRONZE, p.single { it.trophy == Trophy.PERFECTIONIST }.tier)
    }

    @Test fun newTiersAreThoseAboveWhatWasAwarded() {
        val now = listOf(TrophyProgress(Trophy.WORDSMITH, 1_200), TrophyProgress(Trophy.COLLECTOR, 12))
        assertEquals(
            listOf(Trophy.WORDSMITH to Tier.SILVER),
            Trophies.newTiers(now, mapOf(Trophy.WORDSMITH to Tier.BRONZE, Trophy.COLLECTOR to Tier.BRONZE)),
        )
        assertEquals(2, Trophies.newTiers(now, emptyMap()).size)
    }

    @Test fun awardsRoundTripAndKeepTheirDates() {
        val bronze = TrophyFormat.raise(null, Trophy.WORDSMITH, Tier.BRONZE, "2026-11-20")
        // Straight from Bronze to Gold: Silver and Gold share the day.
        val gold = TrophyFormat.raise(bronze, Trophy.WORDSMITH, Tier.GOLD, "2026-11-21")
        assertEquals(listOf("2026-11-20", "2026-11-21", "2026-11-21"), gold.dates)
        assertSame(gold, TrophyFormat.raise(gold, Trophy.WORDSMITH, Tier.SILVER, "2026-11-22"))
        val seen = gold.copy(seen = Tier.SILVER)
        val decoded = TrophyFormat.decode(TrophyFormat.encode(listOf(seen, TrophyFormat.raise(null, Trophy.REGULAR, Tier.BRONZE, "2026-11-21"))))
        assertEquals(listOf(seen.trophy, Trophy.REGULAR), decoded.map { it.trophy })
        assertEquals(seen, decoded.first())
        // A trophy this version doesn't know is skipped.
        assertEquals(1, TrophyFormat.decode("target-trophies 1\nid=MYSTERY\ttier=GOLD\nid=REGULAR\ttier=BRONZE\tseen=NONE\tdates=2026-11-21\n").size)
    }
}
