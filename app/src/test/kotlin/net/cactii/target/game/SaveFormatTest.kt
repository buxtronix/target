package net.cactii.target.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveFormatTest {
    @Test fun readsASaveWrittenByVersion1() {
        // Saved by the 1.60 Java build on a real phone.
        val text = javaClass.getResource("/legacy_savedgame.txt")!!.readText()
        val game = SaveFormat.decode(text)
        assertNotNull(game)
        game!!
        assertEquals("HIRELINGS", game.puzzle.word)
        assertEquals("LIREHGSIN", game.puzzle.letters)
        assertEquals('H', game.puzzle.centre)
        assertTrue(game.finished)
        // A timed game whose time ran out: the total is kept, nothing remains.
        assertTrue(game.timed)
        assertEquals(0L, game.remainingMs)
        assertEquals(listOf("HEIR", "HERS", "HINGE"), game.playerWords.take(3))
        assertTrue(game.puzzle.validWords.all { canMake(it, game.puzzle.word, 'H') })
    }

    @Test fun readsATimedGameInProgress() {
        val text = "active\n3345\n2750\nNORTHWEST\nTSEWHONRT\nNORTH\nTHORN\n@@PLAYERWORDS@@\nNORTH\n"
        val game = SaveFormat.decode(text)!!
        assertTrue(game.timed)
        assertFalse(game.finished)
        assertEquals(334_500L, game.totalMs)
        assertEquals(275_000L, game.remainingMs)
        assertEquals(listOf("NORTH"), game.playerWords)
    }

    @Test fun roundTrips() {
        val puzzle = Puzzle("NORTHWEST", "TSEWHONRT", listOf("NORTH", "THORN"))
        val game = GameState(puzzle, listOf("THORN", "HTRO"), timed = true, totalMs = 30_000, remainingMs = 12_300)
        assertEquals(game, SaveFormat.decode(SaveFormat.encode(game)))
        val timedOut = game.copy(finished = true, remainingMs = 0)
        assertEquals(timedOut, SaveFormat.decode(SaveFormat.encode(timedOut)))
        val untimed = GameState(puzzle, listOf("NORTH"))
        assertEquals(untimed, SaveFormat.decode(SaveFormat.encode(untimed)))
    }

    @Test fun roundTripsNewspaperPuzzles() {
        val puzzle = Puzzle(
            "MOMENTOUS", "MNETSOUOM", listOf("MESON", "MOONSET"),
            customTargets = listOf(Target("Average", 1), Target("Good", 2), Target("Perfect", 3)),
            date = "2026-11-08",
        )
        val game = GameState(puzzle, listOf("MESON"))
        val text = SaveFormat.encode(game)
        assertTrue("@@META@@" in text)
        assertEquals(game, SaveFormat.decode(text))
        // Random puzzles keep the 1.x format exactly.
        assertFalse("@@META@@" in SaveFormat.encode(GameState(puzzle.copy(customTargets = null, date = null))))
    }

    @Test fun roundTripsDailyPuzzles() {
        val puzzle = Puzzle("MOMENTOUS", "MNETSOUOM", listOf("MESON", "MOONSET"), source = "daily:medium:72")
        val game = GameState(puzzle, listOf("MESON"), timed = true, totalMs = 8_000, remainingMs = 5_000)
        val text = SaveFormat.encode(game)
        assertTrue(text.endsWith("@@META@@\nsource=daily:medium:72\n"))
        assertEquals(game, SaveFormat.decode(text))
    }

    @Test fun rejectsBrokenSaves() {
        assertNull(SaveFormat.decode(""))
        assertNull(SaveFormat.decode("active\n0\n0\nSHORT\nWORD\nX\n"))
        assertNull(SaveFormat.decode("bogus\n0\n0\nNORTHWEST\nTSEWHONRT\nNORTH\n"))
        assertNull(SaveFormat.decode("active\n0\n0\nNORTHWEST\nTSEWHONRT\n@@PLAYERWORDS@@\n"))
    }
}
