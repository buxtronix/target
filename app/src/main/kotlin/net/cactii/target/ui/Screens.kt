package net.cactii.target.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.launch
import net.cactii.target.DailyDay
import net.cactii.target.TargetDailyDay
import net.cactii.target.data.DefinitionResult
import net.cactii.target.data.DictClient
import net.cactii.target.data.KeptGame
import net.cactii.target.data.SaveStore
import net.cactii.target.data.Settings
import net.cactii.target.data.ThemeMode
import net.cactii.target.game.BandStats
import net.cactii.target.game.DailyId
import net.cactii.target.game.GameKind
import net.cactii.target.game.GameRecord
import net.cactii.target.game.KindStats
import net.cactii.target.game.StatsSummary
import net.cactii.target.game.Difficulty
import net.cactii.target.game.GameState
import net.cactii.target.game.PuzzleDates
import net.cactii.target.game.SmhPuzzle
import net.cactii.target.game.Spelling

/** A screen with a title, and a back arrow unless [onBack] is null, over the paper background. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubScreen(
    title: String,
    onBack: (() -> Unit)?,
    snackbar: SnackbarHostState? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    PaperBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            snackbarHost = { snackbar?.let { SnackbarHost(it) } },
            topBar = {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        if (onBack != null) {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        }
                    },
                    actions = actions,
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            content = content,
        )
    }
}

@Composable
private fun CenteredColumn(padding: PaddingValues, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { content() }
    }
}

// ---- Lobby ----

/** e.g. "12 of 33 found", or "Finished · Good · 22 of 33". */
fun progressText(game: GameState?): String = when {
    game == null -> "Not started"
    game.finished -> listOfNotNull("Finished", game.rating?.label, "${game.correctCount} of ${game.puzzle.answers.size}")
        .joinToString(" · ")
    else -> "${game.correctCount} of ${game.puzzle.answers.size} found"
}

@Composable
private fun cardColors() = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))

