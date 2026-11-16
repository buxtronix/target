package net.cactii.target.game

/** The kinds of puzzle stats are kept for. */
enum class GameKind(val prefix: String) {
    DAILY("daily"),
    SMH("smh"),
    RANDOM("random"),
}

/**
 * One game's result, as recorded for stats and streaks. Updated as the game
 * is played, not only when finished: most daily games are never flagged.
 *
 * Dates are the player's local dates (yyyy-MM-dd); an empty date is unknown
 * (records made from games saved before stats were kept).
 */
data class GameRecord(
    val key: String,
    val kind: GameKind,
    /** The puzzle's own day, for daily and newspaper puzzles. */
    val puzzleDate: String?,
    /** Counted answers. */
    val size: Int,
    /** Counted answers found. */
    val found: Int,
    /** The puzzle's goal names, lowest first. */
    val goalNames: List<String>,
    /** How many of the goals were reached. */
    val goalsReached: Int,
    val nineLetter: Boolean,
    val bonus: Int,
    val timed: Boolean,
    val finished: Boolean,
    /** The longest counted word found. */
    val longest: String,
    /** When the first word was found. */
    val firstPlayed: String,
    /** When each goal was first reached: index 0 is the first goal. */
    val goalDates: List<String>,
    val lastPlayed: String,
    /** The puzzle was restarted: only the first attempt counts, so this stays as it was. */
    val frozen: Boolean = false,
) {
    /** The share of the answers found, 0 to 1. */
    val share: Double get() = if (size == 0) 0.0 else found.toDouble() / size

    /** The first word was found on the puzzle's own day. */
    val playedOnDay: Boolean get() = puzzleDate != null && firstPlayed == puzzleDate

    /** Goal [index] (0 = the first) was reached on the puzzle's own day. */
    fun goalOnDay(index: Int): Boolean = puzzleDate != null && goalDates.getOrNull(index) == puzzleDate
}

/** Stats for the daily or newspaper puzzles. */
data class KindStats(
    val played: Int,
    /** How many games ended below the first goal, then at each goal, with the goal's name ("" for below). */
    val distribution: List<Pair<String, Int>>,
    val averageShare: Double,
    /** Games in which the nine-letter word was found. */
    val nineLetter: Int,
    val best: GameRecord?,
)

/** Stats for random puzzles of one word count. */
data class BandStats(
    val difficulty: Difficulty,
    val played: Int,
    val averageShare: Double,
    val bestShare: Double,
    val timedPlayed: Int,
    /** The most words found in one timed game. */
    val timedMostWords: Int,
)

/** Records across every kind of game. */
data class Records(
    val wordsFound: Int,
    val nineLetterWords: Int,
    val bonusWords: Int,
    val longest: String?,
)

data class StatsSummary(
    val daily: KindStats,
    val smh: KindStats,
    val random: List<BandStats>,
    val records: Records,
    /** The earliest date recorded, or null with nothing recorded. */
    val since: String?,
)

object Stats {
    /** The default goal names, used for a kind with no games yet. */
    private val DEFAULT_GOALS = listOf("Good", "Very good", "Excellent")

    fun kind(puzzle: Puzzle): GameKind = when {
        DailyId.parse(puzzle.source) != null -> GameKind.DAILY
        puzzle.date != null -> GameKind.SMH
        else -> GameKind.RANDOM
    }

    /**
     * The record key. A random game has no other stable identity than its
     * puzzle, so two random games of the same puzzle share a record.
     */
    fun key(puzzle: Puzzle): String = when (kind(puzzle)) {
        GameKind.DAILY -> dailyKey(DailyId.parse(puzzle.source)!!)
        GameKind.SMH -> smhKey(puzzle.date!!)
        GameKind.RANDOM -> "random:${puzzle.word}:${puzzle.centre}"
    }

    fun dailyKey(id: DailyId) = "daily:${id.number}"

    fun smhKey(date: String) = "smh:$date"

