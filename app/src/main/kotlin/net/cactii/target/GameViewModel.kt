package net.cactii.target

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.cactii.target.data.AndroidWordFiles
import net.cactii.target.data.DailyFetch
import net.cactii.target.data.DailyStore
import net.cactii.target.data.SmhClient
import net.cactii.target.data.StatsStore
import net.cactii.target.data.TrophyStore
import net.cactii.target.data.SaveStore
import net.cactii.target.data.KeptGame
import net.cactii.target.game.GameRecord
import net.cactii.target.data.SettingsStore
import net.cactii.target.game.DailyId
import net.cactii.target.game.DailyPools
import net.cactii.target.game.DailyPuzzles
import net.cactii.target.game.Dictionary
import net.cactii.target.game.Difficulty
import net.cactii.target.game.GameState
import net.cactii.target.game.PuzzleDates
import net.cactii.target.game.Spelling
import net.cactii.target.game.GameKind
import net.cactii.target.game.Stats
import net.cactii.target.game.StreakLevel
import net.cactii.target.game.StreakSummary
import net.cactii.target.game.Streaks
import net.cactii.target.game.Tier
import net.cactii.target.game.Trophies
import net.cactii.target.game.Trophy
import net.cactii.target.game.TrophyAward
import net.cactii.target.game.TrophyProgress
import net.cactii.target.game.StatsSummary
import net.cactii.target.game.SubmitResult
import net.cactii.target.game.Target
import net.cactii.target.game.submit
import net.cactii.target.game.tick

/**
 * The outcome of a submission, for the UI to show and animate: a short
 * [text] like "Good! +25s", the [word] that was submitted, and whether it
 * reached a new goal, was a nine-letter word or completed the puzzle.
 */
data class Flash(
    val text: String,
    val kind: Kind,
    val word: String = "",
    val reachedGoal: Target? = null,
    val nineLetter: Boolean = false,
    val complete: Boolean = false,
    /** The timer ran out. */
    val timeUp: Boolean = false,
    /**
     * Streaks this word extended, on the puzzle's own day: the goal it reached,
     * the nine-letter word, and days played (on the day's first word). 0 if none.
     */
    val goalStreak: Int = 0,
    val nineStreak: Int = 0,
    val playedStreak: Int = 0,
    /** The goal it reached came faster than ever before: the previous best time, else null. */
    val beatBestMs: Long? = null,
    val id: Long = SystemClock.uptimeMillis(),
) {
    /** GOOD counts towards the goals; BONUS is accepted but not counted. */
    enum class Kind { GOOD, BONUS, BAD, INFO }
}

data class GameUiState(
    /** True while restoring the saved game or generating a puzzle. */
    val loading: Boolean = true,
    val game: GameState? = null,
    /** Grid indices of the letters picked so far, in order. */
    val selection: List<Int> = emptyList(),
    val flash: Flash? = null,
    /** A one-off message for a snackbar, e.g. a failed download. */
    val message: String? = null,
    /** The kept file the current game belongs to (see [SaveStore]); null for daily and newspaper puzzles. */
    val home: String? = null,
    /** Trophy tiers reached by the last word, for the game screen to celebrate. */
    val trophyEvent: TrophyEvent? = null,
    /** Trophy tiers reached outside a game (e.g. from history), for the lobby to announce. */
    val lobbyTrophies: TrophyEvent? = null,
    /** The current game's stats record, once it has one (for its times). */
    val record: GameRecord? = null,
    /**
     * The current game's time is being counted: it was counted from the start
     * and isn't a restarted puzzle. See [GameViewModel.elapsed].
     */
    val timeKnown: Boolean = true,
) {
    /** The current game is locked: kept until deleted. */
    val locked: Boolean get() = home?.let(SaveStore::isLocked) == true

    val currentWord: String
        get() = game?.let { g -> selection.map { g.puzzle.letters[it] }.joinToString("") } ?: ""

    val playing: Boolean get() = game != null && !game.finished
}

