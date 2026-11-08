package net.cactii.target.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import net.cactii.target.GameUiState
import net.cactii.target.data.Settings
import net.cactii.target.game.GameState
import net.cactii.target.game.PuzzleDates
import net.cactii.target.game.SmhPuzzle

/** Everything the game screen can ask for. */
class GameActions(
    val tapLetter: (Int) -> Unit,
    val delete: () -> Unit,
    val clear: () -> Unit,
    val submit: () -> Unit,
    val shuffle: () -> Unit,
    val finish: () -> Unit,
    val newGame: () -> Unit,
    val savedGames: () -> Unit,
    val options: () -> Unit,
    val help: () -> Unit,
    val define: (String) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(state: GameUiState, settings: Settings, onMessageShown: () -> Unit, actions: GameActions) {
    var menuOpen by remember { mutableStateOf(false) }
    var confirmFinish by remember { mutableStateOf(false) }
    var lookUp by rememberSaveable { mutableStateOf<String?>(null) }
    val game = state.game
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it, withDismissAction = true)
            onMessageShown()
        }
    }

    PaperBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Target", fontWeight = FontWeight.Bold)
                            game?.puzzle?.date?.let {
                                Text(
                                    "${SmhPuzzle.SOURCE_NAME} · ${PuzzleDates.label(it)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    actions = {
                        IconButton(onClick = actions.shuffle, enabled = state.playing) {
                            Icon(Icons.Default.Shuffle, contentDescription = "Shuffle letters")
                        }
                        IconButton(onClick = { confirmFinish = true }, enabled = state.playing) {
                            Icon(Icons.Default.Flag, contentDescription = "Finish and score")
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More")
                            }
                            DropdownMenu(menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem({ Text("New game") }, { menuOpen = false; actions.newGame() })
                                DropdownMenuItem({ Text("Saved games") }, { menuOpen = false; actions.savedGames() })
                                DropdownMenuItem({ Text("Options") }, { menuOpen = false; actions.options() })
                                DropdownMenuItem({ Text("Help") }, { menuOpen = false; actions.help() })
                            }
                        }
                    },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when {
                    state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    game == null -> NoGame(actions.newGame, Modifier.align(Alignment.Center))
                    else -> GameLayout(state, game, settings, actions, onLookUp = { lookUp = it })
                }
            }
        }
    }

    if (confirmFinish) {
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text("Finish this game?") },
            text = { Text("You'll see the words you missed.") },
            confirmButton = { TextButton({ confirmFinish = false; actions.finish() }) { Text("Finish") } },
            dismissButton = { TextButton({ confirmFinish = false }) { Text("Keep playing") } },
        )
    }
    lookUp?.let { word ->
        AlertDialog(
            onDismissRequest = { lookUp = null },
            title = { Text(word) },
            text = { Text("Look up the definition? This uses the internet.") },
            confirmButton = { TextButton({ lookUp = null; actions.define(word) }) { Text("Look up") } },
            dismissButton = { TextButton({ lookUp = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun NoGame(onNewGame: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("No game in progress", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onNewGame) { Text("New game") }
    }
}

/** What the word box shows when idle: the rating once the game is over. */
private fun restingText(game: GameState): String = when {
    !game.finished -> ""
    game.complete -> "COMPLETE!"
    game.rating != null -> game.rating!!.label.uppercase() + "!"
    game.timed && game.remainingMs == 0L -> "TIME'S UP!"
    else -> "FINISHED"
}

@Composable
private fun GameLayout(
    state: GameUiState,
    game: GameState,
    settings: Settings,
    actions: GameActions,
    onLookUp: (String) -> Unit,
) {
    val entry: @Composable (Modifier) -> Unit = { m ->
        WordEntry(
            word = state.currentWord,
            flash = state.flash,
            restingText = restingText(game),
            enabled = state.playing,
            sounds = settings.sounds,
            onDelete = actions.delete,
            onClear = actions.clear,
            onSubmit = actions.submit,
            modifier = m,
        )
    }
    val click = rememberClick(settings.sounds)
    val grid: @Composable (Modifier) -> Unit = { m ->
        LetterGrid(
            game.puzzle.letters, state.selection, enabled = state.playing,
            onTap = { click(); actions.tapLetter(it) }, modifier = m,
        )
    }
    val timer: @Composable () -> Unit = {
        if (game.timed && !game.finished) TimerBar(game, Modifier.fillMaxWidth())
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        val wide = maxWidth > maxHeight && maxWidth >= 560.dp
        if (wide) {
            // Landscape and large screens: grid and controls on one side, words on
            // the other. The grid goes on the left unless the player chose the right.
            Row(Modifier.fillMaxSize().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                val controls: @Composable () -> Unit = {
                    Column(
                        Modifier.fillMaxHeight().widthIn(max = 520.dp).weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        grid(Modifier.weight(1f, fill = false))
                        entry(Modifier.fillMaxWidth())
                        timer()
                    }
                }
                val words: @Composable () -> Unit = {
                    Column(Modifier.fillMaxHeight().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TargetsPanel(game, Modifier.fillMaxWidth(), horizontal = true)
                        WordList(game, onLookUp, Modifier.weight(1f).fillMaxWidth())
                    }
                }
                if (settings.gridOnRight) {
                    words()
                    controls()
                } else {
                    controls()
                    words()
                }
            }
        } else {
            // Portrait: targets beside the grid, as in the original.
            val top: @Composable () -> Unit = {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    TargetsPanel(game, Modifier.weight(0.4f))
                    grid(Modifier.weight(0.6f))
                }
            }
            val words: @Composable (Modifier) -> Unit = { m -> WordList(game, onLookUp, m.fillMaxWidth()) }
            Column(
                Modifier.fillMaxSize().widthIn(max = 640.dp).align(Alignment.TopCenter),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (settings.gridAtBottom) {
                    words(Modifier.weight(1f))
                    timer()
                    entry(Modifier.fillMaxWidth())
                    top()
                    Spacer(Modifier.height(4.dp))
                } else {
                    top()
                    timer()
                    entry(Modifier.fillMaxWidth())
                    words(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Shown on the game screen's menu and the new game screen. */
@Composable
fun HelpDialog(versionName: String, onChanges: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("How to play") },
        text = {
            ScrollingText(
                listOf(
                    "Your goal" to "How many words of four letters or more can you make from the letters in the grid?\n\n" +
                        "Each letter can only be used once, and each word must contain the centre letter. " +
                        "Every puzzle has at least one nine-letter word.\n\n" +
                        "No plurals or other words made by adding 's' (like CATS or RUNS), no foreign words, " +
                        "no words with an initial capital, no hyphenated words.",
                    "Playing" to "Tap letters in the grid to make a word, then Submit. The ⌫ button deletes a letter; " +
                        "hold it to clear the word.\n\n" +
                        "Tap a word in your list to look up its definition.\n\n" +
                        "When the timer runs out, the words you missed are shown. In an untimed game, use the flag " +
                        "button to finish and see how you did.\n\n" +
                        "Your game is saved whenever you leave the app.",
                    "Version" to versionName,
                    "SMH Target Time" to "The newspaper puzzle comes from the Sydney Morning Herald's website " +
                        "(smh.com.au), using its word list and targets. The latest puzzle and the past week are available; " +
                        "each is downloaded when you first open it.",
                    "Privacy" to "This app does not collect or transmit any personal data. It downloads newspaper puzzles " +
                        "from smh.com.au and looks up definitions on dict.org.",
                    "Licence" to "GNU General Public License v3\nhttps://www.gnu.org/licenses/gpl-3.0.en.html",
                    "Word list" to "Built from the English Speller Database (github.com/en-wl/wordlist), " +
                        "which credits Alan Beale's 12dicts and ENABLE2K lists.\n\n" +
                        "Copyright 2000-2026 by Kevin Atkinson" + "\n\n" +
                        "Permission to use, copy, modify, distribute, and sell any part of the English Speller Database (ESDB, previously known as SCOWLv2), or word lists created from it, is hereby granted without fee, provided that the above copyright notice appears in all copies and that both the above copyright notice and this notice appear in supporting documentation. Kevin Atkinson makes no representations about the suitability of this database for any purpose. It is provided \"as is\" without express or implied warranty.",
                    "Project" to "https://github.com/buxtronix/target",
                    "Author" to "Ben Buxton",
                ),
            )
        },
        confirmButton = { TextButton(onDismiss) { Text("Close") } },
        dismissButton = { TextButton(onChanges) { Text("What's new") } },
    )
}

private val CHANGES = listOf(
    "v2.0" to "Rebuilt for modern Android: new look, dark mode, landscape and tablet layouts, and a proper menu bar. " +
        "The SMH Target Time puzzle is back: play the latest one or any from the past week. " +
        "New, larger word list that leaves out plurals properly.",
    "v1.60" to "Updated for current Android versions. Shuffled grids are saved, definition lookups retry when a dictionary server is down.",
    "v1.59" to "Tablet issues fixed.",
    "v1.58" to "Layout improvements, restored menu access, grid shuffle.",
    "v1.56" to "Timer fixes. Now GPLv3.",
    "v1.55" to "Fixed grid size issue.",
    "v1.52" to "smh.com.au puzzle is no more. Plus bug fixes.",
    "v1.51" to "Remember timed game selection.",
    "v1.50" to "Multiple saved games.",
    "v1.4" to "All new dictionary, UI enhancements, better definition search.",
    "v1.3" to "UI enhancements, timed game mode, speedups.",
    "v1.2" to "Game size selection, appearance improved, added changelog.",
    "v1.1" to "Realtime scoring, better appearance, improved word list.",
)

@Composable
fun ChangesDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("What's new") },
        text = {
            ScrollingText(
                listOf("" to "Thanks for playing Target!") + CHANGES +
                    ("Bugs or requests?" to "Please report them on the project page:\nhttps://github.com/buxtronix/target"),
            )
        },
        confirmButton = { TextButton(onDismiss) { Text("Close") } },
    )
}

@Composable
private fun ScrollingText(sections: List<Pair<String, String>>) {
    androidx.compose.foundation.lazy.LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 4.dp),
    ) {
        items(sections.size) { i ->
            val (title, body) = sections[i]
            Column {
                if (title.isNotEmpty()) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(body, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Start)
            }
        }
    }
}
