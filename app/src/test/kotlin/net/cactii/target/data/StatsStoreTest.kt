package net.cactii.target.data

import java.io.File
import java.nio.file.Files
import net.cactii.target.game.GameState
import net.cactii.target.game.Puzzle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsStoreTest {
    private val dir = Files.createTempDirectory("target").toFile().apply { deleteOnExit() }
    private var today = "2026-11-15"
    private fun store() = StatsStore(dir, today = { today }, dateOf = { if (it == 1L) "2026-11-15" else "2026-11-20" })

    private val words = (1..10).map { "W$it" }
    private fun daily(n: Int, found: Int) =
        GameState(Puzzle("NORTHWEST", "TSEWHONRT", words, source = "daily:$n"), playerWords = words.take(found))

    @Test fun keepsRecordsAcrossRuns() {
        val s = store()
        assertFalse(s.exists())
        s.update(daily(15, 1))
        s.update(daily(15, 3))
        assertTrue(s.exists())
        val r = store().all().single()
        assertEquals(3, r.found)
        assertEquals("2026-11-15", r.firstPlayed)
        assertFalse(File(dir, "stats.tmp").exists())
    }

    @Test fun aRestartKeepsTheFirstAttempt() {
        val s = store()
        s.update(daily(15, 6))
        s.restarted("daily:15")
        s.update(daily(15, 1))
        s.update(daily(15, 9))
        assertEquals(6, store().all().single().found)
        assertTrue(store().all().single().frozen)
    }

    @Test fun seedsOnceFromSavedGames() {
        val s = store()
        // The same day twice (its own copy and the current game): the one with more words wins.
        s.seed(listOf(daily(15, 2) to 1L, daily(15, 4) to 1L, daily(14, 3) to 2L, daily(13, 0) to 1L))
        val records = store().all().associateBy { it.key }
        assertEquals(setOf("daily:15", "daily:14"), records.keys)
        assertEquals(4, records.getValue("daily:15").found)
        assertTrue(records.getValue("daily:15").playedOnDay)
        assertEquals("", records.getValue("daily:14").firstPlayed)
        // Once records exist, seeding does nothing.
        store().seed(listOf(daily(12, 5) to 1L))
        assertEquals(2, store().all().size)
    }

    @Test fun seedingWithNothingStillStartsTheRecords() {
        store().seed(emptyList())
        assertTrue(store().exists())
    }
}