/** The timed-game switch. Only random puzzles can be timed; daily and newspaper puzzles never are. */
@Composable
private fun TimedSwitch(timed: Boolean, onTimed: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        Modifier.fillMaxWidth().toggleable(timed, role = Role.Switch, onValueChange = onTimed).then(modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Timed game", style = MaterialTheme.typography.titleMedium)
            Text(
                "Beat the clock. Each word found adds time.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = timed, onCheckedChange = null)
    }
}

/** A game's name for lists: "Daily #72", "SMH Target Time · Monday 9 November" or "Random puzzle". */
fun gameName(game: GameState): String =
    puzzleSubtitle(game.puzzle) ?: if (game.timed) "Timed random puzzle" else "Random puzzle"

/** What a game's button says: Playing, Play, Resume or Review. */
private fun actionLabel(game: GameState?, current: Boolean = false) = when {
    current -> "Playing"
    game == null -> "Play"
    game.finished -> "Review"
    else -> "Resume"
}

/**
 * The lobby: the app's home screen, titled "Target". The current game to
 * continue, the daily, newspaper and random puzzles, and the player's other
 * games. Back from here leaves the app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LobbyScreen(
    settings: Settings,
    current: GameState?,
    currentLocked: Boolean,
    /** The current game is a day's own copy of a daily or newspaper puzzle, not a kept file. */
    currentIsDay: Boolean,
    smhDays: List<DailyDay>,
    dailyDays: List<TargetDailyDay>,
    kept: List<KeptGame>,
    message: String?,
    onMessageShown: () -> Unit,
    onRefresh: () -> Unit,
    onContinue: () -> Unit,
    onTimed: (Boolean) -> Unit,
    onStart: (Difficulty, Boolean) -> Unit,
    onPlayDaily: (DailyId) -> Unit,
    onOpenDaily: () -> Unit,
    onPlaySmh: (String) -> Unit,
    onOpenSmh: () -> Unit,
    onOpenKept: (String) -> Unit,
    onLock: (String, Boolean) -> Unit,
    onDelete: suspend (String) -> Boolean,
    onUndoDelete: () -> Unit,
    onOptions: () -> Unit,
    onHelp: () -> Unit,
    onStats: () -> Unit,
) {
    var difficulty by rememberSaveable { mutableStateOf<Difficulty?>(null) }
    var confirmDelete by remember { mutableStateOf<KeptGame?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { onRefresh() }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it, withDismissAction = true)
            onMessageShown()
        }
    }
    val delete: (KeptGame) -> Unit = { game ->
        scope.launch {
            if (onDelete(game.key)) {
                val result = snackbar.showSnackbar("Game deleted", actionLabel = "Undo", duration = SnackbarDuration.Long)
                if (result == SnackbarResult.ActionPerformed) onUndoDelete()
            }
        }
    }
    val today = dailyDays.firstOrNull()
    val latest = smhDays.firstOrNull()
    // Unfinished past days, other than the one being played.
    val pastDaily = dailyDays.drop(1).filter { d ->
        d.game?.finished == false && !(currentIsDay && current?.puzzle?.source == d.id.source)
    }
    val pastSmh = smhDays.drop(1).filter { d ->
        d.game?.finished == false && !(currentIsDay && current?.puzzle?.date == d.date)
    }

    SubScreen(
        "Target", onBack = null, snackbar = snackbar,
        actions = { IconButton(onClick = onStats) { Icon(Icons.Default.BarChart, contentDescription = "Stats") } },
    ) { padding ->
        CenteredColumn(padding) {
            current?.let { game -> ContinueCard(game, currentLocked, onContinue) }

            SectionHeading("New game")

            Card(colors = cardColors()) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(
                        "Daily puzzle",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    )
                    Text(
                        "A new puzzle every day, the same for everyone. No timer.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    if (today == null) CircularProgressIndicator(Modifier.padding(16.dp).size(24.dp))
                    today?.let { day ->
                        TargetDailyRow(day, today = true, current = currentIsDay && day.id.source == current?.puzzle?.source) {
                            onPlayDaily(day.id)
                        }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    ListItem(
                        headlineContent = { Text("Past week") },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable(onClick = onOpenDaily),
                    )
                }
            }

            // Laid out like the daily puzzle card: the latest day to play, then the past week.
            Card(colors = cardColors()) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(
                        SmhPuzzle.SOURCE_NAME,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    )
                    Text(
                        "The Sydney Morning Herald's puzzle, downloaded from smh.com.au. No timer.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    if (latest == null) CircularProgressIndicator(Modifier.padding(16.dp).size(24.dp))
                    latest?.let { day ->
                        DailyRow(day, latest = true, current = currentIsDay && day.date == current?.puzzle?.date) {
                            onPlaySmh(day.date)
                        }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    ListItem(
                        headlineContent = { Text("Past week") },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable(onClick = onOpenSmh),
                    )
                }
            }

            Card(colors = cardColors()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Random puzzle", style = MaterialTheme.typography.titleMedium)
                    Text("How many words to find?", style = MaterialTheme.typography.bodyMedium)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        Difficulty.entries.forEachIndexed { i, d ->
                            SegmentedButton(
                                selected = difficulty == d,
                                onClick = { difficulty = d },
                                shape = SegmentedButtonDefaults.itemShape(i, Difficulty.entries.size),
                            ) { Text(d.label) }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${settings.spelling.label} spelling",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onOptions) { Text("Change") }
                    }
                    TimedSwitch(settings.timedGame, onTimed)
                    Button(
                        onClick = { difficulty?.let { onStart(it, settings.timedGame) } },
                        enabled = difficulty != null,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text(if (difficulty == null) "Choose a word count" else "Start random puzzle") }
                }
            }

            if (pastDaily.isNotEmpty() || pastSmh.isNotEmpty() || kept.isNotEmpty()) {
                SectionHeading("Your games")
                Card(colors = cardColors()) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        pastDaily.forEach { day -> TargetDailyRow(day, today = false, current = false) { onPlayDaily(day.id) } }
                        pastSmh.forEach { day ->
                            DailyRow(day, latest = false, current = false, named = true) { onPlaySmh(day.date) }
                        }
                        kept.forEach { game ->
                            KeptRow(
                                game,
                                onOpen = { onOpenKept(game.key) },
                                onLock = { onLock(game.key, !game.locked) },
                                onDelete = { if (game.locked) confirmDelete = game else delete(game) },
                            )
                        }
                        if (kept.isNotEmpty()) {
                            Text(
                                "Your ${SaveStore.MAX_RECENT} most recent unfinished random games are kept. Lock one to keep it.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOptions, Modifier.weight(1f)) { Text("Options") }
                OutlinedButton(onClick = onHelp, Modifier.weight(1f)) { Text("How to play") }
            }
        }
    }
    confirmDelete?.let { game ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete this locked game?") },
            text = { Text(gameName(game.state) + " · " + progressText(game.state)) },
            confirmButton = { TextButton({ confirmDelete = null; delete(game) }) { Text("Delete") } },
            dismissButton = { TextButton({ confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

/** "Played just now", "Played 5 minutes ago", "Played yesterday"... */
private fun playedText(at: Long): String {
    val now = System.currentTimeMillis()
    return if (now - at < DateUtils.MINUTE_IN_MILLIS) "Played just now"
    else "Played " + DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS)
}

/**
 * The game to go back to. An unfinished game stands out (tinted, with a solid
 * button); a finished one is plain, as there's nothing to carry on with.
 */
@Composable
private fun ContinueCard(game: GameState, locked: Boolean, onContinue: () -> Unit) {
    val highlight = !game.finished
    val colors = if (highlight) {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    } else cardColors()
    val text = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Card(colors = colors) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Text(
                if (highlight) "Continue playing" else "Last game",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (highlight) FontWeight.Bold else null,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
            ListItem(
                leadingContent = { if (game.puzzle.isRandom) GridThumb(game) },
                headlineContent = { GameName(game, locked) },
                supportingContent = { Progress(game) },
                trailingContent = {
                    if (highlight) {
                        Button(onClick = onContinue) { Text("Continue") }
                    } else {
                        FilledTonalButton(onClick = onContinue) { Text("Review") }
                    }
                },
                colors = ListItemDefaults.colors(
                    containerColor = Color.Transparent,
                    headlineColor = text,
                    leadingIconColor = text,
                    supportingColor = text.copy(alpha = 0.8f),
                ),
                modifier = Modifier.clickable(onClickLabel = "Continue ${gameName(game)}", onClick = onContinue),
            )
        }
    }
}

/** A heading over a group of lobby cards, e.g. "New game". */
@Composable
private fun SectionHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp).semantics { heading() },
    )
}

