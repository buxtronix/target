package net.cactii.target.game

/** Minimum length of an answer. */
const val MIN_WORD_LENGTH = 4

/** A score to aim for, e.g. "Good: 20 words". */
data class Target(val label: String, val words: Int)

/**
 * One puzzle: a nine-letter [word], its letters as laid out in the grid
 * ([letters], with the centre letter at index 4), and every other word that can
 * be made from them ([validWords], not including [word]; it may include a
 * second nine-letter word).
 *
 * Newspaper puzzles carry their own [customTargets] and the [date] they were
 * published (yyyy-MM-dd). Built-in daily puzzles carry their [source] (see
 * [DailyId]). Random puzzles have none of these.
 *
 * [bonusWords] are rarer words the grid also makes: accepted, but not counted
 * towards the goals. They aren't saved; [Dictionary.withBonus] works them out
 * whenever a game is loaded.
 */
data class Puzzle(
    val word: String,
    val letters: String,
    val validWords: List<String>,
    val customTargets: List<Target>? = null,
    val date: String? = null,
    val source: String? = null,
    val bonusWords: Set<String> = emptySet(),
) {
    init {
        require(word.length == 9 && letters.length == 9) { "Puzzle needs nine letters" }
    }

    val centre: Char get() = letters[4]

    /** Whether [word] is long enough and uses the centre letter, so Submit should light up. */
    fun readyToSubmit(word: String): Boolean = word.length >= MIN_WORD_LENGTH && centre in word

    /** A random puzzle: neither a newspaper nor a built-in daily puzzle. */
    val isRandom: Boolean get() = date == null && source == null

    /** Every accepted answer, including the nine-letter word. */
    val answers: Set<String> by lazy { validWords.toSet() + word }

    /** The targets to show, lowest first: the newspaper's own, or half, three quarters and all. */
    val targets: List<Target>
        get() = customTargets ?: listOf(
            Target("Good", answers.size / 2),
            Target("Very good", answers.size * 3 / 4),
            Target("Excellent", answers.size),
        )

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

    /** At least one word has been entered. A game opened but not played isn't counted as started. */
    val started: Boolean get() = playerWords.isNotEmpty() || finished

    /** A rarer word: accepted, but not counted. */
    fun isBonus(word: String) = word in puzzle.bonusWords && word !in puzzle.answers

    /** The nine-letter answers the player found (some puzzles have more than one). */
    val nineLetterFound: List<String> get() = playerWords.filter { it.length == 9 && isCorrect(it) }

    /** The nine-letter answers not found: the puzzle's word first, then any others. */
    val nineLetterMissed: List<String>
        get() = (listOf(puzzle.word) + puzzle.validWords.filter { it.length == 9 }).distinct()
            .filter { it !in playerWords }

    /** Counted answers found; bonus words aren't included. */
    val correctCount: Int get() = playerWords.count(::isCorrect)

    /** Bonus words found, in the order found. */
    val bonusFound: List<String> get() = playerWords.filter(::isBonus)

    /**
     * For each goal in [Puzzle.targets], how many bonus words were found while
     * it was the goal being worked towards. Bonus words never move a goal on;
     * this just shows them against the goal they were found during.
     */
    val bonusPerGoal: List<Int>
        get() {
            val targets = puzzle.targets
            val perGoal = IntArray(targets.size)
            if (targets.isEmpty()) return emptyList()
            var counted = 0
            for (word in playerWords) {
                when {
                    isCorrect(word) -> counted++
                    isBonus(word) -> {
                        val goal = targets.indexOfFirst { counted < it.words }.takeIf { it >= 0 } ?: targets.lastIndex
                        perGoal[goal]++
                    }
                }
            }
            return perGoal.toList()
        }

    /** Bonus words the player didn't find, in dictionary order. */
    val missedBonus: List<String>
        get() {
            val found = playerWords.toSet()
            return puzzle.bonusWords.filter { it !in found && it !in puzzle.answers }.sorted()
        }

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

    /** The highest target reached so far, or null if none yet. */
    val rating: Target?
        get() = puzzle.targets.lastOrNull { correctCount >= it.words }

    companion object {
        /** A new game; timed games get four seconds per possible word. */
        fun start(puzzle: Puzzle, timed: Boolean): GameState {
            val limit = if (timed) puzzle.validWords.size * 4_000L else 0L
            return GameState(puzzle, timed = timed, totalMs = limit, remainingMs = limit)
        }
    }
}

sealed interface SubmitResult {
    data object TooShort : SubmitResult
    data class MissingCentre(val centre: Char) : SubmitResult
    data object AlreadyHave : SubmitResult
    /** A correct word; [bonusMs] is the time added in a timed game. */
    data class Good(val bonusMs: Long) : SubmitResult
    /** A bonus word: accepted, not counted; still earns time in a timed game. */
    data class Bonus(val bonusMs: Long) : SubmitResult
    data object Unknown : SubmitResult
    data object Complete : SubmitResult
}

/** Correct and bonus words in timed games earn five seconds per letter. */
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
    val counted = next.isCorrect(word)
    if (!counted && !next.isBonus(word)) return next to SubmitResult.Unknown
    if (next.complete) return next.copy(finished = true) to SubmitResult.Complete
    var bonus = 0L
    if (timed && remainingMs > 0) {
        bonus = bonusFor(word)
        val remaining = remainingMs + bonus
        next = next.copy(remainingMs = remaining, totalMs = maxOf(totalMs, remaining))
    }
    return next to if (counted) SubmitResult.Good(bonus) else SubmitResult.Bonus(bonus)
}

/** Advances the clock of a timed game; the game finishes when time runs out. */
fun GameState.tick(elapsedMs: Long): GameState {
    if (!timed || finished) return this
    val remaining = (remainingMs - elapsedMs).coerceAtLeast(0)
    return copy(remainingMs = remaining, finished = remaining == 0L)
}
