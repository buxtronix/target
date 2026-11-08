package net.cactii.target.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameTest {
    // NORTHWEST with H in the centre, as seen while testing on a phone.
    private val puzzle = Puzzle(
        word = "NORTHWEST",
        letters = "TSEWHONRT",
        validWords = listOf("NORTH", "THORN", "THROW", "OTHER", "THEN"),
    )

    @Test fun canMakeUsesEachLetterOnce() {
        assertTrue(canMake("NORTH", "NORTHWEST", 'H'))
        assertTrue(canMake("TOTH", "NORTHWEST", 'H')) // two Ts available
        assertFalse(canMake("TOTTH", "NORTHWEST", 'H')) // only two Ts
        assertFalse(canMake("NORTE", "NORTHWEST", 'H')) // no centre letter
        assertFalse(canMake("HAZY", "NORTHWEST", 'H'))
    }

    @Test fun targetsMatchTheOriginalGame() {
        // Five valid words plus the nine-letter word.
        assertEquals(6, puzzle.answers.size)
        assertEquals(3, puzzle.goodTarget)
        assertEquals(4, puzzle.veryGoodTarget)
        assertEquals(6, puzzle.excellentTarget)
    }

    @Test fun rejectsRuleBreakersWithoutChangingTheGame() {
        val game = GameState.start(puzzle, timed = false)
        assertEquals(SubmitResult.TooShort, game.submit("HOT").second)
        assertEquals(SubmitResult.MissingCentre('H'), game.submit("TOWN").second)
        val (afterNorth, _) = game.submit("NORTH")
        val (same, result) = afterNorth.submit("NORTH")
        assertEquals(SubmitResult.AlreadyHave, result)
        assertSame(afterNorth, same)
    }

    @Test fun unknownWordsAreKeptButNotCounted() {
        val (game, result) = GameState.start(puzzle, timed = false).submit("HTRO")
        assertEquals(SubmitResult.Unknown, result)
        assertEquals(listOf("HTRO"), game.playerWords)
        assertEquals(0, game.correctCount)
    }

    @Test fun timedGamesGetTimeAndBonuses() {
        var game = GameState.start(puzzle, timed = true)
        assertEquals(20_000L, game.totalMs) // 4s per valid word
        val (next, result) = game.submit("NORTH")
        assertEquals(SubmitResult.Good(25_000L), result) // 5s per letter
        assertEquals(45_000L, next.remainingMs)
        assertEquals(45_000L, next.totalMs) // the bar's full length grows too
        game = next.tick(44_000)
        assertFalse(game.finished)
        game = game.tick(2_000)
        assertTrue(game.finished)
        assertEquals(0L, game.remainingMs)
    }

    @Test fun untimedGamesIgnoreTheClock() {
        val game = GameState.start(puzzle, timed = false)
        assertEquals(SubmitResult.Good(0), game.submit("NORTH").second)
        assertSame(game, game.tick(60_000))
    }

    @Test fun findingEverythingCompletesTheGame() {
        var game = GameState.start(puzzle, timed = true)
        for (w in puzzle.validWords) game = game.submit(w).first
        val (done, result) = game.submit("NORTHWEST")
        assertEquals(SubmitResult.Complete, result)
        assertTrue(done.finished)
        assertEquals(Rating.EXCELLENT, done.rating)
        assertTrue(done.missedWords.isEmpty())
    }

    @Test fun missedWordsListTheNineLetterWordFirst() {
        val game = GameState.start(puzzle, timed = false).submit("THORN").first.copy(finished = true)
        assertEquals(listOf("NORTHWEST", "NORTH", "THROW", "OTHER", "THEN"), game.missedWords)
        assertNull(game.rating)
    }

    @Test fun finishedGamesAcceptNothing() {
        val game = GameState.start(puzzle, timed = false).copy(finished = true)
        assertSame(game, game.submit("NORTH").first)
    }

    @Test fun shuffleKeepsTheCentreAndLetters() {
        repeat(20) {
            val s = puzzle.shuffled(Random(it))
            assertEquals('H', s.centre)
            assertEquals(puzzle.letters.toList().sorted(), s.letters.toList().sorted())
        }
    }
}
