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
    /** Active play time, or null if unknown (games from before times were kept). */
    val activeMs: Long? = null,
    /** Active time when the first word was found. */
    val firstWordMs: Long? = null,
    /** Active time when each goal was reached; null where unknown. */
    val goalMs: List<Long?> = emptyList(),
    /** Active time when the nine-letter word was found. */
    val nineMs: Long? = null,
    /** When the nine-letter word was found ("" if not, or unknown). */
    val nineDate: String = "",
) {
    /** Any word found, counted or bonus. A record can exist before then, to keep its time. */
    val hasWords: Boolean get() = found > 0 || bonus > 0

    /** The share of the answers found, 0 to 1. */
    val share: Double get() = if (size == 0) 0.0 else found.toDouble() / size

    /** The first word was found on the puzzle's own day. */
    val playedOnDay: Boolean get() = puzzleDate != null && firstPlayed == puzzleDate

    /** Goal [index] (0 = the first) was reached on the puzzle's own day. */
    fun goalOnDay(index: Int): Boolean = puzzleDate != null && goalDates.getOrNull(index) == puzzleDate

    /** The nine-letter word was found on the puzzle's own day. */
    val nineOnDay: Boolean get() = puzzleDate != null && nineDate == puzzleDate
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
    /** Time to each goal, from games whose times are known. */
    val goalTimes: List<GoalTime> = emptyList(),
    /** Typical time to the first goal lately, against before. */
    val trend: Trend? = null,
)

/** Time to reach one goal: [typicalMs] is the median. */
data class GoalTime(val name: String, val games: Int, val typicalMs: Long?, val bestMs: Long?)

/** Typical (median) time to the first goal in the last [games] games, and in the [games] before them. */
data class Trend(val games: Int, val recentMs: Long, val earlierMs: Long)

/** Stats for random puzzles of one word count. */
data class BandStats(
    val difficulty: Difficulty,
    val played: Int,
    val averageShare: Double,
    val bestShare: Double,
    val timedPlayed: Int,
    /** The most words found in one timed game. */
    val timedMostWords: Int,
    /** Time to the first goal (untimed games, whose times are known). */
    val firstGoal: GoalTime? = null,
)

/** Records across every kind of game. */
data class Records(
    val wordsFound: Int,
    val nineLetterWords: Int,
    val bonusWords: Int,
)

