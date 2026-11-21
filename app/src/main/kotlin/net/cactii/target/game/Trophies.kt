package net.cactii.target.game

/** A trophy's level. */
enum class Tier(val label: String) {
    NONE("None"),
    BRONZE("Bronze"),
    SILVER("Silver"),
    GOLD("Gold"),
    PLATINUM("Platinum"),
}

/**
 * A trophy: its [story] (a line in its spirit, for the details), what it
 * [counts], the [unit] it counts in ("740 more words"), and the value needed
 * for each tier, Bronze to Platinum. A [streak] trophy counts a streak's length.
 */
enum class Trophy(
    val title: String,
    val story: String,
    val counts: String,
    val unit: String,
    val thresholds: List<Int>,
    val streak: Boolean = false,
) {
    WORDSMITH("Wordsmith", "Words, words, words – found overall", "Words found", "words", listOf(100, 1_000, 5_000, 25_000)),
    NINE_LETTER(
        "Nine-letter hunter", "Filling the grid – nine-letter words found",
        "Games where you found the nine-letter word", "nine-letter words", listOf(5, 25, 100, 365),
    ),
    REGULAR(
        "Regular", "Same time tomorrow? Dailies played on the day",
        "Days you played a daily or SMH puzzle on its own day", "days", listOf(7, 30, 100, 365),
    ),
    STREAKER(
        "Streaker", "Don't break the chain! Longest streak played so far",
        "Your longest streak of days played", "days", listOf(3, 7, 30, 100), streak = true,
    ),
    STEADY_HAND(
        "Steady hand", "Longest streak to the first goal – consistently good!",
        "Your longest streak reaching the first goal", "days", listOf(3, 7, 21, 60), streak = true,
    ),
    PERFECTIONIST(
        "Perfectionist", "No word left behind – every word found. Excellent!",
        "Games with every word found", "games", listOf(1, 5, 25, 100),
    ),
    COLLECTOR("Collector", "Who doesn't like a bonus (word)?", "Bonus words found", "bonus words", listOf(10, 50, 250, 1_000)),
    QUICK_THINKER(
        "Quick thinker", "Good within 5 minutes!",
        "Daily puzzles reaching Good within 5 minutes", "games", listOf(1, 10, 50, 150),
    ),
    ;

    /** The tier [value] reaches. */
    fun tierFor(value: Int): Tier {
        val reached = thresholds.count { value >= it }
        return Tier.entries[reached]
    }

    /** The value needed for the tier after [tier], or null at Platinum. */
    fun next(tier: Tier): Int? = thresholds.getOrNull(tier.ordinal)
}

/** A trophy's value now and the tier it reaches. */
data class TrophyProgress(val trophy: Trophy, val value: Int) {
    val tier: Tier get() = trophy.tierFor(value)

    /** The value for the next tier, or null at Platinum. */
    val next: Int? get() = trophy.next(tier)

    /** The tier after this one, or null at Platinum. */
    val nextTier: Tier? get() = if (next == null) null else Tier.entries[tier.ordinal + 1]

    /** How far from this tier's start to the next, 0 to 1 (1 at Platinum). */
    val fraction: Float
        get() {
            val to = next ?: return 1f
            val from = if (tier == Tier.NONE) 0 else trophy.thresholds[tier.ordinal - 1]
            return ((value - from).toFloat() / (to - from)).coerceIn(0f, 1f)
        }

    /**
     * The card's progress line, keener as the next tier gets closer:
     * "260 / 1,000 for Silver", "740 / 1,000. Halfway to Silver",
     * "960 / 1,000. Silver is close!", or "Platinum. The top."
     */
    val progressLine: String
        get() {
            val to = next ?: return "Platinum. The top."
            val name = nextTier!!.label
            val counts = "${"%,d".format(value)} / ${"%,d".format(to)}"
            return when {
                fraction >= 0.9f -> "$counts. $name is close!"
                fraction >= 0.5f -> "$counts. Halfway to $name"
                else -> "$counts for $name"
            }
        }

    /** The next step in words: "740 more words for Silver", or "A 30-day streak for Gold". */
    val nextStep: String?
        get() {
            val to = next ?: return null
            val name = nextTier!!.label
            return if (trophy.streak) "A $to-day streak for $name" else "${"%,d".format(to - value)} more ${trophy.unit} for $name"
        }
}

