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
import net.cactii.target.data.SaveStore
import net.cactii.target.data.SavedSlot
import net.cactii.target.data.SettingsStore
import net.cactii.target.game.DailyId
import net.cactii.target.game.DailyPools
import net.cactii.target.game.DailyPuzzles
import net.cactii.target.game.Dictionary
import net.cactii.target.game.Difficulty
import net.cactii.target.game.GameState
import net.cactii.target.game.PuzzleDates
import net.cactii.target.game.Spelling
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
) {
    val currentWord: String
        get() = game?.let { g -> selection.map { g.puzzle.letters[it] }.joinToString("") } ?: ""

    val playing: Boolean get() = game != null && !game.finished
}

/** One day of the newspaper puzzle and the player's progress on it, if started. */
data class DailyDay(val date: String, val label: String, val game: GameState?)

/** One day's built-in daily puzzle and the player's progress on it, if started. */
data class TargetDailyDay(val date: String, val label: String, val game: GameState?, val id: DailyId)

class GameViewModel(app: Application) : AndroidViewModel(app) {

    val settings = SettingsStore(app)
    private val saves = SaveStore(app.filesDir)
    // All save-file work runs one task at a time, in order.
    private val saveDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val dailyStore = DailyStore(app.filesDir, "daily")
    private val targetDailyStore = DailyStore(app.filesDir, "target_daily")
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

    private var timerJob: Job? = null
    private var gameVisible = false
    private var tourOpen = false

    init {
        viewModelScope.launch {
            val saved = withContext(saveDispatcher) { saves.loadCurrent() }?.let(::untimedIfNotRandom)?.let { withBonus(it) }
            _state.update { it.copy(loading = false, game = saved) }
            updateTimer()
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
            SubmitResult.Unknown -> Flash("Not in the word list", Flash.Kind.BAD, word)
            SubmitResult.Complete -> Flash("Complete!", Flash.Kind.GOOD, word, reached, nine, complete = true)
        }
        val accepted = next !== game
        _state.update {
            it.copy(game = next, selection = if (accepted) emptyList() else it.selection, flash = flash)
        }
        if (accepted) save()
        if (next.finished) updateTimer()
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
            _state.update { it.copy(loading = false, game = GameState.start(puzzle, timed)) }
            save()
            updateTimer()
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
        val random = DailyId.parse(game.puzzle.source) == null && game.puzzle.date == null
        return if (game.timed && !random) game.copy(timed = false, totalMs = 0, remainingMs = 0) else game
    }

    /** Plays a daily puzzle (always untimed): resumes it if already started, otherwise builds it from the pool. */
    fun playTargetDaily(id: DailyId) {
        if (_state.value.game?.puzzle?.source == id.source) return
        _state.update { it.copy(loading = true, selection = emptyList(), flash = null) }
        viewModelScope.launch {
            val stored = withContext(saveDispatcher) { targetDailyStore.load(id.key) }?.let(::untimedIfNotRandom)?.let { withBonus(it) }
            val game = stored ?: GameState.start(
                withContext(Dispatchers.Default) { DailyPuzzles.puzzle(id, pools, dictionary()) },
                timed = false,
            )
            _state.update { it.copy(loading = false, game = game) }
            save()
            updateTimer()
            refreshTargetDaily()
        }
    }

    /** Starts a daily puzzle again from scratch (untimed). */
    fun restartTargetDaily(id: DailyId) {
        viewModelScope.launch {
            val current = _state.value.game?.takeIf { it.puzzle.source == id.source }
            val puzzle = current?.puzzle
                ?: withContext(saveDispatcher) { targetDailyStore.load(id.key) }?.let { withBonus(it).puzzle }
                ?: withContext(Dispatchers.Default) { DailyPuzzles.puzzle(id, pools, dictionary()) }
            _state.update { it.copy(game = GameState.start(puzzle, timed = false), selection = emptyList(), flash = null) }
            save()
            updateTimer()
            refreshTargetDaily()
        }
    }

    /** Restarts the current newspaper or daily puzzle (from the game screen's menu). */
    fun restartCurrent() {
        val puzzle = _state.value.game?.puzzle ?: return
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
        if (_state.value.game?.puzzle?.date == date) return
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
                _state.update { it.copy(loading = false, game = game) }
                save()
                updateTimer()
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
            val current = _state.value.game?.takeIf { it.puzzle.date == date }
            val puzzle = current?.puzzle
                ?: withContext(saveDispatcher) { dailyStore.load(date) }?.let { withBonus(it).puzzle }
                ?: return@launch
            _state.update { it.copy(game = GameState.start(puzzle, timed = false), selection = emptyList(), flash = null) }
            save()
            updateTimer()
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

    private fun updateTimer() {
        val game = _state.value.game
        val shouldRun = gameVisible && !tourOpen && game != null && game.timed && !game.finished
        if (shouldRun == (timerJob?.isActive == true)) return
        timerJob?.cancel()
        timerJob = null
        if (!shouldRun) return
        timerJob = viewModelScope.launch {
            var last = SystemClock.elapsedRealtime()
            while (isActive) {
                delay(100)
                val now = SystemClock.elapsedRealtime()
                val elapsed = now - last
                last = now
                val game = _state.value.game ?: break
                val next = game.tick(elapsed)
                if (next.finished) {
                    _state.update { it.copy(game = next, selection = emptyList(), flash = Flash("Time's up!", Flash.Kind.BAD, timeUp = true)) }
                    save()
                    break
                }
                _state.update { it.copy(game = next) }
            }
        }
    }

    // ---- Saving ----

    private fun save() {
        val game = _state.value.game ?: return
        viewModelScope.launch(saveDispatcher) {
            saves.saveCurrent(game)
            saveDayCopy(game)
        }
    }

    /** Newspaper and daily puzzles also keep their own per-day copy. */
    private fun saveDayCopy(game: GameState) {
        game.puzzle.date?.let { dailyStore.save(it, game) }
        DailyId.parse(game.puzzle.source)?.let { targetDailyStore.save(it.key, game) }
    }

    suspend fun savedSlots(): List<SavedSlot> = withContext(saveDispatcher) { saves.slots() }

    suspend fun saveToSlot() {
        val game = _state.value.game ?: return
        withContext(saveDispatcher) { saves.saveSlot(game) }
    }

    suspend fun deleteSlot(slot: SavedSlot) = withContext(saveDispatcher) { saves.deleteSlot(slot) }

    /** Makes a saved game the current one. */
    suspend fun loadSlot(slot: SavedSlot) {
        val game = withContext(saveDispatcher) { saves.takeSlot(slot) }?.let { withBonus(it) } ?: return
        _state.update { it.copy(game = game, selection = emptyList(), flash = null, loading = false) }
        save()
        updateTimer()
    }

    override fun onCleared() {
        // viewModelScope is already cancelled here, so save synchronously.
        _state.value.game?.let {
            saves.saveCurrent(it)
            saveDayCopy(it)
        }
    }
}
