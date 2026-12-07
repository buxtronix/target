package net.cactii.target.game

/** One rung of a streak ladder: "Played", a goal, or the nine-letter word. */
data class StreakLevel(val name: String, val current: Int, val best: Int, val doneToday: Boolean)

/** A day on the calendar strip. */
data class StreakDay(
    val date: String,
    /** -1 not played on the day; 0 played; n reached the nth goal. */
    val level: Int,
    val nineLetter: Boolean,
    /** A shield covered this day. */
    val shielded: Boolean,
)

/**
 * The streaks for one kind of daily puzzle, as of today. [levels] is the
 * ladder: index 0 is Played, then each goal in order. Levels nest, so each
 * is at least as long as the next.
 */
data class StreakSummary(
    val levels: List<StreakLevel>,
    val nine: StreakLevel,
    val shields: Int,
    /** Days played in a row (not counting shielded days), towards the next shield. */
    val run: Int,
    /** The last day covered by a shield, if any. */
    val lastShielded: String?,
    /** The last [CALENDAR_DAYS] days, oldest first. */
    val calendar: List<StreakDay>,
) {
    /**
     * What the lobby shows: the highest level with a streak of 2 or more days
     * (Played if none of the goals has one), or null if nothing's at 2 yet.
     */
    val headline: StreakLevel?
        get() = levels.drop(1).lastOrNull { it.current >= 2 } ?: levels.first().takeIf { it.current >= 2 }

    val playedToday: Boolean get() = levels.first().doneToday
}

/**
 * Streaks of daily puzzles played, and of each goal reached, on the puzzle's
 * own day. Worked out from the stats records each time, so there's nothing
 * more to store.
 *
 * - A day counts at a level if that day's puzzle reached it on that day.
 * - Today never breaks a streak; it only adds what's been done so far.
 * - A shield is earned for each [SHIELD_DAYS] days in a row played (at most
 *   [MAX_SHIELDS]). A day not played at all uses one, if there is one, and
 *   every streak carries on; a shielded day doesn't add to their length. A day
 *   played but short of a goal isn't covered: that goal's streak ends.
 */
object Streaks {
    const val SHIELD_DAYS = 7
    const val MAX_SHIELDS = 2
    const val CALENDAR_DAYS = 35

    /** Streak lengths worth a celebration. */
    val MILESTONES = setOf(3, 7, 14, 30, 50, 100, 365)

    /**
     * The streaks for [records] of one kind (daily or newspaper), as of
     * [today]. [goalNames] names the ladder's goals when there are no records.
     */
    fun summary(records: Collection<GameRecord>, today: String, goalNames: List<String>): StreakSummary {
        val byDay = records.filter { it.puzzleDate != null && it.hasWords }.associateBy { it.puzzleDate!! }
        val names = byDay.values.maxByOrNull { it.lastPlayed }?.goalNames?.takeIf { it.isNotEmpty() } ?: goalNames
        val ladder = listOf("Played") + names

        // How far each day's puzzle got on the day: -1 not played then, 0 played, n = n goals.
        fun levelOn(day: String): Int {
            val r = byDay[day] ?: return -1
            if (!r.playedOnDay) return -1
            var n = 0
            while (n < names.size && r.goalOnDay(n)) n++
            return n
        }
        fun nineOn(day: String) = byDay[day]?.nineOnDay == true

        val current = IntArray(ladder.size)
        val best = IntArray(ladder.size)
        var nine = 0
        var nineBest = 0
        var shields = 0
        var run = 0
        var lastShielded: String? = null
        val shieldedDays = mutableSetOf<String>()

        val first = byDay.keys.filter { levelOn(it) >= 0 }.minOrNull()
        if (first != null && first <= today) {
            var day: String = first
            while (day < today) {
                val level = levelOn(day)
                if (level >= 0) {
                    for (i in ladder.indices) current[i] = if (level >= i) current[i] + 1 else 0
                    nine = if (nineOn(day)) nine + 1 else 0
                    run++
                    if (run % SHIELD_DAYS == 0 && shields < MAX_SHIELDS) shields++
                } else if (shields > 0) {
                    // A missed day, covered: every streak carries on, no longer.
                    shields--
                    run = 0
                    lastShielded = day
                    shieldedDays += day
                } else {
                    current.fill(0)
                    nine = 0
                    run = 0
                }
                for (i in ladder.indices) best[i] = maxOf(best[i], current[i])
                nineBest = maxOf(nineBest, nine)
                day = PuzzleDates.addDays(day, 1)
            }
        }
        // Today only adds: a level not reached yet hasn't been missed.
        val todayLevel = levelOn(today)
        val doneToday = BooleanArray(ladder.size) { i -> todayLevel >= i }
        for (i in ladder.indices) if (doneToday[i]) current[i]++
        val nineToday = nineOn(today)
        if (nineToday) nine++
        if (todayLevel >= 0) {
            run++
            if (run % SHIELD_DAYS == 0 && shields < MAX_SHIELDS) shields++
        }
        for (i in ladder.indices) best[i] = maxOf(best[i], current[i])
        nineBest = maxOf(nineBest, nine)

        val calendar = (CALENDAR_DAYS - 1 downTo 0).map { back ->
            val d = PuzzleDates.addDays(today, -back)
            StreakDay(d, levelOn(d), nineOn(d), d in shieldedDays)
        }
        return StreakSummary(
            levels = ladder.indices.map { i -> StreakLevel(ladder[i], current[i], best[i], doneToday[i]) },
            nine = StreakLevel("Nine-letter word", nine, nineBest, nineToday),
            shields = shields,
            run = run,
            lastShielded = lastShielded,
            calendar = calendar,
        )
    }
}

/**
 * The streak-shield messages already shown, as "kind:date" or "kind:earned:date", so each
 * is shown once.
 */
object ShieldNotices {
    /** How long a notice is remembered; messages are only ever shown for the last couple of days. */
    const val KEEP_DAYS = 7

    /**
     * [notes] with [note] added, dropping those more than [KEEP_DAYS] days before [today].
     * By date, not by name: a name-sorted cut once dropped the newest notice, so it showed again.
     */
    fun add(notes: Set<String>, note: String, today: String): Set<String> {
        val oldest = PuzzleDates.addDays(today, -KEEP_DAYS)
        return (notes + note).filterTo(sortedSetOf()) { it.substringAfterLast(':') >= oldest }
    }
}
