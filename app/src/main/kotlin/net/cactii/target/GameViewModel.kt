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
import net.cactii.target.data.SaveStore
import net.cactii.target.data.SavedSlot
import net.cactii.target.data.SettingsStore
import net.cactii.target.game.Dictionary
import net.cactii.target.game.Difficulty
import net.cactii.target.game.GameState
import net.cactii.target.game.Spelling
import net.cactii.target.game.SubmitResult
import net.cactii.target.game.submit
import net.cactii.target.game.tick

/** A short message shown over the word box, e.g. "GOOD! +25s". */
data class Flash(val text: String, val kind: Kind, val id: Long = SystemClock.uptimeMillis()) {
    enum class Kind { GOOD, BAD, INFO }
}

data class GameUiState(
    /** True while restoring the saved game or generating a puzzle. */
    val loading: Boolean = true,
    val game: GameState? = null,
    /** Grid indices of the letters picked so far, in order. */
    val selection: List<Int> = emptyList(),
    val flash: Flash? = null,
) {
    val currentWord: String
        get() = game?.let { g -> selection.map { g.puzzle.letters[it] }.joinToString("") } ?: ""

    val playing: Boolean get() = game != null && !game.finished
}

class GameViewModel(app: Application) : AndroidViewModel(app) {

    val settings = SettingsStore(app)
    private val saves = SaveStore(app.filesDir)
    // All save-file work runs one task at a time, in order.
    private val saveDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val wordFiles = AndroidWordFiles(app)
    private var dictionary: Dictionary? = null
    private var dictionarySpelling: Spelling? = null

    private val _state = MutableStateFlow(GameUiState())
    val state: StateFlow<GameUiState> = _state.asStateFlow()

    private var timerJob: Job? = null
    private var gameVisible = false

    init {
        viewModelScope.launch {
            val saved = withContext(saveDispatcher) { saves.loadCurrent() }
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
        val (next, result) = game.submit(s.currentWord)
        val flash = when (result) {
            SubmitResult.TooShort -> Flash("TOO SHORT!", Flash.Kind.INFO)
            is SubmitResult.MissingCentre -> Flash("USE THE ${result.centre}!", Flash.Kind.INFO)
            SubmitResult.AlreadyHave -> Flash("GOT THAT ONE!", Flash.Kind.INFO)
            is SubmitResult.Good -> Flash(
                if (result.bonusMs > 0) "GOOD! +${result.bonusMs / 1000}s" else "GOOD!", Flash.Kind.GOOD,
            )
            SubmitResult.Unknown -> Flash("UNKNOWN!", Flash.Kind.BAD)
            SubmitResult.Complete -> Flash("COMPLETE!", Flash.Kind.GOOD)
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

    private fun updateTimer() {
        val game = _state.value.game
        val shouldRun = gameVisible && game != null && game.timed && !game.finished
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
                    _state.update { it.copy(game = next, selection = emptyList(), flash = Flash("TIME'S UP!", Flash.Kind.BAD)) }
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
        viewModelScope.launch(saveDispatcher) { saves.saveCurrent(game) }
    }

    suspend fun savedSlots(): List<SavedSlot> = withContext(saveDispatcher) { saves.slots() }

    suspend fun saveToSlot() {
        val game = _state.value.game ?: return
        withContext(saveDispatcher) { saves.saveSlot(game) }
    }

    suspend fun deleteSlot(slot: SavedSlot) = withContext(saveDispatcher) { saves.deleteSlot(slot) }

    /** Makes a saved game the current one. */
    suspend fun loadSlot(slot: SavedSlot) {
        val game = withContext(saveDispatcher) { saves.takeSlot(slot) } ?: return
        _state.update { it.copy(game = game, selection = emptyList(), flash = null, loading = false) }
        save()
        updateTimer()
    }

    override fun onCleared() {
        // viewModelScope is already cancelled here, so save synchronously.
        _state.value.game?.let(saves::saveCurrent)
    }
}