/** A trophy tier just reached, to celebrate. */
data class TrophyUnlock(val trophy: Trophy, val tier: Tier)

/** New trophy tiers to celebrate, with an [id] so each set is shown once. */
data class TrophyEvent(val unlocks: List<TrophyUnlock>, val id: Long = SystemClock.uptimeMillis())

/** Every trophy's progress, and what's been awarded and seen. */
data class TrophyState(val progress: List<TrophyProgress> = emptyList(), val awards: Map<Trophy, TrophyAward> = emptyMap()) {
    /** A tier has been awarded that the player hasn't seen on the trophy screen. */
    val hasNew: Boolean get() = awards.values.any { it.tier > it.seen }
}

/** One day of the newspaper puzzle and the player's progress on it, if started. */
data class DailyDay(val date: String, val label: String, val game: GameState?)

/** One day's built-in daily puzzle and the player's progress on it, if started. */
data class TargetDailyDay(val date: String, val label: String, val game: GameState?, val id: DailyId)

/** Goal names for a ladder with no games yet. */
private val DAILY_GOALS = listOf("Good", "Very good", "Excellent")
private val SMH_GOALS = listOf("Average", "Good", "Excellent")

class GameViewModel(app: Application) : AndroidViewModel(app) {

    val settings = SettingsStore(app)
    private val saves = SaveStore(app.filesDir)
    // All save-file work runs one task at a time, in order.
    private val saveDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val dailyStore = DailyStore(app.filesDir, "daily")
    private val targetDailyStore = DailyStore(app.filesDir, "target_daily")
    private val stats = StatsStore(app.filesDir)
    private val trophyStore = TrophyStore(app.filesDir)
    private val wordFiles = AndroidWordFiles(app)
    private val pools = DailyPools(wordFiles)
    private var dictionary: Dictionary? = null
    private var dictionarySpelling: Spelling? = null

    private val _state = MutableStateFlow(GameUiState())
    val state: StateFlow<GameUiState> = _state.asStateFlow()

    private val _daily = MutableStateFlow<List<DailyDay>>(emptyList())
    /** The latest newspaper puzzle and the six days before it, newest first. */
    val daily: StateFlow<List<DailyDay>> = _daily.asStateFlow()

    private val _targetDaily = MutableStateFlow<List<TargetDailyDay>>(emptyList())
    /** Today's built-in daily puzzle and the six days before, newest first. */
    val targetDaily: StateFlow<List<TargetDailyDay>> = _targetDaily.asStateFlow()

    private val _kept = MutableStateFlow<List<KeptGame>>(emptyList())
    /** Games kept for later, besides the current one (see [SaveStore.kept]). */
    val kept: StateFlow<List<KeptGame>> = _kept.asStateFlow()

    /** The last game deleted from the lobby, so it can be put back. */
    private var lastDeleted: Pair<String, String>? = null

    private val _streaks = MutableStateFlow<Map<GameKind, StreakSummary>>(emptyMap())
    /** Daily and newspaper puzzle streaks, as of today. */
    val streaks: StateFlow<Map<GameKind, StreakSummary>> = _streaks.asStateFlow()

    private val _trophies = MutableStateFlow(TrophyState())
    val trophies: StateFlow<TrophyState> = _trophies.asStateFlow()

    private val _elapsed = MutableStateFlow(0L)
    /**
     * The current game's active play time. Kept apart from [state] so that a
     * clock ticking doesn't redraw the whole game screen.
     */
    val elapsed: StateFlow<Long> = _elapsed.asStateFlow()

    /** For the current game, the fastest earlier time to each goal in games like it. */
    private var goalBests: Map<Int, Stats.BestTime> = emptyMap()

    private var timerJob: Job? = null
    private var gameVisible = false
    private var tourOpen = false

