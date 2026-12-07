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
        assertEquals(
            listOf(Target("Good", 3), Target("Very good", 4), Target("Excellent", 6)),
            puzzle.targets,
        )
    }

    @Test fun readyToSubmitNeedsLengthAndCentre() {
        assertEquals(false, puzzle.readyToSubmit("HOT"))
        assertEquals(false, puzzle.readyToSubmit("TOWN"))
        assertEquals(true, puzzle.readyToSubmit("NORTH"))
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
        assertEquals("Excellent", done.rating?.label)
        assertTrue(done.missedWords.isEmpty())
    }

    @Test fun missedWordsListTheNineLetterWordFirst() {
        val game = GameState.start(puzzle, timed = false).submit("THORN").first.copy(finished = true)
        assertEquals(listOf("NORTHWEST", "NORTH", "THROW", "OTHER", "THEN"), game.missedWords)
        assertNull(game.rating)
    }

    @Test fun newspaperTargetsReplaceTheDefaults() {
        val smh = puzzle.copy(
            customTargets = listOf(Target("Average", 2), Target("Good", 3), Target("Excellent", 5), Target("Perfect", 6)),
        )
        var game = GameState.start(smh, timed = false)
        assertNull(game.rating)
        game = game.submit("NORTH").first.submit("THORN").first
        assertEquals("Average", game.rating?.label)
        game = game.submit("THROW").first
        assertEquals("Good", game.rating?.label)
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

    @Test fun bonusWordsAreAcceptedButNotCounted() {
        // The centre letter is H.
        val puzzle = Puzzle("NORTHWEST", "TSEWHONRT", listOf("NORTH", "WORTH"), bonusWords = setOf("THROWN", "NORTH"))
        val start = GameState.start(puzzle, timed = true)
        val (afterBonus, result) = start.submit("THROWN")
        assertEquals(SubmitResult.Bonus(bonusFor("THROWN")), result)
        assertEquals(0, afterBonus.correctCount)
        assertEquals(listOf("THROWN"), afterBonus.bonusFound)
        assertEquals(start.remainingMs + bonusFor("THROWN"), afterBonus.remainingMs)
        assertEquals(SubmitResult.AlreadyHave, afterBonus.submit("THROWN").second)
        // A word in both lists counts as a normal answer.
        val (afterNorth, north) = afterBonus.submit("NORTH")
        assertTrue(north is SubmitResult.Good)
        assertEquals(1, afterNorth.correctCount)
        assertEquals(listOf("THROWN"), afterNorth.bonusFound)
        // Bonus words don't stand in the way of completing the puzzle.
        val done = afterNorth.submit("WORTH").first.submit("NORTHWEST")
        assertEquals(SubmitResult.Complete, done.second)
        assertEquals(emptyList<String>(), done.first.missedBonus)
        assertEquals(listOf("THROWN"), GameState.start(puzzle, false).copy(finished = true).missedBonus)
    }

    @Test fun bonusWordsAreShownAgainstTheGoalTheyWereFoundDuring() {
        // Eight answers plus the nine-letter word: goals at 4, 6 and 9.
        val answers = listOf("A1", "A2", "A3", "A4", "A5", "A6", "A7", "A8")
        val puzzle = Puzzle("NORTHWEST", "TSEWHONRT", answers, bonusWords = setOf("B1", "B2", "B3", "B4"))
        assertEquals(listOf(4, 6, 9), puzzle.targets.map { it.words })
        val words = listOf("B1", "A1", "A2", "B2", "A3", "A4", "B3", "WRONG", "A5", "A6", "B4")
        val state = GameState(puzzle, playerWords = words)
        // B1 and B2 before Good (4), B3 on the way to Very good (6), B4 towards Excellent.
        assertEquals(listOf(2, 1, 1), state.bonusPerGoal)
        assertEquals(6, state.correctCount)
        assertEquals(listOf(0, 0, 0), GameState(puzzle).bonusPerGoal)
    }

    @Test fun nineLetterWordsFound() {
        // Two nine-letter answers; only counted ones are reported.
        val puzzle = Puzzle("NORTHWEST", "TSEWHONRT", listOf("NORTH", "WESTNORTH"), bonusWords = setOf("THROWNEST"))
        assertEquals(emptyList<String>(), GameState(puzzle, playerWords = listOf("NORTH")).nineLetterFound)
        assertEquals(
            listOf("WESTNORTH", "NORTHWEST"),
            GameState(puzzle, playerWords = listOf("WESTNORTH", "THROWNEST", "NORTHWEST", "NORTH")).nineLetterFound,
        )
    }

    @Test fun aGameIsStartedOnceAWordIsEntered() {
        val puzzle = Puzzle("NORTHWEST", "TSEWHONRT", listOf("NORTH", "THORN"))
        assertFalse(GameState(puzzle).started)
        assertTrue(GameState(puzzle, playerWords = listOf("HTRO")).started)
        assertTrue(GameState(puzzle, finished = true).started)
    }

    @Test fun nineLetterWordsMissed() {
        val puzzle = Puzzle("NORTHWEST", "TSEWHONRT", listOf("NORTH", "THORN", "WORTHTENS"))
        assertEquals(listOf("NORTHWEST", "WORTHTENS"), GameState(puzzle).nineLetterMissed)
        assertEquals(listOf("WORTHTENS"), GameState(puzzle, playerWords = listOf("NORTHWEST")).nineLetterMissed)
    }
}