object Trophies {
    /** Quick thinker counts dailies reaching their first goal within this. */
    const val QUICK_MS = 5 * 60_000L

    /**
     * Every trophy's progress, from the stats [records] and each daily
     * puzzle's [streaks] (daily and newspaper).
     */
    fun progress(records: Collection<GameRecord>, streaks: Collection<StreakSummary>): List<TrophyProgress> {
        val played = records.filter { it.hasWords }
        fun value(t: Trophy): Int = when (t) {
            Trophy.WORDSMITH -> played.sumOf { it.found }
            Trophy.NINE_LETTER -> played.count { it.nineLetter }
            // Days, not puzzles: a daily and an SMH puzzle on the same day count once.
            Trophy.REGULAR -> played.filter { it.kind != GameKind.RANDOM && it.playedOnDay }.mapNotNull { it.puzzleDate }.distinct().size
            Trophy.STREAKER -> streaks.maxOfOrNull { it.levels.first().best } ?: 0
            Trophy.STEADY_HAND -> streaks.maxOfOrNull { it.levels.getOrNull(1)?.best ?: 0 } ?: 0
            Trophy.PERFECTIONIST -> played.count { it.size > 0 && it.found >= it.size }
            Trophy.COLLECTOR -> played.sumOf { it.bonus }
            Trophy.QUICK_THINKER -> played.count { r ->
                r.kind == GameKind.DAILY && !r.frozen && (r.goalMs.getOrNull(0)?.let { it <= QUICK_MS } == true)
            }
        }
        return Trophy.entries.map { TrophyProgress(it, value(it)) }
    }

    /** Tiers in [now] above what [awarded] records, as (trophy, new tier). */
    fun newTiers(now: List<TrophyProgress>, awarded: Map<Trophy, Tier>): List<Pair<Trophy, Tier>> =
        now.filter { it.tier > (awarded[it.trophy] ?: Tier.NONE) }.map { it.trophy to it.tier }
}

/**
 * What's been awarded for one trophy: its tier, the date each tier was
 * reached (Bronze first), and the tier the player has seen on the trophy
 * screen (anything above it is new).
 */
data class TrophyAward(val trophy: Trophy, val tier: Tier, val dates: List<String>, val seen: Tier)

/** The `files/trophies` format: a header, then one tab-separated name=value line per trophy. */
object TrophyFormat {
    private const val HEADER = "target-trophies 1"

    fun encode(awards: Collection<TrophyAward>): String = buildString {
        append(HEADER).append('\n')
        for (a in awards.sortedBy { it.trophy.ordinal }) {
            append("id=${a.trophy.name}\ttier=${a.tier.name}\tseen=${a.seen.name}\tdates=${a.dates.joinToString("|")}\n")
        }
    }

    /** Reads awards; unknown trophies (from a later version) and damaged lines are skipped. */
    fun decode(text: String): List<TrophyAward> {
        val lines = text.split('\n')
        if (lines.firstOrNull()?.trim() != HEADER) return emptyList()
        return lines.drop(1).filter { it.isNotBlank() }.mapNotNull { line ->
            val f = line.split('\t').mapNotNull { part ->
                part.indexOf('=').takeIf { it > 0 }?.let { part.substring(0, it) to part.substring(it + 1) }
            }.toMap()
            runCatching {
                TrophyAward(
                    trophy = Trophy.valueOf(f.getValue("id")),
                    tier = Tier.valueOf(f.getValue("tier")),
                    dates = f["dates"].orEmpty().split('|').filter { it.isNotEmpty() },
                    seen = f["seen"]?.let(Tier::valueOf) ?: Tier.NONE,
                )
            }.getOrNull()
        }
    }

    /** [award] raised to [tier] on [date]: each tier newly reached gets that date. */
    fun raise(award: TrophyAward?, trophy: Trophy, tier: Tier, date: String): TrophyAward {
        val old = award ?: TrophyAward(trophy, Tier.NONE, emptyList(), Tier.NONE)
        if (tier <= old.tier) return old
        val dates = old.dates.take(old.tier.ordinal) + List(tier.ordinal - old.tier.ordinal) { date }
        return old.copy(tier = tier, dates = dates)
    }
}