    init {
        viewModelScope.launch {
            val (saved, home) = withContext(saveDispatcher) {
                val current = saves.loadCurrent()
                // The first run with stats starts them from the saved games, before
                // the daily lists are refreshed and older days pruned.
                if (!stats.exists()) {
                    stats.seed(
                        dailyStore.all() + targetDailyStore.all() +
                            saves.kept().map { it.state to it.lastPlayed } +
                            listOfNotNull(current?.let { it to saves.currentModified() }),
                    )
                }
                current to saves.home
            }
            val game = saved?.let(::untimedIfNotRandom)?.let { withBonus(it) }
            val record = game?.let { g -> withContext(saveDispatcher) { stats.get(Stats.key(g.puzzle)) } }
            _state.update { it.copy(loading = false, game = game, home = home).withTiming(record) }
            updateTimer()
            refreshKept()
            refreshStreaks()
        }
    }

    // ---- Playing ----

    fun tapLetter(index: Int) = _state.update { s ->
        if (!s.playing || index in s.selection) s else s.copy(selection = s.selection + index)
    }

    fun deleteLetter() = _state.update { it.copy(selection = it.selection.dropLast(1)) }

    fun clearWord() = _state.update { it.copy(selection = emptyList()) }

    fun submit() {
        val s = _state.value
        val game = s.game ?: return
        if (!s.playing) return
        val word = s.currentWord
        if (word.isEmpty()) return
        val (next, result) = game.submit(word)
        val before = game.rating
        val after = next.rating
        val reached = after?.takeIf { it != before }
        val nine = word.length == 9 && next.isCorrect(word)
        val flash = when (result) {
            SubmitResult.TooShort -> Flash("Too short", Flash.Kind.INFO, word)
            is SubmitResult.MissingCentre -> Flash("Must use the ${result.centre}", Flash.Kind.INFO, word)
            SubmitResult.AlreadyHave -> Flash("Already found", Flash.Kind.INFO, word)
            is SubmitResult.Good -> Flash(
                if (result.bonusMs > 0) "Good! +${result.bonusMs / 1000}s" else "Good!",
                Flash.Kind.GOOD, word, reached, nine,
            )
            is SubmitResult.Bonus -> Flash(
                if (result.bonusMs > 0) "Bonus word! +${result.bonusMs / 1000}s" else "Bonus word!",
                Flash.Kind.BONUS, word,
            )
            SubmitResult.Unknown -> unknownWordFlash(game, word)
            SubmitResult.Complete -> Flash("Complete!", Flash.Kind.GOOD, word, reached, nine, complete = true)
        }.let { f -> if (f.kind == Flash.Kind.GOOD || f.kind == Flash.Kind.BONUS) withStreaks(f, game, next, reached, nine) else f }
            .let { f -> withBestTime(f, next, reached) }
        val accepted = next !== game
        _state.update {
            it.copy(game = next, selection = if (accepted) emptyList() else it.selection, flash = flash)
        }
        if (accepted) save()
        if (next.finished) updateTimer()
    }

    /**
     * Marks a [flash] whose goal came faster than in any earlier game like this
     * one, once there are enough earlier games for that to mean something.
     */
    /**
     * "Not in the word list", or, for a word only in the other spelling (COLOR
     * in British), which spelling it is: the first time, with where to change it.
     * Newspaper puzzles use the paper's own list, so they get the plain message.
     */
    private fun unknownWordFlash(game: GameState, word: String): Flash {
        val dict = dictionary()
        if (Stats.kind(game.puzzle) == GameKind.SMH || !dict.isOtherSpelling(word)) {
            return Flash("Not in the word list", Flash.Kind.BAD, word)
        }
        val text = "${dict.otherSpelling.label} spelling"
        if (settings.settings.value.spellingHintShown) return Flash(text, Flash.Kind.BAD, word)
        settings.setSpellingHintShown()
        return Flash("$text. Change it in Options", Flash.Kind.BAD, word)
    }

    private fun withBestTime(flash: Flash, game: GameState, reached: Target?): Flash {
        if (reached == null || !_state.value.timeKnown) return flash
        val best = goalBests[game.puzzle.targets.indexOf(reached)] ?: return flash
        if (best.games < Stats.BEST_TIME_AFTER || _elapsed.value >= best.ms) return flash
        return flash.copy(beatBestMs = best.ms)
    }