    /** The puzzle's own day, for daily and newspaper puzzles. */
    fun puzzleDate(puzzle: Puzzle): String? =
        DailyId.parse(puzzle.source)?.let { DailyPuzzles.date(it.number) } ?: puzzle.date

    private fun hasWords(game: GameState) = game.correctCount > 0 || game.bonusFound.isNotEmpty()

    private fun longest(game: GameState): String =
        game.playerWords.filter(game::isCorrect).maxWithOrNull(compareBy<String> { it.length }.thenByDescending { it }).orEmpty()

    /**
     * The record for [game] after it was played on [today], given its previous
     * record. Null for a game with no words yet. A frozen record stays as it is.
     */
    fun record(previous: GameRecord?, game: GameState, today: String): GameRecord? {
        if (previous?.frozen == true) return previous
        if (!hasWords(game)) return previous
        val puzzle = game.puzzle
        val targets = puzzle.targets
        val reached = targets.count { game.correctCount >= it.words }
        val dates = previous?.goalDates.orEmpty().take(reached).let { kept -> kept + List(reached - kept.size) { today } }
        val next = GameRecord(
            key = key(puzzle),
            kind = kind(puzzle),
            puzzleDate = puzzleDate(puzzle),
            size = puzzle.answers.size,
            found = game.correctCount,
            goalNames = targets.map { it.label },
            goalsReached = maxOf(reached, previous?.goalsReached ?: 0),
            nineLetter = game.nineLetterFound.isNotEmpty(),
            bonus = game.bonusFound.size,
            timed = game.timed,
            finished = game.finished,
            longest = longest(game),
            firstPlayed = previous?.firstPlayed ?: today,
            goalDates = if (previous != null && previous.goalDates.size > dates.size) previous.goalDates else dates,
            lastPlayed = previous?.lastPlayed ?: today,
        )
        if (previous != null && next.copy(lastPlayed = previous.lastPlayed) == previous) return previous
        return next.copy(lastPlayed = today)
    }

    /**
     * A record for a game saved before stats were kept, last played on
     * [modified]. Its dates are only known when that's the puzzle's own day.
     */
    fun seed(game: GameState, modified: String): GameRecord? {
        val record = record(null, game, modified) ?: return null
        val known = record.puzzleDate == null || record.puzzleDate == modified
        return if (known) record else record.copy(firstPlayed = "", goalDates = record.goalDates.map { "" })
    }

    /** Marks a game as restarted: its first attempt is all that counts. */
    fun freeze(record: GameRecord): GameRecord = record.copy(frozen = true)

    // ---- File format ----

    private const val HEADER = "target-stats 1"

    /** One record per line: tab-separated name=value pairs. Lists are separated by "|". */
    fun encode(records: Collection<GameRecord>): String = buildString {
        append(HEADER).append('\n')
        for (r in records.sortedBy { it.key }) {
            val fields = listOf(
                "key" to clean(r.key),
                "kind" to r.kind.prefix,
                "date" to r.puzzleDate.orEmpty(),
                "size" to r.size.toString(),
                "found" to r.found.toString(),
                "goals" to r.goalNames.joinToString("|") { clean(it) },
                "reached" to r.goalsReached.toString(),
                "nine" to (if (r.nineLetter) "1" else "0"),
                "bonus" to r.bonus.toString(),
                "timed" to (if (r.timed) "1" else "0"),
                "finished" to (if (r.finished) "1" else "0"),
                "longest" to clean(r.longest),
                "first" to clean(r.firstPlayed),
                "goaldates" to r.goalDates.joinToString("|") { clean(it) },
                "last" to clean(r.lastPlayed),
                "frozen" to (if (r.frozen) "1" else "0"),
            )
            append(fields.joinToString("\t") { (k, v) -> "$k=$v" }).append('\n')
        }
    }

    /** Values can't hold the separators; puzzle text never does, but goal names come from a web page. */
    private fun clean(value: String) = value.replace(Regex("[\t\n\r|]"), " ")

