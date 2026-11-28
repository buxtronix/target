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

    private fun recordCount(name: String): Int {
        val bytes = File("src/main/res/raw/$name").length().toInt()
        assertEquals("$name holds whole 18-byte records", 0, bytes % 18)
        return bytes / 18
    }

    /** Every answer word for a spelling, straight from the files. */
    private fun allAnswers(spelling: Spelling): Set<String> {
        val regional = if (spelling == Spelling.AMERICAN) "words_us" else "words_uk"
        val names = ('a'..'z').map { "words_common_$it" } + regional
        return names.flatMap { files.open(it).bufferedReader().readLines() }.map(String::trim).filter(String::isNotEmpty).toSet()
    }

    @Test fun knowsTheOtherSpellingsWords() {
        val british = Dictionary(files, Spelling.BRITISH)
        val american = Dictionary(files, Spelling.AMERICAN)
        assertTrue(british.isOtherSpelling("COLOR"))
        assertFalse(british.isOtherSpelling("COLOUR"))
        assertTrue(american.isOtherSpelling("COLOUR"))
        assertFalse(american.isOtherSpelling("COLOR"))
        // Words in both spellings, and words in neither, aren't "the other spelling".
        assertFalse(british.isOtherSpelling("THRONE"))
        assertFalse(british.isOtherSpelling("XQZWV"))
        assertEquals(Spelling.AMERICAN, british.otherSpelling)
    }

    @Test fun readsEveryNineLetterWord() {
        val british = Dictionary(files, Spelling.BRITISH).nineLetterWords
        val american = Dictionary(files, Spelling.AMERICAN).nineLetterWords
        val common = recordCount("nineletterwords_common")
        assertEquals(common + recordCount("nineletterwords_uk"), british.size)
        assertEquals(common + recordCount("nineletterwords_us"), american.size)
        // Plenty of puzzles to choose from.
        assertTrue(common > 5_000)
        assertTrue(british.all { r -> r.word.length == 9 && r.word.all { it in 'A'..'Z' } })
        // Counts are unsigned bytes; the old Java code read values over 127 as negative.
        assertTrue(british.any { r -> (0 until 9).any { r.countFor(it) > 127 } })
    }

    @Test fun storedCountsMatchTheAnswersFound() {
        // The generator works the counts out from the word lists; check a sample
        // against what the game itself finds (counts are capped at 255). Shared
        // records are counted with British spelling, so for American spelling
        // only its own records are checked.
        val britishWords = Dictionary(files, Spelling.BRITISH).nineLetterWords.map { it.word }.toSet()
        for (spelling in Spelling.entries) {
            val dictionary = Dictionary(files, spelling)
            val records = dictionary.nineLetterWords.filter { spelling == Spelling.BRITISH || it.word !in britishWords }
            assertTrue(records.isNotEmpty())
            val random = Random(spelling.ordinal + 1)
            repeat(25) {
                val r = records.random(random)
                val i = random.nextInt(9)
                val expected = dictionary.answersFor(r.word, r.word[i]).size.coerceAtMost(255)
                assertEquals("${r.word} with ${r.word[i]} in the centre", expected, r.countFor(i))
            }
        }
    }

    @Test fun answersFollowTheGameRules() {
        for (spelling in Spelling.entries) {
            val words = allAnswers(spelling)
            assertTrue(words.size > 40_000)
            assertTrue(words.all { w -> w.length in MIN_WORD_LENGTH..9 && w.all { it in 'A'..'Z' } })
            // Noun plurals are left out...
            for (w in listOf("THORNS", "THRONES", "CATS", "TOWNS")) {
                assertFalse("$w shouldn't be an answer", w in words)
            }
            // ...but -s verb forms, words that simply end in s, and words on
            // the include list are kept.
            for (w in listOf(
                "RUNS", "THROWS", "GOES", "WALKS",
                "NEWS", "LENS", "GLASS", "SPECIES", "THUS", "BASIS", "MEASLES", "SCISSORS",
                "BLUES", "MANNERS", "CUSTOMS",
            )) {
                assertTrue("$w should be an answer", w in words)
            }
            // No abbreviations, proper nouns or words on the blocklist.
            for (w in listOf("NASA", "PARIS", "TWAT", "WANKER")) assertFalse(w in words)
        }
    }

    @Test fun britishAndAmericanSpellings() {
        val uk = allAnswers(Spelling.BRITISH)
        val us = allAnswers(Spelling.AMERICAN)
        assertTrue("COLOUR" in uk && "COLOUR" !in us)
        assertTrue("COLOR" in us && "COLOR" !in uk)
        // British uses -ise spellings, not the Oxford -ize ones...
        for (w in listOf("REALISE", "ORGANISE", "REALISED")) assertTrue(w in uk && w !in us)
        for (w in listOf("REALIZE", "ORGANIZE", "REALIZED")) assertTrue(w in us && w !in uk)
        // ...but words that are always spelt with z stay.
        for (w in listOf("SIZE", "PRIZE", "SEIZE", "CAPSIZE", "MAIZE")) assertTrue(w in uk && w in us)
        // British BUSES is only a plural; in American spelling it's also a verb.
        assertTrue("BUSES" !in uk && "BUSES" in us)
        assertTrue("ARSE" in uk)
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

    @Test fun bonusWordsAreRarerWordsOnTheSameGrid() {
        val dictionary = Dictionary(files, Spelling.BRITISH)
        val puzzle = dictionary.randomPuzzle(Difficulty.MEDIUM, Random(3))
        assertTrue(puzzle.bonusWords.isNotEmpty())
        assertTrue("bonus words never overlap the counted answers", puzzle.bonusWords.none { it in puzzle.answers })
        assertTrue(puzzle.bonusWords.all { it.length >= MIN_WORD_LENGTH && canMake(it, puzzle.letters, puzzle.centre) })
        // A newspaper-style puzzle with a short list of its own: our other words become bonus words.
        val own = Puzzle(puzzle.word, puzzle.letters, puzzle.validWords.take(3), customTargets = listOf(Target("Good", 2)))
        val withBonus = dictionary.withBonus(own)
        assertTrue(puzzle.validWords.drop(3).all { it in withBonus.bonusWords })
        assertTrue(withBonus.bonusWords.none { it in own.answers })
    }
}