    /** Works out [goalBests] for [game], the new current game. */
    private fun loadGoalBests(game: GameState) {
        goalBests = emptyMap()
        viewModelScope.launch {
            val bests = withContext(saveDispatcher) { Stats.bestGoalTimes(stats.all(), game.puzzle) }
            if (_state.value.game?.puzzle?.let(Stats::key) == Stats.key(game.puzzle)) goalBests = bests
        }
    }

    /**
     * Adds the streaks a word extends to its [flash]: only for a daily or
     * newspaper puzzle played on its own day, first attempt.
     */
    private fun withStreaks(flash: Flash, before: GameState, after: GameState, reached: Target?, nine: Boolean): Flash {
        val kind = Stats.kind(after.puzzle)
        val summary = _streaks.value[kind] ?: return flash
        val today = DailyPuzzles.today()
        if (Stats.puzzleDate(after.puzzle) != today) return flash
        val record = _state.value.record
        if (record?.frozen == true || (record?.hasWords == true && !record.playedOnDay)) return flash
        fun extended(level: StreakLevel?) = level?.let { if (it.doneToday) it.current else it.current + 1 } ?: 0
        val firstWord = before.correctCount == 0 && before.bonusFound.isEmpty()
        val played = if (firstWord) extended(summary.levels.first()) else 0
        val goal = reached?.let { t -> extended(summary.levels.getOrNull(after.puzzle.targets.indexOf(t) + 1)) } ?: 0
        return flash.copy(goalStreak = goal, nineStreak = if (nine) extended(summary.nine) else 0, playedStreak = played)
    }

    /**
     * Works out the streaks again from the records. From the lobby
     * ([announce]), also says once when a shield was earned today or covered
     * a missed day; not during play, where a snackbar would cover the buttons.
     */
    fun refreshStreaks(announce: Boolean = false) {
        viewModelScope.launch {
            val today = DailyPuzzles.today()
            val all = withContext(saveDispatcher) { stats.all() }
            val result = withContext(Dispatchers.Default) {
                mapOf(
                    GameKind.DAILY to Streaks.summary(all.filter { it.kind == GameKind.DAILY }, today, DAILY_GOALS),
                    GameKind.SMH to Streaks.summary(all.filter { it.kind == GameKind.SMH }, today, SMH_GOALS),
                )
            }
            _streaks.value = result
            if (!announce) return@launch
            for ((kind, summary) in result) {
                if (kind == GameKind.SMH && !settings.settings.value.smhEnabled) continue
                val name = if (kind == GameKind.DAILY) "Daily" else "SMH"
                // Earned today: today's play completed another run of days.
                val earned = summary.playedToday && summary.run > 0 && summary.run % Streaks.SHIELD_DAYS == 0 && summary.shields > 0
                val earnedNote = "${kind.prefix}:earned:$today"
                if (earned && earnedNote !in settings.shieldNotices) {
                    settings.shieldNotices = settings.shieldNotices + earnedNote
                    _state.update { it.copy(message = "You earned a $name streak shield: a day you miss won't end your streaks.") }
                }
                val day = summary.lastShielded ?: continue
                // Only lately, and only once.
                if (day < PuzzleDates.addDays(today, -2)) continue
                val note = "${kind.prefix}:$day"
                if (note in settings.shieldNotices) continue
                settings.shieldNotices = settings.shieldNotices + note
                _state.update { it.copy(message = "A shield kept your ${summary.levels.first().current}-day $name streak going.") }
            }
        }
    }

