package net.cactii.target.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SmhPuzzleTest {
    private fun page(name: String) = javaClass.getResource("/$name")!!.readText()

    @Test fun parsesTheEightOfNovember() {
        val p = SmhPuzzle.parse(page("smh_2026-11-08.html"), "2026-11-08")
        assertNotNull(p)
        p!!
        assertEquals("MOMENTOUS", p.word)
        assertEquals("MNETSOUOM", p.letters)
        assertEquals('S', p.centre)
        assertEquals("2026-11-08", p.date)
        assertEquals(33, p.answers.size)
        assertTrue("MOONSET" in p.validWords)
        assertEquals(
            listOf(Target("Average", 16), Target("Good", 20), Target("Excellent", 25), Target("Perfect", 33)),
            p.targets,
        )
    }

    @Test fun handlesTwoNineLetterWords() {
        val p = SmhPuzzle.parse(page("smh_2026-11-09.html"), "2026-11-09")!!
        val nine = p.answers.filter { it.length == 9 }.toSet()
        assertEquals(setOf("PENETRANT", "REPENTANT"), nine)
        assertEquals(44, p.answers.size)
        // Both count; the missed list starts with the main one.
        val missed = GameState.start(p, timed = false).copy(finished = true).missedWords
        assertEquals(p.word, missed.first())
        assertEquals(44, missed.size)
    }

    @Test fun wrongDateOrMissingPuzzleGivesNull() {
        assertNull(SmhPuzzle.parse(page("smh_2026-11-08.html"), "2026-11-07"))
        assertNull(SmhPuzzle.parse(page("smh_missing.html"), "1999-01-01"))
        assertNull(SmhPuzzle.parse("<html>Not a puzzle page</html>", "2026-11-08"))
        assertNull(SmhPuzzle.parse("<script>window.INITIAL_STATE = JSON.parse(\"{broken", "2026-11-08"))
    }

    @Test fun rejectsPuzzlesThatDontFitTheGrid() {
        val bad = page("smh_2026-11-08.html").replace("\\\"meson\\\"", "\\\"zebra\\\"")
        assertNull(SmhPuzzle.parse(bad, "2026-11-08"))
    }

    @Test fun latestFollowsSydneyTime() {
        // 2026-11-07 14:00 UTC is 2026-11-08 01:00 in Sydney (daylight saving, UTC+11).
        val millis = java.time.Instant.parse("2026-11-07T14:00:00Z").toEpochMilli()
        assertEquals("2026-11-08", PuzzleDates.latest(millis))
        assertEquals("2026-11-07", PuzzleDates.latest(millis - 2 * 3_600_000))
    }

    @Test fun recentGoesBackAWeekAcrossMonths() {
        assertEquals(
            listOf("2026-11-03", "2026-11-02", "2026-11-01", "2026-10-31", "2026-10-30", "2026-10-29", "2026-10-28"),
            PuzzleDates.recent("2026-11-03"),
        )
        assertEquals("Sunday 8 November", PuzzleDates.label("2026-11-08", Locale.UK))
    }
}