/** A small, untappable picture of a game's grid, so random games can be told apart. */
@Composable
private fun GridThumb(game: GameState) {
    LetterGrid(game.puzzle.letters, emptyList(), enabled = false, onTap = {}, modifier = Modifier.size(48.dp))
}

@Composable
private fun GameName(game: GameState, locked: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (locked) {
            Icon(Icons.Default.Lock, contentDescription = "Locked", modifier = Modifier.padding(end = 4.dp).size(16.dp))
        }
        Text(gameName(game))
    }
}

/** A kept game in the lobby: lock toggle (random games), Delete in a menu. */
@Composable
private fun KeptRow(game: KeptGame, onOpen: () -> Unit, onLock: () -> Unit, onDelete: () -> Unit) {
    val state = game.state
    val action = actionLabel(state)
    var menuOpen by remember { mutableStateOf(false) }
    ListItem(
        leadingContent = { if (state.puzzle.isRandom) GridThumb(state) },
        headlineContent = { GameName(state, game.locked) },
        supportingContent = {
            Column {
                Progress(state)
                Text(
                    playedText(game.lastPlayed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More for ${gameName(state)}")
                    }
                    DropdownMenu(menuOpen, onDismissRequest = { menuOpen = false }) {
                        // Only random games can be unlocked; other locked games come from old saved games.
                        if (state.puzzle.isRandom) {
                            DropdownMenuItem(
                                { Text(if (game.locked) "Unlock" else "Lock") },
                                { menuOpen = false; onLock() },
                                leadingIcon = {
                                    Icon(if (game.locked) Icons.Default.LockOpen else Icons.Default.Lock, contentDescription = null)
                                },
                            )
                        }
                        DropdownMenuItem(
                            { Text("Delete") },
                            { menuOpen = false; onDelete() },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                        )
                    }
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClickLabel = "$action ${gameName(state)}", onClick = onOpen),
    )
}

/** The newspaper puzzle: the latest one and the past week, with progress on each. */
@Composable
fun SmhScreen(
    daily: List<DailyDay>,
    currentDate: String?,
    onRefreshDaily: () -> Unit,
    onPlay: (String) -> Unit,
    onRestart: (String) -> Unit,
    onBack: () -> Unit,
) {
    LaunchedEffect(Unit) { onRefreshDaily() }
    var restartDay by remember { mutableStateOf<DailyDay?>(null) }
    SubScreen(SmhPuzzle.SOURCE_NAME, onBack) { padding ->
        CenteredColumn(padding) {
            Text(
                "The Sydney Morning Herald's daily puzzle, with its own word list and targets. " +
                    "No timer. Each day is downloaded from smh.com.au when you first open it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Card(colors = cardColors()) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    if (daily.isEmpty()) CircularProgressIndicator(Modifier.padding(16.dp).size(24.dp))
                    daily.forEachIndexed { i, day ->
                        if (i == 1) {
                            Text(
                                "Past week",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                            )
                        }
                        DailyRow(
                            day, latest = i == 0, current = day.date == currentDate,
                            onRestart = { restartDay = day },
                        ) { onPlay(day.date) }
                    }
                }
            }
        }
    }
    restartDay?.let { day ->
        day.game?.let { game ->
            RestartDialog(
                game,
                onConfirm = { restartDay = null; onRestart(day.date) },
                onDismiss = { restartDay = null },
            )
        }
    }
}

/**
 * A puzzle's progress line and, once its nine-letter word has been found, that
 * word in a green chip. Nothing is shown for a word not yet found, so it isn't given away.
 */
@Composable
private fun Progress(game: GameState?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(progressText(game))
        game?.nineLetterFound?.forEach { word -> NineLetterChip(word) }
    }
}