    /**
     * Works out the trophies and awards any new tiers. From a game they're
     * celebrated on the game screen; otherwise (the lobby, [inGame] false)
     * they're announced there.
     */
    fun checkTrophies(inGame: Boolean) {
        viewModelScope.launch {
            val today = DailyPuzzles.today()
            val (progress, unlocks, awards) = withContext(saveDispatcher) {
                val all = stats.all()
                val streaks = listOf(
                    Streaks.summary(all.filter { it.kind == GameKind.DAILY }, today, DAILY_GOALS),
                    Streaks.summary(all.filter { it.kind == GameKind.SMH }, today, SMH_GOALS),
                )
                val progress = Trophies.progress(all, streaks)
                val unlocks = Trophies.newTiers(progress, trophyStore.all().mapValues { it.value.tier })
                for ((trophy, tier) in unlocks) trophyStore.award(trophy, tier, today)
                Triple(progress, unlocks, trophyStore.all())
            }
            _trophies.value = TrophyState(progress, awards)
            if (unlocks.isEmpty()) return@launch
            val event = TrophyEvent(unlocks.map { (t, tier) -> TrophyUnlock(t, tier) })
            _state.update { if (inGame && gameVisible) it.copy(trophyEvent = event) else it.copy(lobbyTrophies = event) }
        }
    }

    /** The game screen has celebrated [id]'s trophies. */
    fun trophyShown(id: Long) = _state.update { if (it.trophyEvent?.id == id) it.copy(trophyEvent = null) else it }

    /** The lobby has announced its trophies. */
    fun lobbyTrophiesShown() = _state.update { it.copy(lobbyTrophies = null) }

    /** The trophy screen is open: every tier so far has been seen. */
    fun trophiesSeen() {
        viewModelScope.launch {
            val awards = withContext(saveDispatcher) { trophyStore.markSeen(); trophyStore.all() }
            _trophies.update { it.copy(awards = awards) }
        }
    }

    fun shuffle() {
        _state.update { s ->
            val g = s.game ?: return@update s
            if (g.finished) s else s.copy(game = g.copy(puzzle = g.puzzle.shuffled()), selection = emptyList())
        }
        save()
    }

    /** Ends the game now and reveals the missed words. */
    fun finishGame() {
        _state.update { s ->
            val g = s.game ?: return@update s
            s.copy(game = g.copy(finished = true), selection = emptyList())
        }
        updateTimer()
        save()
    }

    fun newGame(difficulty: Difficulty, timed: Boolean) {
        settings.setTimedGame(timed)
        _state.update { it.copy(loading = true, selection = emptyList(), flash = null) }
        viewModelScope.launch {
            val puzzle = withContext(Dispatchers.Default) { dictionary().randomPuzzle(difficulty) }
            makeCurrent(GameState.start(puzzle, timed)) { startRandom(it) }
        }
    }

    /**
     * Makes [game] the current game, with [store] doing the matching change to
     * the saved files on the save queue (which also tells the UI which file the
     * game now belongs to, and of any games dropped to make room).
     */
    private suspend fun makeCurrent(game: GameState, store: SaveStore.(GameState) -> List<KeptGame>) {
        val record = withContext(saveDispatcher) { stats.get(Stats.key(game.puzzle)) }
        _state.update { it.copy(loading = false, game = game, selection = emptyList(), flash = null).withTiming(record) }
        updateTimer()
        val (home, dropped) = withContext(saveDispatcher) {
            val dropped = saves.store(game)
            if (saves.home == null) saveDayCopy(game)
            saves.home to dropped
        }
        _state.update { it.copy(home = home) }
        announceDropped(dropped)
        refreshKept()
    }

    /**
     * The state with [record]'s timing: a game resumes with its recorded time,
     * unless that's unknown or it's a restarted puzzle, which aren't timed.
     */
    private fun GameUiState.withTiming(record: GameRecord?): GameUiState {
        game?.let(::loadGoalBests)
        val known = record == null || (!record.frozen && record.activeMs != null)
        _elapsed.value = if (known) record?.activeMs ?: 0L else 0L
        return copy(record = record, timeKnown = known)
    }

    /** A daily or newspaper puzzle, which keeps its own per-day copy. */
    private suspend fun makeDayCurrent(game: GameState) = makeCurrent(game) { switchTo(it, null) }

    private fun announceDropped(dropped: List<KeptGame>) {
        val text = when (dropped.size) {
            0 -> return
            1 -> "Removed your oldest unfinished game (${dropped[0].state.correctCount} of ${dropped[0].state.puzzle.answers.size} found)."
            else -> "Removed your ${dropped.size} oldest unfinished games."
        }
        _state.update { it.copy(message = text) }
    }