    /** Reads records; lines it can't read are skipped. */
    fun decode(text: String): List<GameRecord> {
        val lines = text.split('\n')
        if (lines.firstOrNull()?.trim() != HEADER) return emptyList()
        return lines.drop(1).filter { it.isNotBlank() }.mapNotNull { line ->
            val f = line.split('\t').mapNotNull { part ->
                val i = part.indexOf('=')
                if (i < 0) null else part.substring(0, i) to part.substring(i + 1)
            }.toMap()
            fun list(name: String) = f[name].orEmpty().let { if (it.isEmpty()) emptyList() else it.split('|') }
            runCatching {
                GameRecord(
                    key = f.getValue("key"),
                    kind = GameKind.entries.first { it.prefix == f["kind"] },
                    puzzleDate = f["date"]?.ifEmpty { null },
                    size = f.getValue("size").toInt(),
                    found = f.getValue("found").toInt(),
                    goalNames = list("goals"),
                    goalsReached = f.getValue("reached").toInt(),
                    nineLetter = f["nine"] == "1",
                    bonus = f["bonus"]?.toIntOrNull() ?: 0,
                    timed = f["timed"] == "1",
                    finished = f["finished"] == "1",
                    longest = f["longest"].orEmpty(),
                    firstPlayed = f["first"].orEmpty(),
                    goalDates = f["goaldates"].orEmpty().split('|').let { if (it == listOf("")) emptyList() else it },
                    lastPlayed = f["last"].orEmpty(),
                    frozen = f["frozen"] == "1",
                )
            }.getOrNull()
        }
    }

    // ---- Summary ----

    fun summary(records: Collection<GameRecord>): StatsSummary {
        val byKind = records.groupBy { it.kind }
        val random = byKind[GameKind.RANDOM].orEmpty()
        // A day's puzzle can't have been played before its day, so for a record whose
        // first-played date is unknown, the puzzle's date stands in for it.
        val dates = records.flatMap { listOfNotNull(it.firstPlayed, it.lastPlayed, it.puzzleDate) + it.goalDates }
            .filter { it.isNotEmpty() }
        return StatsSummary(
            daily = kindStats(byKind[GameKind.DAILY].orEmpty()),
            smh = kindStats(byKind[GameKind.SMH].orEmpty()),
            random = Difficulty.entries.map { d ->
                val band = random.filter { it.size in d.range || (d == Difficulty.HARD && it.size > d.range.last) }
                val timed = band.filter { it.timed }
                BandStats(
                    difficulty = d,
                    played = band.size,
                    averageShare = band.map { it.share }.average().takeUnless { it.isNaN() } ?: 0.0,
                    bestShare = band.maxOfOrNull { it.share } ?: 0.0,
                    timedPlayed = timed.size,
                    timedMostWords = timed.maxOfOrNull { it.found } ?: 0,
                )
            },
            records = Records(
                wordsFound = records.sumOf { it.found },
                nineLetterWords = records.count { it.nineLetter },
                bonusWords = records.sumOf { it.bonus },
                longest = records.map { it.longest }.filter { it.isNotEmpty() }
                    .maxWithOrNull(compareBy<String> { it.length }.thenByDescending { it }),
            ),
            since = dates.minOrNull(),
        )
    }

    private fun kindStats(games: List<GameRecord>): KindStats {
        // Goal names from the most recent game; puzzles of one kind normally share them.
        val names = games.maxByOrNull { it.lastPlayed }?.goalNames?.takeIf { it.isNotEmpty() } ?: DEFAULT_GOALS
        val counts = IntArray(names.size + 1)
        for (g in games) counts[g.goalsReached.coerceIn(0, names.size)]++
        return KindStats(
            played = games.size,
            distribution = (listOf("") + names).zip(counts.toList()),
            averageShare = games.map { it.share }.average().takeUnless { it.isNaN() } ?: 0.0,
            nineLetter = games.count { it.nineLetter },
            best = games.maxWithOrNull(compareBy<GameRecord> { it.share }.thenBy { it.found }),
        )
    }
}