@Composable
private fun DailyRow(
    day: DailyDay,
    latest: Boolean,
    current: Boolean,
    /** Says it's the newspaper puzzle, for lists that mix puzzles. */
    named: Boolean = false,
    onRestart: (() -> Unit)? = null,
    onPlay: () -> Unit,
) {
    val action = actionLabel(day.game, current)
    ListItem(
        headlineContent = {
            Text(
                when {
                    named -> "${SmhPuzzle.SOURCE_NAME} · ${day.label}"
                    latest -> "Latest · ${day.label}"
                    else -> day.label
                },
            )
        },
        supportingContent = { Progress(day.game) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Started puzzles can be played again from scratch, e.g. by someone else.
                if (day.game != null && onRestart != null) {
                    IconButton(onClick = onRestart) {
                        Icon(Icons.Default.Replay, contentDescription = "Restart ${day.label}")
                    }
                }
                if (latest) {
                    FilledTonalButton(onClick = onPlay) { Text(action) }
                } else {
                    Text(action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClickLabel = "$action ${day.label}", onClick = onPlay),
    )
}

// ---- Built-in daily puzzles ----

/** The built-in daily puzzle: today's and the past week's, with progress on each. */
@Composable
fun TargetDailyScreen(
    days: List<TargetDailyDay>,
    currentSource: String?,
    onRefresh: () -> Unit,
    onPlay: (DailyId) -> Unit,
    onRestart: (DailyId) -> Unit,
    onBack: () -> Unit,
) {
    LaunchedEffect(Unit) { onRefresh() }
    var restart by remember { mutableStateOf<Pair<DailyId, GameState>?>(null) }
    SubScreen("Daily puzzle", onBack) { padding ->
        CenteredColumn(padding) {
            Text(
                "A new puzzle every day at midnight, the same for everyone, with about 20 to 40 words to find. " +
                    "No timer. Answers follow your spelling setting.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Card(colors = cardColors()) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    if (days.isEmpty()) CircularProgressIndicator(Modifier.padding(16.dp).size(24.dp))
                    days.forEachIndexed { i, day ->
                        if (i == 1) {
                            Text(
                                "Past week",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                            )
                        }
                        TargetDailyRow(
                            day, today = i == 0, current = day.id.source == currentSource,
                            onRestart = day.game?.let { g -> { restart = day.id to g } },
                        ) { onPlay(day.id) }
                    }
                }
            }
        }
    }
    restart?.let { (id, game) ->
        RestartDialog(
            game,
            onConfirm = { restart = null; onRestart(id) },
            onDismiss = { restart = null },
        )
    }
}

@Composable
private fun TargetDailyRow(
    day: TargetDailyDay,
    today: Boolean,
    current: Boolean,
    onRestart: (() -> Unit)? = null,
    onPlay: () -> Unit,
) {
    val game = day.game
    val action = actionLabel(game, current)
    val name = (if (today) "Today" else day.label) + " · ${day.id.title}"
    ListItem(
        headlineContent = { Text(name) },
        supportingContent = { Progress(game) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onRestart != null) {
                    IconButton(onClick = onRestart) {
                        Icon(Icons.Default.Replay, contentDescription = "Restart ${day.id.title}")
                    }
                }
                if (today) {
                    FilledTonalButton(onClick = onPlay) { Text(action) }
                } else {
                    Text(action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClickLabel = "$action ${day.id.title}", onClick = onPlay),
    )
}

// ---- Stats ----

private fun percent(share: Double) = "${(share * 100).roundToInt()}%"

/** A game's name in stats: "Daily #15", "Monday 9 November" or "Random". */
private fun recordName(r: GameRecord): String = when (r.kind) {
    GameKind.DAILY -> "Daily #" + r.key.substringAfter(':')
    GameKind.SMH -> r.puzzleDate?.let(PuzzleDates::label) ?: r.key
    GameKind.RANDOM -> "Random"
}

/** Stats for each kind of puzzle, and records across them all. */
@Composable
fun StatsScreen(load: suspend () -> StatsSummary, onBack: () -> Unit) {
    val summary by produceState<StatsSummary?>(null) { value = load() }
    SubScreen("Stats", onBack) { padding ->
        CenteredColumn(padding) {
            val s = summary
            if (s == null) {
                CircularProgressIndicator(Modifier.padding(16.dp))
                return@CenteredColumn
            }
            Text(
                s.since?.let { "Since ${PuzzleDates.label(it)}" } ?: "Play a game to start your stats.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            KindStatsCard("Daily puzzle", s.daily)
            KindStatsCard(SmhPuzzle.SOURCE_NAME, s.smh)
            RandomStatsCard(s.random)
            Card(colors = cardColors()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Records", style = MaterialTheme.typography.titleMedium)
                    StatLine("Words found", s.records.wordsFound.toString())
                    StatLine("Nine-letter words found", s.records.nineLetterWords.toString())
                    StatLine("Bonus words found", s.records.bonusWords.toString())
                    StatLine("Longest word", s.records.longest ?: "–")
                }
            }
            Text(
                "A game counts once you've found a word. A restarted puzzle counts only its first attempt.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}

/** A headline figure: a big number over a short label. */
@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun KindStatsCard(title: String, k: KindStats) {
    Card(colors = cardColors(), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (k.played == 0) {
                Text("No games yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            Row {
                StatTile(k.played.toString(), "Played", Modifier.weight(1f))
                StatTile(percent(k.averageShare), "Words found\n(average)", Modifier.weight(1f))
                StatTile("${k.nineLetter}", "Nine-letter\nwords found", Modifier.weight(1f))
            }
            Text("Goal reached", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            GoalBars(k.distribution)
            k.best?.let { b -> StatLine("Best", "${recordName(b)} · ${b.found} of ${b.size}") }
        }
    }
}

/**
 * How many games ended at each goal, as horizontal bars: one series, so one
 * colour, with the count beside each bar in text colour.
 */
@Composable
private fun GoalBars(distribution: List<Pair<String, Int>>) {
    val max = distribution.maxOf { it.second }.coerceAtLeast(1)
    val firstGoal = distribution.getOrNull(1)?.first.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        distribution.forEach { (name, count) ->
            val label = name.ifEmpty { "Below $firstGoal" }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "$label: $count" },
            ) {
                Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(96.dp))
                Box(Modifier.weight(1f).height(18.dp)) {
                    if (count > 0) {
                        Box(
                            Modifier
                                .fillMaxWidth(count.toFloat() / max)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
                Text(
                    count.toString(),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(32.dp),
                )
            }
        }
    }
}

@Composable
private fun RandomStatsCard(bands: List<BandStats>) {
    Card(colors = cardColors(), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Random puzzles", style = MaterialTheme.typography.titleMedium)
            if (bands.all { it.played == 0 }) {
                Text("No games yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            bands.filter { it.played > 0 }.forEach { b ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${b.difficulty.label} words", style = MaterialTheme.typography.labelLarge)
                    Row {
                        StatTile(b.played.toString(), "Played", Modifier.weight(1f))
                        StatTile(percent(b.averageShare), "Average", Modifier.weight(1f))
                        StatTile(percent(b.bestShare), "Best", Modifier.weight(1f))
                    }
                    if (b.timedPlayed > 0) {
                        StatLine(
                            "Timed games: ${b.timedPlayed}",
                            "Most words: ${b.timedMostWords}",
                        )
                    }
                }
            }
        }
    }
}

// ---- Options ----

@Composable
fun OptionsScreen(
    settings: Settings,
    onTheme: (ThemeMode) -> Unit,
    onSpelling: (Spelling) -> Unit,
    onKeepScreenOn: (Boolean) -> Unit,
    onSounds: (Boolean) -> Unit,
    onHaptics: (Boolean) -> Unit,
    onLengthHints: (Boolean) -> Unit,
    onGridOnRight: (Boolean) -> Unit,
    onShowIncorrect: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    var pickTheme by remember { mutableStateOf(false) }
    var pickSpelling by remember { mutableStateOf(false) }
    val itemColors = ListItemDefaults.colors(containerColor = Color.Transparent)
    SubScreen("Options", onBack) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            // Scrolls so every option is reachable in landscape.
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())) {
                ListItem(
                    headlineContent = { Text("Theme") },
                    supportingContent = { Text(settings.theme.label) },
                    colors = itemColors,
                    modifier = Modifier.clickable(onClickLabel = "Choose theme") { pickTheme = true },
                )
                ListItem(
                    headlineContent = { Text("Spelling") },
                    supportingContent = { Text(settings.spelling.label) },
                    colors = itemColors,
                    modifier = Modifier.clickable(onClickLabel = "Choose spelling") { pickSpelling = true },
                )
                SwitchItem("Keep screen on", "While the game is open", settings.keepScreenOn, onKeepScreenOn)
                SwitchItem("Sounds", "Click when tapping letters and buttons", settings.sounds, onSounds)
                SwitchItem("Vibration", "Buzz for letters, words and goals", settings.haptics, onHaptics)
                SwitchItem("Words by length", "Show how many words of each length there are to find", settings.lengthHints, onLengthHints)
                SwitchItem("Show incorrect words", "Keep words that aren't in the list, crossed out", settings.showIncorrectWords, onShowIncorrect)
                SwitchItem("Grid on the right", "In landscape, put the grid to the right of your words", settings.gridOnRight, onGridOnRight)
            }
        }
    }
    if (pickTheme) {
        ChoiceDialog("Theme", ThemeMode.entries, settings.theme, { it.label }, onTheme) { pickTheme = false }
    }
    if (pickSpelling) {
        ChoiceDialog("Spelling", Spelling.entries, settings.spelling, { it.label }, onSpelling) { pickSpelling = false }
    }
}

