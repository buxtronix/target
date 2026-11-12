package net.cactii.target.ui

import android.content.Context
import android.content.Intent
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import net.cactii.target.GameUiState
import net.cactii.target.data.Settings
import net.cactii.target.game.DailyId
import net.cactii.target.game.DailyPuzzles
import net.cactii.target.game.GameState
import net.cactii.target.game.Puzzle
import net.cactii.target.game.PuzzleDates
import net.cactii.target.game.SmhPuzzle

/** e.g. "SMH Target Time · Sunday 8 November" or "Daily #72"; null for a random puzzle. */
fun puzzleSubtitle(puzzle: Puzzle): String? =
    DailyId.parse(puzzle.source)?.title
        ?: puzzle.date?.let { "${SmhPuzzle.SOURCE_NAME} · ${PuzzleDates.label(it)}" }

/** Opens the share sheet with a daily puzzle's result. */
fun shareResult(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, "Share result"))
}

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
    /** Starts the current newspaper or daily puzzle again from scratch. */
    val restart: () -> Unit,
    /** Shows the tour of the game screen (offered in debug builds). */
    val tour: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(
    state: GameUiState,
    settings: Settings,
    onMessageShown: () -> Unit,
    actions: GameActions,
    showTour: Boolean = false,
    onTourDone: () -> Unit = {},
) {
    val tourTargets = remember { TourTargets() }
    CompositionLocalProvider(LocalTourTargets provides tourTargets) {
        GameScreenContent(state, settings, onMessageShown, actions)
        // The tour only makes sense over a game.
        if (showTour && state.game != null && !state.loading) TourOverlay(tourTargets, onTourDone)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GameScreenContent(state: GameUiState, settings: Settings, onMessageShown: () -> Unit, actions: GameActions) {
    var menuOpen by remember { mutableStateOf(false) }
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmRestart by remember { mutableStateOf(false) }
    var lookUp by rememberSaveable { mutableStateOf<String?>(null) }
    val game = state.game
    val context = LocalContext.current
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
                            game?.puzzle?.let(::puzzleSubtitle)?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    actions = {
                        IconButton(
                            onClick = { confirmFinish = true }, enabled = state.playing,
                            modifier = Modifier.tourTarget(TourStep.FINISH),
                        ) {
                            Icon(Icons.Default.Flag, contentDescription = "Finish and score")
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }, modifier = Modifier.tourTarget(TourStep.MENU)) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More")
                            }
                            DropdownMenu(menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem({ Text("New game") }, { menuOpen = false; actions.newGame() })
                                if (game?.puzzle?.date != null || DailyId.parse(game?.puzzle?.source) != null) {
                                    DropdownMenuItem({ Text("Restart puzzle") }, { menuOpen = false; confirmRestart = true })
                                }
                                game?.let(DailyPuzzles::shareText)?.let { text ->
                                    DropdownMenuItem({ Text("Share result") }, { menuOpen = false; shareResult(context, text) })
                                }
                                DropdownMenuItem({ Text("Saved games") }, { menuOpen = false; actions.savedGames() })
                                DropdownMenuItem({ Text("Options") }, { menuOpen = false; actions.options() })
                                DropdownMenuItem({ Text("Help") }, { menuOpen = false; actions.help() })
                                // For testing: the tour on demand. Players get it from Help.
                                if (isDebuggable(context)) {
                                    DropdownMenuItem({ Text("Show tour (debug)") }, { menuOpen = false; actions.tour() })
                                }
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
                    else -> PlayLayout(state, game, settings, actions, restingText(game), onLookUp = { lookUp = it })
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
    if (confirmRestart && game != null) {
        RestartDialog(game, onConfirm = { confirmRestart = false; actions.restart() }, onDismiss = { confirmRestart = false })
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

/** Shown on the game screen's menu and the new game screen. */
@Composable
fun HelpDialog(versionName: String, onChanges: () -> Unit, onDismiss: () -> Unit, onTour: (() -> Unit)? = null) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("How to play") },
        text = {
            ScrollingText(
                listOf(
                    "Your goal" to "How many words of four letters or more can you make from the letters in the grid?\n\n" +
                        "Each letter can only be used once, and each word must contain the centre letter. " +
                        "Every puzzle has at least one nine-letter word.\n\n" +
                        "No plurals ending in 's', no foreign words, no words with an initial capital, no hyphenated words.",
                    "Bonus words" to "Rarer words are accepted as ★ bonus words. They don't count towards the goals or " +
                        "the word count, so you're never marked down for missing them. Bonus words you didn't find are " +
                        "listed at the end of the game.",
                    "Daily puzzle" to "A new puzzle every day at midnight, the same for everyone, with about 20 to 40 " +
                        "words to find and no timer. Share your result from the menu.",
                    "Playing" to "Tap letters in the grid to make a word, then Submit. The ⌫ button deletes a letter; " +
                        "hold it to clear the word.\n\n" +
                        "Tap a word in your list to look up its definition.\n\n" +
                        "When the timer runs out, the words you missed are shown. In an untimed game, use the flag " +
                        "button to finish and see how you did.\n\n" +
                        "Your game is saved whenever you leave the app.",
                    "Version" to versionName,
                    "SMH Target Time" to "The newspaper puzzle comes from the Sydney Morning Herald's website " +
                        "(smh.com.au), using its word list and targets. The latest puzzle and the past week are available; " +
                        "each is downloaded when you first open it. There's no timer.",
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
        dismissButton = {
            Row {
                onTour?.let { TextButton(it) { Text("Take the tour") } }
                TextButton(onChanges) { Text("What's new") }
            }
        },
    )
}

/** Whether this is a debug build (the menu then offers developer extras). */
fun isDebuggable(context: Context): Boolean =
    (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0

private val CHANGES = listOf(
    "v2.0" to "Rebuilt for modern Android: new look, dark mode, landscape and tablet layouts, and a proper menu bar. " +
        "The SMH Target Time puzzle is back: play the latest one or any from the past week. " +
        "New, larger word list that leaves out plurals properly. " +
        "A daily puzzle, the same for everyone. Rarer words count as bonus words.",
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

/** Confirms starting a newspaper or daily puzzle again (neither is ever timed). */
@Composable
fun RestartDialog(game: GameState, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val found = game.playerWords.size
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restart this puzzle?") },
        text = {
            Text(
                if (found > 0) "The $found word${if (found == 1) "" else "s"} entered so far will be cleared."
                else "It starts again from the beginning.",
            )
        },
        confirmButton = { TextButton(onConfirm) { Text("Restart") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