    // ---- Kept games ----

    /** The stats screen's figures. */
    suspend fun statsSummary(): StatsSummary = withContext(saveDispatcher) { Stats.summary(stats.all()) }.copy(
        dailyStreaks = _streaks.value[GameKind.DAILY],
        smhStreaks = _streaks.value[GameKind.SMH],
    )

    fun refreshKept() {
        viewModelScope.launch { _kept.value = withContext(saveDispatcher) { saves.kept() } }
    }

    /** Makes a kept game the current one. */
    fun openKept(key: String) {
        if (key == _state.value.home) return
        _state.update { it.copy(loading = true, selection = emptyList(), flash = null) }
        viewModelScope.launch {
            val opened = withContext(saveDispatcher) { saves.open(key) }
            if (opened == null) {
                fail("Couldn't open that game.")
                refreshKept()
                return@launch
            }
            val (game, dropped) = opened
            val record = withContext(saveDispatcher) { stats.get(Stats.key(game.puzzle)) }
            _state.update { it.copy(loading = false, game = withBonus(untimedIfNotRandom(game)), home = key).withTiming(record) }
            updateTimer()
            announceDropped(dropped)
            refreshKept()
        }
    }

    /** Locks or unlocks a kept game, or the current one if [key] is its file. */
    fun setLocked(key: String, locked: Boolean) {
        viewModelScope.launch {
            val (dropped, home) = withContext(saveDispatcher) {
                val dropped = if (locked) {
                    saves.lock(key)
                    emptyList()
                } else {
                    saves.unlock(key)?.second.orEmpty()
                }
                dropped to saves.home
            }
            _state.update { it.copy(home = home) }
            announceDropped(dropped)
            refreshKept()
        }
    }

    /** Locks or unlocks the current game (random games only). */
    fun setCurrentLocked(locked: Boolean) {
        _state.value.home?.let { setLocked(it, locked) }
    }

    /** Deletes a kept game (not the current one). Returns false if it couldn't be. */
    suspend fun deleteKept(key: String): Boolean {
        val text = withContext(saveDispatcher) { saves.delete(key) }
        lastDeleted = text?.let { key to it }
        refreshKept()
        return text != null
    }

    fun undoDelete() {
        val (key, text) = lastDeleted ?: return
        lastDeleted = null
        viewModelScope.launch {
            withContext(saveDispatcher) { saves.undoDelete(key, text) }
            refreshKept()
        }
    }

    // ---- Built-in daily puzzles ----

    /** Works out this week's daily puzzles (by today's local date) and the progress on each. */
    fun refreshTargetDaily() {
        viewModelScope.launch {
            val dates = PuzzleDates.recent(DailyPuzzles.today()).filter { DailyPuzzles.number(it) >= 1 }
            val days = withContext(saveDispatcher) {
                // Only delete days older than the list. If the clock went back, a
                // "future" day may be the game in progress, so it's kept.
                // Anything else (e.g. files from test builds) goes too.
                val oldest = dates.minOfOrNull(DailyPuzzles::number) ?: 1
                targetDailyStore.deleteIf { name -> (name.toIntOrNull() ?: 0) < oldest }
                dates.map { d ->
                    val id = DailyId(DailyPuzzles.number(d))
                    TargetDailyDay(d, PuzzleDates.label(d), targetDailyStore.load(id.key), id)
                }
            }
            _targetDaily.value = days
        }
    }

    /**
     * Daily and newspaper puzzles are never timed; games saved by earlier
     * versions may be. Only random puzzles can be timed.
     */
    private fun untimedIfNotRandom(game: GameState): GameState {
        return if (game.timed && !game.puzzle.isRandom) game.copy(timed = false, totalMs = 0, remainingMs = 0) else game
    }

