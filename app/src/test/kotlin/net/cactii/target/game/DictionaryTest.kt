package net.cactii.target.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Runs against the real word files bundled with the app. */
class DictionaryTest {
    private val files = WordFiles { name -> File("src/main/res/raw/$name").inputStream() }

    @Test fun readsEveryNineLetterWord() {
        val british = Dictionary(files, Spelling.BRITISH).nineLetterWords
        val american = Dictionary(files, Spelling.AMERICAN).nineLetterWords
        // 160830/18 common + 8280/18 British-only + 1908/18 American-only records.
        assertEquals(8935 + 460, british.size)
        assertEquals(8935 + 106, american.size)
        assertTrue(british.all { r -> r.word.length == 9 && r.word.all { it in 'A'..'Z' } })
        // Counts are unsigned bytes; the old Java code read values over 127 as negative.
        assertTrue(british.any { r -> (0 until 9).any { r.countFor(it) > 127 } })
    }

    @Test fun findsAnswersForAKnownPuzzle() {
        val answers = Dictionary(files, Spelling.BRITISH).answersFor("NORTHWEST", 'H')
        assertTrue(answers.containsAll(listOf("NORTH", "THORN", "THROW", "OTHER", "THEN")))
        assertFalse("NORTHWEST" in answers)
        assertTrue(answers.all { canMake(it, "NORTHWEST", 'H') && it.length >= MIN_WORD_LENGTH })
        assertEquals(answers.size, answers.toSet().size)
    }

    @Test fun randomPuzzlesAreWellFormed() {
        val dictionary = Dictionary(files, Spelling.BRITISH)
        val random = Random(42)
        for (difficulty in Difficulty.entries) {
            repeat(5) {
                val p = dictionary.randomPuzzle(difficulty, random)
                assertEquals(p.word.toList().sorted(), p.letters.toList().sorted())
                assertTrue(p.validWords.isNotEmpty())
                assertTrue(p.validWords.all { canMake(it, p.word, p.centre) })
            }
        }
    }

    @Test fun harderPuzzlesHaveMoreWords() {
        val dictionary = Dictionary(files, Spelling.BRITISH)
        val random = Random(7)
        fun average(d: Difficulty) = (1..6).map { dictionary.randomPuzzle(d, random).answers.size }.average()
        assertTrue(average(Difficulty.EASY) < average(Difficulty.MEDIUM))
        assertTrue(average(Difficulty.MEDIUM) < average(Difficulty.HARD))
    }

    @Test fun americanSpellingUsesAmericanWords() {
        val us = Dictionary(files, Spelling.AMERICAN).nineLetterWords.map { it.word }.toSet()
        val uk = Dictionary(files, Spelling.BRITISH).nineLetterWords.map { it.word }.toSet()
        assertTrue((us - uk).isNotEmpty())
        assertTrue((uk - us).isNotEmpty())
    }
}