@Composable
private fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(option == selected, role = Role.RadioButton) {
                                onSelect(option); onDismiss()
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == selected, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(label(option))
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SwitchItem(title: String, summary: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(summary) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange),
    )
}

// ---- Definition ----

@Composable
fun DefinitionScreen(word: String, onBack: () -> Unit) {
    val context = LocalContext.current
    var attempt by remember { mutableIntStateOf(0) }
    val result by produceState<DefinitionResult?>(null, word, attempt) {
        value = null
        value = DictClient.define(word.lowercase())
    }
    SubScreen(word, onBack) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (val r = result) {
                    null -> item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(24.dp))
                            Spacer(Modifier.width(12.dp))
                            Text("Looking up on dict.org…")
                        }
                    }
                    is DefinitionResult.Found -> items(r.definitions) { d ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))) {
                            Column(Modifier.padding(16.dp)) {
                                Text(d.source, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(8.dp))
                                Text(d.text, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Serif)
                            }
                        }
                    }
                    DefinitionResult.NotFound -> item { Text("No definition found on dict.org.") }
                    DefinitionResult.Error -> item {
                        Column {
                            Text("Couldn't reach dict.org.")
                            TextButton(onClick = { attempt++ }) { Text("Try again") }
                        }
                    }
                }
                if (result != null) {
                    item {
                        OutlinedButton(
                            onClick = {
                                val uri = Uri.parse("https://www.google.com/search?q=define:" + Uri.encode(word.lowercase()))
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                } catch (e: ActivityNotFoundException) {
                                    Toast.makeText(context, "No web browser available", Toast.LENGTH_SHORT).show()
                                }
                            },
                        ) { Text("Search Google") }
                    }
                }
            }
        }
    }
}
