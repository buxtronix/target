package net.cactii.target.game

/** Minimum length of an answer. */
const val MIN_WORD_LENGTH = 4

/**
 * One puzzle: a nine-letter [word], its letters as laid out in the grid
 * ([letters], with the centre letter at index 4), and every other word that can
 * be made from them ([validWords], not including the nine-letter word).
 */
data class Puzzle(
    val word: String,
    val letters: String,
    val validWords: List<String>,
) {
    init {
        require(word.length == 9 && letters.length == 9) { "Puzzle needs nine letters" }
    }

    val centre: Char get() = letters[4]

    /** Every accepted answer, including the nine-letter word. */
    val answers: Set<String> by lazy { validWords.toSet() + word }

    val goodTarget: Int get() = answers.size / 2
    val veryGoodTarget: Int get() = answers.size * 3 / 4
    val excellentTarget: Int get() = answers.size

    /** The same puzzle with the eight outer letters rearranged. */
    fun shuffled(random: kotlin.random.Random = kotlin.random.Random): Puzzle {
        val outer = letters.filterIndexed { i, _ -> i != 4 }.toList().shuffled(random)
        val laidOut = outer.take(4) + centre + outer.drop(4)
        return copy(letters = laidOut.joinToString(""))
    }
}

/** Whether [word] can be spelt from [letters], using each at most once, and contains [centre]. */
fun canMake(word: String, letters: String, centre: Char): Boolean {
    if (centre !in word) return false
    val available = letters.groupingBy { it }.eachCount().toMutableMap()
    for (c in word) {
        val left = available[c] ?: return false
        if (left == 0) return false
        available[c] = left - 1
    }
    return true
}

/** The state of a game in progress or finished. Times are in milliseconds. */
data class GameState(
    val puzzle: Puzzle,
    val playerWords: List<String> = emptyList(),
    val finished: Boolean = false,
    val timed: Boolean = false,
    val totalMs: Long = 0,
    val remainingMs: Long = 0,
) {
    fun isCorrect(word: String) = word in puzzle.answers

    val correctCount: Int get() = playerWords.count(::isCorrect)

    val complete: Boolean get() = correctCount >= puzzle.answers.size

    /** Answers the player didn't find: the nine-letter word first, then the rest in dictionary order. */
    val missedWords: List<String>
        get() {
            val found = playerWords.toSet()
            val missed = mutableListOf<String>()
            if (puzzle.word !in found) missed += puzzle.word
            puzzle.validWords.filterTo(missed) { it !in found && it != puzzle.word }
            return missed
        }

    /** The rating earned so far, or null below "Good". */
    val rating: Rating?
        get() = when {
            correctCount >= puzzle.excellentTarget -> Rating.EXCELLENT
            correctCount >= puzzle.veryGoodTarget -> Rating.VERY_GOOD
            correctCount >= puzzle.goodTarget -> Rating.GOOD
            else -> null
        }

    companion object {
        /** A new game; timed games get four seconds per possible word. */
        fun start(puzzle: Puzzle, timed: Boolean): GameState {
            val limit = if (timed) puzzle.validWords.size * 4_000L else 0L
            return GameState(puzzle, timed = timed, totalMs = limit, remainingMs = limit)
        }
    }
}

enum class Rating(val label: String) { GOOD("Good"), VERY_GOOD("Very good"), EXCELLENT("Excellent") }

sealed interface SubmitResult {
    data object TooShort : SubmitResult
    data class MissingCentre(val centre: Char) : SubmitResult
    data object AlreadyHave : SubmitResult
    /** A correct word; [bonusMs] is the time added in a timed game. */
    data class Good(val bonusMs: Long) : SubmitResult
    data object Unknown : SubmitResult
    data object Complete : SubmitResult
}

/** Correct words in timed games earn five seconds per letter. */
fun bonusFor(word: String): Long = word.length * 5_000L

/**
 * Submits a word. Words that break the rules are rejected without changing the
 * game; any other word is added to the player's list, marked right or wrong.
 */
fun GameState.submit(word: String): Pair<GameState, SubmitResult> {
    if (finished) return this to SubmitResult.Unknown
    when {
        word.length < MIN_WORD_LENGTH -> return this to SubmitResult.TooShort
        puzzle.centre !in word -> return this to SubmitResult.MissingCentre(puzzle.centre)
        word in playerWords -> return this to SubmitResult.AlreadyHave
    }
    var next = copy(playerWords = playerWords + word)
    if (!next.isCorrect(word)) return next to SubmitResult.Unknown
    if (next.complete) return next.copy(finished = true) to SubmitResult.Complete
    var bonus = 0L
    if (timed && remainingMs > 0) {
        bonus = bonusFor(word)
        val remaining = remainingMs + bonus
        next = next.copy(remainingMs = remaining, totalMs = maxOf(totalMs, remaining))
    }
    return next to SubmitResult.Good(bonus)
}

/** Advances the clock of a timed game; the game finishes when time runs out. */
fun GameState.tick(elapsedMs: Long): GameState {
    if (!timed || finished) return this
    val remaining = (remainingMs - elapsedMs).coerceAtLeast(0)
    return copy(remainingMs = remaining, finished = remaining == 0L)
}
