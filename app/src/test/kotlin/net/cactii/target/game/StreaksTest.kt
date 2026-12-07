package net.cactii.target.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreaksTest {
    // Ten answers besides the nine-letter word: goals at 5, 8 and 11 words.
    private val words = listOf("NORTH", "THORN", "SHORT", "WORTH", "THROW", "STREW", "WREST", "THOSE", "OTHER", "THROE")
    private val goals = listOf("Good", "Very good", "Excellent")

    private fun day(n: Int) = DailyPuzzles.date(n)

    /** Daily #[n], played on [on] (its own day by default), reaching [reached] goals. */
    private fun played(n: Int, reached: Int, nineWord: Boolean = false, on: String = day(n)): GameRecord {
        // Excellent means every answer, the nine-letter word included.
        val nine = nineWord || reached == 3
        val found = listOf(2, 5, 8, 11)[reached] - if (nine) 1 else 0
        val game = GameState(
            Puzzle("NORTHWEST", "TSEWHONRT", words, source = "daily:$n"),
            playerWords = words.take(found) + if (nine) listOf("NORTHWEST") else emptyList(),
        )
        return Stats.record(null, game, on)!!
    }

    private fun summary(records: List<GameRecord>, today: Int) = Streaks.summary(records, day(today), goals)

    private fun StreakSummary.current() = levels.map { it.current }

    @Test fun nothingPlayed() {
        val s = summary(emptyList(), 10)
        assertEquals(listOf(0, 0, 0, 0), s.current())
        assertNull(s.headline)
        assertEquals(Streaks.CALENDAR_DAYS, s.calendar.size)
        assertEquals(day(10), s.calendar.last().date)
    }

    @Test fun todayOnlyAdds() {
        val days = (1..3).map { played(it, reached = 1) }
        val before = summary(days, 4)
        // Not played yet today: the streak is still running, not broken.
        assertEquals(listOf(3, 3, 0, 0), before.current())
        assertFalse(before.playedToday)
        assertEquals("Good", before.headline!!.name)

        val after = summary(days + played(4, reached = 0), 4)
        assertEquals(listOf(4, 3, 0, 0), after.current())
        assertTrue(after.playedToday)
        // Good isn't reached yet today, but that doesn't end it.
        assertFalse(after.levels[1].doneToday)
    }

    @Test fun levelsNest() {
        val s = summary(listOf(played(1, 3), played(2, 3), played(3, 1)), 4)
        assertEquals(listOf(3, 3, 0, 0), s.current())
        assertEquals(listOf(3, 3, 2, 2), s.levels.map { it.best })
        assertEquals("Good", s.headline!!.name)
    }

    @Test fun theHeadlineIsTheHighestLevelAtTwoDays() {
        // Good for five days, Excellent only today: Excellent at 1 doesn't take over.
        val s = summary((1..4).map { played(it, 1) } + played(5, 3), 5)
        assertEquals(listOf(5, 5, 1, 1), s.current())
        assertEquals("Good", s.headline!!.name)
        assertEquals(5, s.headline!!.current)
    }

    @Test fun anEarlierDayPlayedLaterDoesntCount() {
        val s = summary(listOf(played(1, 1), played(2, 1, on = day(3)), played(3, 1)), 4)
        assertEquals(listOf(1, 1, 0, 0), s.current())
    }

    @Test fun aMissedDayWithoutAShieldEndsEveryStreak() {
        val s = summary(listOf(played(1, 2), played(2, 2), played(4, 2)), 5)
        assertEquals(listOf(1, 1, 1, 0), s.current())
        assertEquals(2, s.levels[0].best)
    }

    @Test fun aShieldCoversAMissedDay() {
        // Seven days earn a shield; day 8 is missed; days 9 and 10 played.
        val records = (1..7).map { played(it, 1) } + played(9, 1) + played(10, 1)
        val s = summary(records, 11)
        assertEquals(9, s.levels[0].current)
        assertEquals(9, s.levels[1].current)
        assertEquals(0, s.shields)
        assertEquals(day(8), s.lastShielded)
        assertTrue(s.calendar.single { it.date == day(8) }.shielded)
        assertEquals(2, s.run)
    }

    @Test fun aShieldDoesntCoverFallingShortOfAGoal() {
        val records = (1..7).map { played(it, 1) } + played(8, 0) + played(9, 1)
        val s = summary(records, 10)
        assertEquals(9, s.levels[0].current)
        assertEquals(1, s.levels[1].current)
        // Nothing was missed, so the shield earned on day 7 is still there.
        assertEquals(1, s.shields)
    }

    @Test fun atMostTwoShields() {
        val s = summary((1..21).map { played(it, 0) }, 22)
        assertEquals(Streaks.MAX_SHIELDS, s.shields)
    }

    @Test fun nineLetterStreakIsSeparate() {
        val s = summary(listOf(played(1, 0, nineWord = true), played(2, 3, nineWord = true), played(3, 1)), 4)
        assertEquals(0, s.nine.current)
        assertEquals(2, s.nine.best)
        val today = summary(listOf(played(1, 0, nineWord = true), played(2, 0, nineWord = true)), 2)
        assertEquals(2, today.nine.current)
        assertTrue(today.nine.doneToday)
    }

    @Test fun calendarMarksEachDay() {
        val s = summary(listOf(played(1, 3, nineWord = true), played(3, 0)), 3)
        val byDate = s.calendar.associateBy { it.date }
        assertEquals(3, byDate.getValue(day(1)).level)
        assertTrue(byDate.getValue(day(1)).nineLetter)
        assertEquals(-1, byDate.getValue(day(2)).level)
        assertEquals(0, byDate.getValue(day(3)).level)
    }

    @Test fun usesThePuzzlesOwnGoalNames() {
        val smh = Stats.record(
            null,
            GameState(
                Puzzle("NORTHWEST", "TSEWHONRT", words, date = "2026-11-09",
                    customTargets = listOf(Target("Average", 3), Target("Good", 6), Target("Excellent", 11))),
                playerWords = words.take(4),
            ),
            "2026-11-09",
        )!!
        val s = Streaks.summary(listOf(smh), "2026-11-09", goals)
        assertEquals(listOf("Played", "Average", "Good", "Excellent"), s.levels.map { it.name })
        assertEquals(listOf(1, 1, 0, 0), s.current())
    }

    @Test fun nineLetterDateIsRecordedAndKeptUnknownForOlderRecords() {
        val r = played(5, 3, nineWord = true)
        assertEquals(day(5), r.nineDate)
        assertTrue(r.nineOnDay)
        assertEquals(r, Stats.decode(Stats.encode(listOf(r))).single())
        // Found before the date was kept: it stays unknown.
        val old = r.copy(nineDate = "")
        val next = Stats.record(old, GameState(
            Puzzle("NORTHWEST", "TSEWHONRT", words, source = "daily:5"),
            playerWords = words + "NORTHWEST",
        ), day(5))!!
        assertEquals("", next.nineDate)
    }

    @Test fun shieldNoticesKeepTheNewestWhateverTheirNames() {
        // These seven once lost "daily:2026-12-06", the newest, to a cut by name.
        val notes = setOf(
            "smh:2026-12-06", "daily:earned:2026-11-21", "daily:earned:2026-11-28",
            "smh:earned:2026-11-21", "smh:earned:2026-12-05", "smh:earned:2026-11-28",
        )
        val kept = ShieldNotices.add(notes, "daily:2026-12-06", "2026-12-08")
        assertTrue("daily:2026-12-06" in kept)
        assertTrue("smh:2026-12-06" in kept)
        assertTrue("smh:earned:2026-12-05" in kept)
        // More than a week old: no longer needed.
        assertFalse("daily:earned:2026-11-28" in kept)
        assertEquals(3, kept.size)
    }
}