    /** Plays a daily puzzle (always untimed): resumes it if already started, otherwise builds it from the pool. */
    fun playTargetDaily(id: DailyId) {
        if (_state.value.game?.puzzle?.source == id.source && _state.value.home == null) return
        _state.update { it.copy(loading = true, selection = emptyList(), flash = null) }
        viewModelScope.launch {
            val stored = withContext(saveDispatcher) { targetDailyStore.load(id.key) }?.let(::untimedIfNotRandom)?.let { withBonus(it) }
            val game = stored ?: GameState.start(
                withContext(Dispatchers.Default) { DailyPuzzles.puzzle(id, pools, dictionary()) },
                timed = false,
            )
            makeDayCurrent(game)
            refreshTargetDaily()
        }
    }

    /** Starts a daily puzzle again from scratch (untimed). */
    fun restartTargetDaily(id: DailyId) {
        viewModelScope.launch {
            withContext(saveDispatcher) { stats.restarted(Stats.dailyKey(id)) }
            val current = _state.value.game?.takeIf { it.puzzle.source == id.source }
            val puzzle = current?.puzzle
                ?: withContext(saveDispatcher) { targetDailyStore.load(id.key) }?.let { withBonus(it).puzzle }
                ?: withContext(Dispatchers.Default) { DailyPuzzles.puzzle(id, pools, dictionary()) }
            makeDayCurrent(GameState.start(puzzle, timed = false))
            refreshTargetDaily()
        }
    }

    /** Restarts the current newspaper or daily puzzle (from the game screen's menu). */
    fun restartCurrent() {
        val puzzle = _state.value.game?.puzzle ?: return
        // A locked copy (from an old saved game) restarts in place, leaving the day's own progress alone.
        if (_state.value.home != null) {
            viewModelScope.launch(saveDispatcher) { stats.restarted(Stats.key(puzzle)) }
            _elapsed.value = 0
            _state.update {
                it.copy(game = GameState.start(puzzle, timed = false), selection = emptyList(), flash = null, timeKnown = false)
            }
            updateTimer()
            save()
            return
        }
        DailyId.parse(puzzle.source)?.let { return restartTargetDaily(it) }
        puzzle.date?.let { restartDaily(it) }
    }

    // ---- Newspaper puzzles ----

    /** Works out the current week of puzzles (by today's date in Sydney) and the progress on each. */
    fun refreshDaily() {
        viewModelScope.launch {
            val dates = PuzzleDates.recent(PuzzleDates.latest())
            val days = withContext(saveDispatcher) {
                dailyStore.keepOnly(dates)
                dates.map { DailyDay(it, PuzzleDates.label(it), dailyStore.load(it)) }
            }
            _daily.value = days
        }
    }

    /** Plays the newspaper puzzle for [date]: resumes it if already started, otherwise downloads it. */
    fun playDaily(date: String) {
        if (_state.value.game?.puzzle?.date == date && _state.value.home == null) return
        _state.update { it.copy(loading = true, selection = emptyList(), flash = null) }
        viewModelScope.launch {
            val stored = withContext(saveDispatcher) { dailyStore.load(date) }?.let(::untimedIfNotRandom)?.let { withBonus(it) }
            val game = stored ?: when (val result = SmhClient.fetch(date)) {
                is DailyFetch.Found -> withBonus(GameState.start(result.puzzle, timed = false))
                DailyFetch.NotPublished -> null.also { fail("There's no puzzle for ${PuzzleDates.label(date)}.") }
                DailyFetch.Unreadable -> null.also { fail("Couldn't read the puzzle from smh.com.au. The site may have changed.") }
                DailyFetch.NetworkError -> null.also { fail("Couldn't reach smh.com.au. Check your connection.") }
            }
            if (game != null) {
                makeDayCurrent(game)
                refreshDaily()
            }
        }
    }

