package net.cactii.target.ui

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import net.cactii.target.GameUiState
import net.cactii.target.data.Settings
import net.cactii.target.game.DailyId
import net.cactii.target.game.DailyPuzzles
import net.cactii.target.game.GameRecord
import net.cactii.target.game.Stats
import net.cactii.target.game.GameState
import net.cactii.target.game.Puzzle
import net.cactii.target.game.PuzzleDates
import net.cactii.target.game.SmhPuzzle

/** e.g. "SMH Target Time · Sunday 8 November" or "Daily #72"; null for a random puzzle. */
fun puzzleSubtitle(puzzle: Puzzle): String? =
    DailyId.parse(puzzle.source)?.title
        ?: puzzle.date?.let { "${SmhPuzzle.SOURCE_NAME} · ${PuzzleDates.label(it)}" }

/** A daily puzzle's result to share, with its time if the player chose that. */
fun shareTextFor(game: GameState, record: GameRecord?, settings: Settings): String? =
    DailyPuzzles.shareText(game, record?.takeIf { settings.shareTime }?.let(Stats::shareTime))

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
    /** Goes to the lobby (the home screen). */
    val lobby: () -> Unit,
    /** Locks or unlocks the current random game, so it's kept until deleted. */
    val keep: (Boolean) -> Unit,
    /** The game's active time; read only where it's shown, as it changes often. */
    val elapsed: State<Long>,
    /** The game screen has celebrated a trophy event (by id). */
    val trophyShown: (Long) -> Unit,
    val options: () -> Unit,
    val help: () -> Unit,
    val define: (String) -> Unit,
    /** Starts the current newspaper or daily puzzle again from scratch. */
    val restart: () -> Unit,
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
        // It opens with a welcome unless the home screen's tour has already given one.
        if (showTour && state.game != null && !state.loading) {
            TourOverlay(tourTargets, onTourDone, welcome = !settings.lobbyTourSeen)
        }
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
                            val subtitle = game?.puzzle?.let(::puzzleSubtitle) ?: if (state.locked) "Kept game" else null
                            subtitle?.let {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (state.locked) {
                                        Icon(
                                            Icons.Default.Lock, contentDescription = "Kept",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(end = 4.dp).size(12.dp),
                                        )
                                    }
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = actions.lobby, modifier = Modifier.tourTarget(TourStep.LOBBY)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Home screen")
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
                                if (game?.puzzle?.isRandom == true && state.home != null) {
                                    DropdownMenuItem(
                                        { Text("Keep this game") },
                                        { menuOpen = false; actions.keep(!state.locked) },
                                        trailingIcon = {
                                            Checkbox(checked = state.locked, onCheckedChange = null)
                                        },
                                    )
                                }
                                // Nothing to restart until a word has been entered.
                                if (game?.started == true && (game.puzzle.date != null || DailyId.parse(game.puzzle.source) != null)) {
                                    DropdownMenuItem({ Text("Restart puzzle") }, { menuOpen = false; confirmRestart = true })
                                }
                                game?.let { shareTextFor(it, state.record, settings) }?.let { text ->
                                    DropdownMenuItem({ Text("Share result") }, { menuOpen = false; shareResult(context, text) })
                                }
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
                    game == null -> NoGame(actions.lobby, Modifier.align(Alignment.Center))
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
private fun NoGame(onLobby: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("No game in progress", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onLobby) { Text("Choose a puzzle") }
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

/** Shown from the game screen's menu and the lobby. */
@Composable
fun HelpDialog(versionName: String, onChanges: () -> Unit, onDismiss: () -> Unit, onTour: (() -> Unit)? = null) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("How to play") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Make as many words as you can from the nine letters. Every word must use the middle letter. " +
                        "Words need at least four letters. Use each letter only once.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "No plurals ending in S (verb forms like BATS are fine), no names and no hyphenated words.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (onTour != null) {
                    FilledTonalButton(onClick = onTour, modifier = Modifier.fillMaxWidth()) { Text("Take the tour") }
                }
                Column {
                    HelpSection("Word rules") {
                        "A word counts if it has at least four letters, uses the middle letter, and uses each " +
                            "letter in the grid no more than once.\n\n" +
                            "Not allowed: names and other words that start with a capital letter; abbreviations; " +
                            "words with hyphens or apostrophes; rude and offensive words; plurals ending in S, " +
                            "such as CATS and TOWNS. Verb forms ending in S do count, so BATS (\"she bats first\") " +
                            "and RUNS are fine.\n\n" +
                            "Allowed: words that end in S but aren't plurals (NEWS, GLASS, SERIES, BLUES); plurals " +
                            "that don't end in S (GEESE, CHILDREN, DATA); words with accents, typed without them (CAFE).\n\n" +
                            "Bonus words: rarer words are accepted as bonus words. They show a gold star but don't " +
                            "count towards your goals.\n\n" +
                            "Spelling: choose British or American spelling in Options. Words spelt the other way " +
                            "(COLOR in British, COLOUR in American) aren't accepted.\n\n" +
                            "SMH puzzles use the newspaper's own word list."
                    }
                    HelpSection("Game types") {
                        "Daily puzzle: a new puzzle every day, the same for everyone.\n\n" +
                            "Random puzzle: choose how many words to find. You can play against the clock.\n\n" +
                            "SMH Target Time (switch it on in Options): the Sydney Morning Herald's puzzle, " +
                            "downloaded from smh.com.au. It uses the paper's own word list and goals. " +
                            "Target isn't affiliated with the SMH."
                    }
                    HelpSection("Your games") {
                        "The home screen's Your games tab has the past week's daily and SMH puzzles, " +
                            "and your 5 most recently played unfinished random puzzles. Lock a random game " +
                            "to keep it until you delete it, finished or not. The Stats tab has your stats, and " +
                            "the trophy icon at the top shows the trophies you've earned: Bronze, Silver, Gold and Platinum."
                    }
                    HelpSection("Privacy") {
                        "This app doesn't collect or send any personal data. It downloads SMH puzzles from " +
                            "smh.com.au and looks up definitions on dict.org."
                    }
                    HelpSection("Word list") {
                        "Built from the English Speller Database (github.com/en-wl/wordlist), " +
                            "which credits Alan Beale's 12dicts and ENABLE2K lists.\n\n" +
                            "Copyright 2000-2026 by Kevin Atkinson\n\n" +
                            "Permission to use, copy, modify, distribute, and sell any part of the English Speller Database (ESDB, previously known as SCOWLv2), or word lists created from it, is hereby granted without fee, provided that the above copyright notice appears in all copies and that both the above copyright notice and this notice appear in supporting documentation. Kevin Atkinson makes no representations about the suitability of this database for any purpose. It is provided \"as is\" without express or implied warranty."
                    }
                    HelpSection("About") {
                        "Version $versionName\n" +
                            "By Ben Buxton\n" +
                            "https://github.com/buxtronix/target\n\n" +
                            "Licensed under the GNU General Public License v3:\n" +
                            "https://www.gnu.org/licenses/gpl-3.0.en.html"
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Close") } },
        dismissButton = { TextButton(onChanges) { Text("What's new") } },
    )
}

/** A section of Help that opens when tapped, for things most players won't need. */
@Composable
private fun HelpSection(title: String, body: () -> String) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    Column {
        HorizontalDivider()
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (open) "Close $title" else "Open $title") { open = !open }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Icon(Icons.Default.ExpandMore, contentDescription = null, modifier = Modifier.rotate(turn))
        }
        AnimatedVisibility(open) {
            Text(body(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 12.dp))
        }
    }
}

private val CHANGES = listOf(
    "v2.0" to "Rebuilt from the ground up for modern Android.\n" +
        "• A daily puzzle, the same for everyone, with the past week to catch up on.\n" +
        "• A home screen: carry on with your game, start another, or go back to an earlier one. " +
        "Unfinished games are kept for you, and you can lock one to keep it.\n" +
        "• Stats for each kind of puzzle, including your times to each goal.\n" +
        "• Streaks for playing every day, with shields that cover a missed day.\n" +
        "• Trophies to earn: Bronze, Silver, Gold and Platinum.\n" +
        "• Three themes (Newspaper, Light and Dark), landscape and tablet layouts, and a new icon.\n" +
        "• A new, larger word list. Rarer words count as bonus words.\n" +
        "• The SMH Target Time puzzle can be switched on in Options.",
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