data class StatsSummary(
    val daily: KindStats,
    val smh: KindStats,
    val random: List<BandStats>,
    val records: Records,
    /** The earliest date recorded, or null with nothing recorded. */
    val since: String?,
    val dailyStreaks: StreakSummary? = null,
    val smhStreaks: StreakSummary? = null,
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
    fun record(previous: GameRecord?, game: GameState, today: String, elapsedMs: Long? = null): GameRecord? {
        if (previous?.frozen == true) return previous
        val words = hasWords(game)
        // A game with no words yet is only recorded to keep its time.
        if (!words && previous == null && (elapsedMs ?: 0) < 1_000) return null
        val puzzle = game.puzzle
        val targets = puzzle.targets
        val reached = targets.count { game.correctCount >= it.words }
        val hadWords = previous?.hasWords == true
        val dates = if (!words) emptyList() else
            previous?.goalDates.orEmpty().take(reached).let { kept -> kept + List(reached - kept.size) { today } }
        // A game's time is only known if it was counted from the start.
        val known = previous == null || previous.activeMs != null
        val now = if (known) elapsedMs else null
        val goalTimes = previous?.goalMs.orEmpty().take(reached).let { kept -> kept + List(reached - kept.size) { now } }
        val nine = game.nineLetterFound.isNotEmpty()
        val next = GameRecord(
            key = key(puzzle),
            kind = kind(puzzle),
            puzzleDate = puzzleDate(puzzle),
            size = puzzle.answers.size,
            found = game.correctCount,
            goalNames = targets.map { it.label },
            goalsReached = maxOf(reached, previous?.goalsReached ?: 0),
            nineLetter = nine,
            bonus = game.bonusFound.size,
            timed = game.timed,
            finished = game.finished,
            longest = longest(game),
            firstPlayed = when {
                hadWords -> previous!!.firstPlayed
                words -> today
                else -> ""
            },
            goalDates = if (previous != null && previous.goalDates.size > dates.size) previous.goalDates else dates,
            lastPlayed = previous?.lastPlayed ?: today,
            activeMs = if (known) (elapsedMs ?: previous?.activeMs) else null,
            firstWordMs = if (hadWords) previous!!.firstWordMs else if (words) now else null,
            // No known goal times at all is stored as none, which is how the file reads it back.
            goalMs = (if (previous != null && previous.goalMs.size > goalTimes.size) previous.goalMs else goalTimes)
                .takeUnless { times -> times.all { it == null } }.orEmpty(),
            nineMs = previous?.nineMs ?: if (nine && previous?.nineLetter != true) now else null,
            // Only known if found since dates were kept; a record that already had it stays unknown.
            nineDate = previous?.nineDate?.takeIf { it.isNotEmpty() || previous.nineLetter }
                ?: if (nine) today else "",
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
        return if (known) record else record.copy(firstPlayed = "", goalDates = record.goalDates.map { "" }, nineDate = "")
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
                "active" to r.activeMs?.toString().orEmpty(),
                "firstms" to r.firstWordMs?.toString().orEmpty(),
                "goalms" to r.goalMs.joinToString("|") { it?.toString().orEmpty() },
                "ninems" to r.nineMs?.toString().orEmpty(),
                "ninedate" to clean(r.nineDate),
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
                    activeMs = f["active"]?.toLongOrNull(),
                    firstWordMs = f["firstms"]?.toLongOrNull(),
                    goalMs = f["goalms"].orEmpty().let { v -> if (v.isEmpty()) emptyList() else v.split('|').map { it.toLongOrNull() } },
                    nineMs = f["ninems"]?.toLongOrNull(),
                    nineDate = f["ninedate"].orEmpty(),
                )
            }.getOrNull()
        }
    }

    // ---- Summary ----

    /** Earlier timed games needed to reach a goal before beating the best time is celebrated. */
    const val BEST_TIME_AFTER = 3

    /** The fastest earlier time to one goal, from [games] games that reached it with a known time. */
    data class BestTime(val ms: Long, val games: Int)

    /**
     * For each goal (by index), the fastest time to it in other games like
     * [puzzle]: the same kind, and for random puzzles the same word count
     * (a bigger puzzle naturally takes longer). Restarted games don't count.
     */
    fun bestGoalTimes(records: Collection<GameRecord>, puzzle: Puzzle): Map<Int, BestTime> {
        val kind = kind(puzzle)
        val key = key(puzzle)
        val band = Difficulty.entries.firstOrNull { puzzle.answers.size in it.range } ?: Difficulty.HARD
        val alike = records.filter { r ->
            r.kind == kind && r.key != key && !r.frozen &&
                (kind != GameKind.RANDOM || (Difficulty.entries.firstOrNull { r.size in it.range } ?: Difficulty.HARD) == band)
        }
        val goals = alike.maxOfOrNull { it.goalMs.size } ?: 0
        return (0 until goals).mapNotNull { i ->
            val times = alike.mapNotNull { it.goalMs.getOrNull(i) }
            times.minOrNull()?.let { i to BestTime(it, times.size) }
        }.toMap()
    }

    /** Games in a trend comparison: the latest this many, against the same number before. */
    const val TREND_GAMES = 10

    fun summary(all: Collection<GameRecord>): StatsSummary {
        // A record with no words only holds time spent on a game not yet played.
        val records = all.filter { it.hasWords }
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
                    firstGoal = goalTime(band, 0, "Good"),
                )
            },
            records = Records(
                wordsFound = records.sumOf { it.found },
                nineLetterWords = records.count { it.nineLetter },
                bonusWords = records.sumOf { it.bonus },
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
            goalTimes = names.indices.map { i -> goalTime(games, i, names[i]) },
            trend = trend(games),
        )
    }

    private fun goalTime(games: List<GameRecord>, index: Int, name: String): GoalTime {
        val times = games.mapNotNull { it.goalMs.getOrNull(index) }
        return GoalTime(name, times.size, median(times), times.minOrNull())
    }

    /** Needs at least a few games in each half to say anything. */
    private fun trend(games: List<GameRecord>): Trend? {
        val timed = games.filter { it.goalMs.getOrNull(0) != null }
            .sortedBy { it.puzzleDate ?: it.lastPlayed }
            .map { it.goalMs[0]!! }
        val recent = timed.takeLast(TREND_GAMES)
        val earlier = timed.dropLast(TREND_GAMES).takeLast(TREND_GAMES)
        if (recent.size < 3 || earlier.size < 3) return null
        return Trend(TREND_GAMES, median(recent)!!, median(earlier)!!)
    }

    fun median(values: List<Long>): Long? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    }

    /** "3:05", or "1:02:05" past an hour. */
    fun formatTime(ms: Long): String {
        val total = ms / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val sec = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }

    /** The time to share with a result: to the highest goal reached, or the whole time if none. */
    fun shareTime(r: GameRecord): Long? =
        if (r.goalsReached > 0) r.goalMs.getOrNull(r.goalsReached - 1) else r.activeMs

    /** "Good in 3:05 · Very good in 9:40 · 14:20 in all", or null if the times aren't known. */
    fun timeLine(r: GameRecord): String? {
        val active = r.activeMs ?: return null
        val times = r.goalNames.indices.mapNotNull { i -> r.goalMs.getOrNull(i)?.let { i to it } }
        val goals = times.map { (i, ms) -> "${r.goalNames[i]} in ${formatTime(ms)}" }
        // Ending on the last goal reached: the total would only repeat its time.
        val total = if (times.lastOrNull()?.second?.let { formatTime(it) == formatTime(active) } == true) null else "${formatTime(active)} in all"
        return (goals + listOfNotNull(total)).joinToString(" · ")
    }
}