    /**
     * Starts the newspaper puzzle for [date] again from scratch, e.g. to hand
     * it to someone else. Newspaper puzzles are never timed.
     */
    fun restartDaily(date: String) {
        viewModelScope.launch {
            withContext(saveDispatcher) { stats.restarted(Stats.smhKey(date)) }
            val current = _state.value.game?.takeIf { it.puzzle.date == date }
            val puzzle = current?.puzzle
                ?: withContext(saveDispatcher) { dailyStore.load(date) }?.let { withBonus(it).puzzle }
                ?: return@launch
            makeDayCurrent(GameState.start(puzzle, timed = false))
            refreshDaily()
        }
    }

    private fun fail(message: String) = _state.update { it.copy(loading = false, message = message) }

    fun messageShown() = _state.update { it.copy(message = null) }

    /** Works out [game]'s bonus words, which aren't saved. */
    private suspend fun withBonus(game: GameState): GameState =
        withContext(Dispatchers.Default) { game.copy(puzzle = dictionary().withBonus(game.puzzle)) }

    private fun dictionary(): Dictionary {
        val spelling = settings.settings.value.spelling
        if (dictionary == null || dictionarySpelling != spelling) {
            dictionary = Dictionary(wordFiles, spelling)
            dictionarySpelling = spelling
        }
        return dictionary!!
    }

    // ---- Timer ----

    /** The timer only runs while the game screen is on show. */
    fun setGameVisible(visible: Boolean) {
        gameVisible = visible
        updateTimer()
        if (!visible) save()
    }

    /** The clock stops while the tour covers the game. */
    fun setTourOpen(open: Boolean) {
        tourOpen = open
        updateTimer()
    }

    /**
     * The clock runs while an unfinished game is on show (not under the tour):
     * it counts the game's active time, and ticks a timed game down.
     */
    private fun updateTimer() {
        val game = _state.value.game
        val shouldRun = gameVisible && !tourOpen && game != null && !game.finished
        if (shouldRun == (timerJob?.isActive == true)) return
        timerJob?.cancel()
        timerJob = null
        if (!shouldRun) return
        val key = Stats.key(game!!.puzzle)
        timerJob = viewModelScope.launch {
            var last = SystemClock.elapsedRealtime()
            try {
                while (isActive) {
                    delay(if (game.timed) 100 else 250)
                    val now = SystemClock.elapsedRealtime()
                    val elapsed = now - last
                    last = now
                    val current = _state.value.game ?: break
                    _elapsed.value += elapsed
                    if (!current.timed) continue
                    val next = current.tick(elapsed)
                    if (next.finished) {
                        _state.update { it.copy(game = next, selection = emptyList(), flash = Flash("Time's up!", Flash.Kind.BAD, timeUp = true)) }
                        save()
                        break
                    }
                    _state.update { it.copy(game = next) }
                }
            } finally {
                // The part since the last tick, if it's still the same game.
                val g = _state.value.game
                if (g != null && Stats.key(g.puzzle) == key) _elapsed.value += SystemClock.elapsedRealtime() - last
            }
        }
    }

    // ---- Saving ----

    private fun save() {
        val game = _state.value.game ?: return
        val time = _elapsed.value.takeIf { _state.value.timeKnown }
        viewModelScope.launch(saveDispatcher) {
            saves.saveCurrent(game)
            if (saves.home == null) saveDayCopy(game)
            val record = stats.update(game, time)
            if (!game.puzzle.isRandom) refreshStreaks()
            checkTrophies(inGame = true)
            // The word sheet shows the record's times once the game is finished.
            if (record != null) _state.update { s -> if (s.game?.puzzle?.let(Stats::key) == record.key) s.copy(record = record) else s }
        }
    }

    /** Newspaper and daily puzzles also keep their own per-day copy. */
    private fun saveDayCopy(game: GameState) {
        game.puzzle.date?.let { dailyStore.save(it, game) }
        DailyId.parse(game.puzzle.source)?.let { targetDailyStore.save(it.key, game) }
    }

    override fun onCleared() {
        // viewModelScope is already cancelled here, so save synchronously.
        _state.value.game?.let {
            saves.saveCurrent(it)
            if (saves.home == null) saveDayCopy(it)
            stats.update(it, _elapsed.value.takeIf { _state.value.timeKnown })
        }
    }
}
