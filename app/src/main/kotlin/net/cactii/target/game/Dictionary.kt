package net.cactii.target.game

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import kotlin.random.Random

enum class Spelling(val prefValue: String, val label: String) {
    BRITISH("0", "British"),
    AMERICAN("1", "American");

    companion object {
        /** "2" (never chosen) and anything unknown fall back to British, as before. */
        fun fromPref(value: String?) = entries.firstOrNull { it.prefValue == value } ?: BRITISH
    }
}

/** Opens one of the bundled word files by its raw resource name, e.g. "words_common_a". */
fun interface WordFiles {
    fun open(name: String): InputStream
}

/** A nine-letter word and, for each of its letters, roughly how many answers it gives as the centre letter. */
class NineLetterRecord(val word: String, private val counts: IntArray) {
    fun countFor(index: Int) = counts[index]
}

/** The difficulty bands offered when starting a random game. */
enum class Difficulty(val label: String, val range: IntRange) {
    EASY("1–30", 1..30),
    MEDIUM("30–75", 31..75),
    HARD("75+", 76..500),
}

class Dictionary(private val files: WordFiles, private val spelling: Spelling) {

    /** All nine-letter words for this spelling. */
    val nineLetterWords: List<NineLetterRecord> by lazy {
        val regional = if (spelling == Spelling.AMERICAN) "nineletterwords_us" else "nineletterwords_uk"
        readNineLetterWords("nineletterwords_common") + readNineLetterWords(regional)
    }

    private val regionalWords = if (spelling == Spelling.AMERICAN) "words_us" else "words_uk"
    private val regionalBonus = if (spelling == Spelling.AMERICAN) "bonus_us" else "bonus_uk"

    /** The other spelling, whose own words this dictionary rejects. */
    val otherSpelling: Spelling get() = if (spelling == Spelling.AMERICAN) Spelling.BRITISH else Spelling.AMERICAN

    // The other spelling's own words (counted and bonus), to explain why one is rejected.
    private val otherSpellingWords: Set<String> by lazy {
        val suffix = if (otherSpelling == Spelling.AMERICAN) "us" else "uk"
        listOf("words_$suffix", "bonus_$suffix").flatMapTo(HashSet()) { name ->
            files.open(name).bufferedReader().useLines { lines -> lines.map(String::trim).filter(String::isNotEmpty).toList() }
        }
    }

    /** True if [word] is a word only in the other spelling, e.g. COLOR for British. */
    fun isOtherSpelling(word: String): Boolean = word in otherSpellingWords

    // Each record is the nine-letter word in ASCII, followed by nine bytes: for
    // each letter, the number of answers with that letter in the centre (capped at 255).
    private fun readNineLetterWords(name: String): List<NineLetterRecord> {
        val records = mutableListOf<NineLetterRecord>()
        DataInputStream(files.open(name).buffered()).use { input ->
            val word = ByteArray(9)
            val counts = ByteArray(9)
            while (true) {
                try {
                    input.readFully(word)
                    input.readFully(counts)
                } catch (e: EOFException) {
                    break
                }
                records += NineLetterRecord(
                    String(word, Charsets.US_ASCII),
                    IntArray(9) { counts[it].toInt() and 0xFF },
                )
            }
        }
        return records
    }

    /** Every word other than [word] itself that can be made from its letters around [centre]. */
    fun answersFor(word: String, centre: Char): List<String> {
        val found = LinkedHashSet<String>()
        // Common words are split into a file per first letter, so only the
        // files for letters in the puzzle need searching.
        for (letter in word.toSet().sorted()) {
            if (letter !in 'A'..'Z') continue
            readMatching("words_common_${letter.lowercaseChar()}", word, centre, found)
        }
        readMatching(regionalWords, word, centre, found)
        found.remove(word)
        return found.toList()
    }

    /** Rarer words (not counted, but accepted as bonus words) that can be made from [word]'s letters around [centre]. */
    fun bonusFor(word: String, centre: Char): List<String> {
        val found = LinkedHashSet<String>()
        readMatching("bonus_common", word, centre, found)
        readMatching(regionalBonus, word, centre, found)
        found.remove(word)
        return found.toList()
    }

    /**
     * [puzzle] with its bonus words: every word this dictionary accepts on its
     * grid that isn't one of its counted answers. For a newspaper puzzle that
     * includes words its own list leaves out.
     */
    fun withBonus(puzzle: Puzzle): Puzzle {
        val word = puzzle.word
        val centre = puzzle.centre
        val all = answersFor(word, centre) + bonusFor(word, centre)
        return puzzle.copy(bonusWords = all.toSet() - puzzle.answers)
    }

    private fun readMatching(name: String, word: String, centre: Char, into: MutableSet<String>) {
        files.open(name).bufferedReader().useLines { lines ->
            lines.map(String::trim)
                .filter { it.length >= MIN_WORD_LENGTH && canMake(it, word, centre) }
                .forEach { into += it }
        }
    }

    /**
     * Picks a random puzzle whose centre letter gives roughly [difficulty]'s
     * number of answers, then works out all of them.
     */
    fun randomPuzzle(difficulty: Difficulty, random: Random = Random): Puzzle {
        val words = nineLetterWords
        var record = words.first()
        var centreIndex: Int? = null
        for (attempt in 0 until 200) {
            record = words.random(random)
            val candidates = (0 until 9).filter { record.countFor(it) in difficulty.range }
            if (candidates.isNotEmpty()) {
                centreIndex = candidates.random(random)
                break
            }
        }
        // In the unlikely case nothing fits, any centre letter will do.
        val index = centreIndex ?: random.nextInt(9)
        val word = record.word
        val centre = word[index]
        val outer = (word.substring(0, index) + word.substring(index + 1)).toList().shuffled(random)
        val letters = (outer.take(4) + centre + outer.drop(4)).joinToString("")
        return withBonus(Puzzle(word, letters, answersFor(word, centre)))
    }
}
