package net.cactii.target.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.foundation.background
import net.cactii.target.TrophyState
import net.cactii.target.TrophyEvent
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Badge
import androidx.compose.material.icons.filled.EmojiEvents
import net.cactii.target.game.DailyPuzzles
import net.cactii.target.game.StreakSummary
import net.cactii.target.game.StreakLevel
import net.cactii.target.game.StreakDay
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.LocalFireDepartment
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
import androidx.compose.runtime.CompositionLocalProvider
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
import net.cactii.target.data.KeepScreen
import net.cactii.target.data.KeptGame
import net.cactii.target.data.SaveStore
import net.cactii.target.data.Settings
import net.cactii.target.data.ThemeMode
import net.cactii.target.game.BandStats
import net.cactii.target.game.DailyId
import net.cactii.target.game.GameKind
import net.cactii.target.game.GameRecord
import net.cactii.target.game.GoalTime
import net.cactii.target.game.Stats
import net.cactii.target.game.Trend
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
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    PaperBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            snackbarHost = { snackbar?.let { SnackbarHost(it) } },
            bottomBar = bottomBar,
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
    game == null || !game.started -> "Not started"
    game.finished -> listOfNotNull("Finished", game.rating?.label, "${game.correctCount} of ${game.puzzle.answers.size}")
        .joinToString(" · ")
    else -> "${game.correctCount} of ${game.puzzle.answers.size} found"
}

@Composable
private fun cardColors() = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))

/** A game's name for lists: "Daily #72", "SMH Target Time · Monday 9 November" or "Random puzzle". */
fun gameName(game: GameState): String =
    puzzleSubtitle(game.puzzle) ?: if (game.timed) "Timed random puzzle" else "Random puzzle"

/**
 * What a game's button says: Play, Resume, Playing (the game in progress) or
 * Review. A finished game is always Review, even when it's the current game.
 */
private fun actionLabel(game: GameState?, current: Boolean = false) = when {
    game?.finished == true -> "Review"
    // Opened but no word entered yet: still just Play, even if it's the game on screen.
    game == null || !game.started -> "Play"
    current -> "Playing"
    else -> "Resume"
}

/** The lobby's tabs. */
enum class LobbyTab(val label: String) {
    PLAY("Play"),
    GAMES("Your games"),
    STATS("Stats"),
}

/**
 * The lobby: the app's home screen, titled "Target", in three tabs. Play has
 * the game to continue and the puzzles to start; Your games has the past week
 * of daily and newspaper puzzles and the kept random games; Stats has the
 * stats. Back goes to Play, then leaves the app.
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
    streaks: Map<GameKind, StreakSummary>,
    trophies: TrophyState,
    /** Trophy tiers reached outside a game, to announce. */
    lobbyTrophies: TrophyEvent?,
    onLobbyTrophiesShown: () -> Unit,
    onTrophies: () -> Unit,
    message: String?,
    onMessageShown: () -> Unit,
    onRefresh: () -> Unit,
    onContinue: () -> Unit,
    onTimed: (Boolean) -> Unit,
    onStart: (Difficulty, Boolean) -> Unit,
    onPlayDaily: (DailyId) -> Unit,
    onRestartDaily: (DailyId) -> Unit,
    onPlaySmh: (String) -> Unit,
    onRestartSmh: (String) -> Unit,
    onOpenKept: (String) -> Unit,
    onLock: (String, Boolean) -> Unit,
    onDelete: suspend (String) -> Boolean,
    onUndoDelete: () -> Unit,
    loadStats: suspend () -> StatsSummary,
    onOptions: () -> Unit,
    onHelp: () -> Unit,
    /** Show the lobby's tour (first run, or from Help). */
    showTour: Boolean = false,
    onTourDone: () -> Unit = {},
) {
    val tourTargets = remember { TourTargets() }
    CompositionLocalProvider(LocalTourTargets provides tourTargets) {
        LobbyContent(
            settings, current, currentLocked, currentIsDay, smhDays, dailyDays, kept, streaks, trophies,
            lobbyTrophies.takeUnless { showTour }, onLobbyTrophiesShown, onTrophies, message, onMessageShown,
            onRefresh, onContinue, onTimed, onStart, onPlayDaily, onRestartDaily, onPlaySmh, onRestartSmh,
            onOpenKept, onLock, onDelete, onUndoDelete, loadStats, onOptions, onHelp, showTour,
        )
        if (showTour) TourOverlay(tourTargets, onTourDone, lobby = true)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LobbyContent(
    settings: Settings,
    current: GameState?,
    currentLocked: Boolean,
    currentIsDay: Boolean,
    smhDays: List<DailyDay>,
    dailyDays: List<TargetDailyDay>,
    kept: List<KeptGame>,
    streaks: Map<GameKind, StreakSummary>,
    trophies: TrophyState,
    lobbyTrophies: TrophyEvent?,
    onLobbyTrophiesShown: () -> Unit,
    onTrophies: () -> Unit,
    message: String?,
    onMessageShown: () -> Unit,
    onRefresh: () -> Unit,
    onContinue: () -> Unit,
    onTimed: (Boolean) -> Unit,
    onStart: (Difficulty, Boolean) -> Unit,
    onPlayDaily: (DailyId) -> Unit,
    onRestartDaily: (DailyId) -> Unit,
    onPlaySmh: (String) -> Unit,
    onRestartSmh: (String) -> Unit,
    onOpenKept: (String) -> Unit,
    onLock: (String, Boolean) -> Unit,
    onDelete: suspend (String) -> Boolean,
    onUndoDelete: () -> Unit,
    loadStats: suspend () -> StatsSummary,
    onOptions: () -> Unit,
    onHelp: () -> Unit,
    touring: Boolean,
) {
    var tab by rememberSaveable { mutableStateOf(LobbyTab.PLAY) }
    // The tour points at the Play tab.
    LaunchedEffect(touring) { if (touring) tab = LobbyTab.PLAY }
    // Streaks show on the row for today's puzzle.
    val todayDate = remember(dailyDays) { DailyPuzzles.today() }
    BackHandler(enabled = tab != LobbyTab.PLAY) { tab = LobbyTab.PLAY }
    var confirmDelete by remember { mutableStateOf<KeptGame?>(null) }
    // A started puzzle to restart once confirmed, and how.
    var restart by remember { mutableStateOf<Pair<GameState, () -> Unit>?>(null) }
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

    // The day being played shows the game as it is now, not its saved copy,
    // which can be a moment behind.
    val dailyDays = dailyDays.map { d ->
        if (currentIsDay && current != null && d.id.source == current.puzzle.source) d.copy(game = current) else d
    }
    val smhDays = smhDays.map { d ->
        if (currentIsDay && current != null && current.puzzle.source == null && d.date == current.puzzle.date) d.copy(game = current) else d
    }

    SubScreen(
        "Target", onBack = null, snackbar = snackbar,
        actions = {
            // Trophies, with a dot while there's a tier not yet seen.
            IconButton(onClick = onTrophies, modifier = Modifier.tourTarget(TourStep.LOBBY_TROPHIES)) {
                BadgedBox(badge = { if (trophies.hasNew) Badge() }) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = if (trophies.hasNew) "Trophies, new" else "Trophies")
                }
            }
            IconButton(onClick = onHelp) { Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = "How to play") }
            IconButton(onClick = onOptions) { Icon(Icons.Default.Settings, contentDescription = "Options") }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                modifier = Modifier.tourTarget(TourStep.LOBBY_TABS),
            ) {
                LobbyTab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = {
                            Icon(
                                when (t) {
                                    LobbyTab.PLAY -> Icons.Default.PlayArrow
                                    LobbyTab.GAMES -> Icons.Default.History
                                    LobbyTab.STATS -> Icons.Default.BarChart
                                },
                                contentDescription = null,
                            )
                        },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { padding ->
        when (tab) {
            LobbyTab.PLAY -> CenteredColumn(padding) {
                current?.let { game -> ContinueCard(game, currentLocked, onContinue) }
                // Today's daily and the latest newspaper puzzle, one row each; either may
                // be under way, so this isn't "new". The Random card is titled itself.
                SectionHeading("Today's puzzles")
                Card(colors = cardColors(), modifier = Modifier.fillMaxWidth().tourTarget(TourStep.LOBBY_TODAY)) {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        val today = dailyDays.firstOrNull()
                        val latest = smhDays.firstOrNull()?.takeIf { settings.smhEnabled }
                        if (today == null || (settings.smhEnabled && latest == null)) {
                            CircularProgressIndicator(Modifier.padding(16.dp).size(24.dp))
                        }
                        today?.let { day ->
                            TargetDailyRow(
                                day, today = true, current = currentIsDay && day.id.source == current?.puzzle?.source,
                                streak = streaks[GameKind.DAILY]?.takeIf { day.date == todayDate },
                            ) {
                                onPlayDaily(day.id)
                            }
                        }
                        if (today != null && latest != null) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        latest?.let { day ->
                            DailyRow(
                                day, latest = true, named = true, current = currentIsDay && day.date == current?.puzzle?.date,
                                streak = streaks[GameKind.SMH]?.takeIf { day.date == todayDate },
                            ) {
                                onPlaySmh(day.date)
                            }
                        }
                    }
                }
                Card(colors = cardColors(), modifier = Modifier.tourTarget(TourStep.LOBBY_RANDOM)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.toggleable(settings.timedGame, role = Role.Switch, onValueChange = onTimed),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Random puzzle", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text("Timed", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 8.dp))
                            Switch(checked = settings.timedGame, onCheckedChange = null)
                        }
                        Text(
                            if (settings.timedGame) "How many words to find? Each word found adds time." else "How many words to find?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        // Each word count starts a puzzle straight away.
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Difficulty.entries.forEach { d ->
                                // Outlined, so today's puzzles keep the strongest buttons.
                                OutlinedButton(onClick = { onStart(d, settings.timedGame) }, modifier = Modifier.weight(1f)) {
                                    Text(d.label)
                                }
                            }
                        }
                    }
                }
            }

            LobbyTab.GAMES -> CenteredColumn(padding) {
                SectionHeading("Daily puzzle")
                Card(colors = cardColors(), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        if (dailyDays.isEmpty()) CircularProgressIndicator(Modifier.padding(16.dp).size(24.dp))
                        dailyDays.forEachIndexed { i, day ->
                            TargetDailyRow(
                                day, today = i == 0, button = false,
                                current = currentIsDay && day.id.source == current?.puzzle?.source,
                                streak = streaks[GameKind.DAILY]?.takeIf { day.date == todayDate },
                                onRestart = day.game?.takeIf { it.started }?.let { g -> { restart = g to { onRestartDaily(day.id) } } },
                            ) { onPlayDaily(day.id) }
                        }
                    }
                }
                if (settings.smhEnabled) {
                    SectionHeading(SmhPuzzle.SOURCE_NAME)
                    Card(colors = cardColors(), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(vertical = 8.dp)) {
                            if (smhDays.isEmpty()) CircularProgressIndicator(Modifier.padding(16.dp).size(24.dp))
                            smhDays.forEachIndexed { i, day ->
                                DailyRow(
                                    day, latest = i == 0, button = false,
                                    streak = streaks[GameKind.SMH]?.takeIf { day.date == todayDate },
                                    current = currentIsDay && day.date == current?.puzzle?.date,
                                    onRestart = day.game?.takeIf { it.started }?.let { g -> { restart = g to { onRestartSmh(day.date) } } },
                                ) { onPlaySmh(day.date) }
                            }
                        }
                    }
                }
                SectionHeading("Kept games")
                Card(colors = cardColors(), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        kept.forEach { game ->
                            KeptRow(
                                game,
                                onOpen = { onOpenKept(game.key) },
                                onLock = { onLock(game.key, !game.locked) },
                                onDelete = { if (game.locked) confirmDelete = game else delete(game) },
                            )
                        }
                        Text(
                            (if (kept.isEmpty()) "No other random games. " else "") +
                                "Your ${SaveStore.MAX_RECENT} most recent unfinished random games are kept. Lock one to keep it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            LobbyTab.STATS -> {
                // Loaded each time the tab opens, so it includes the latest games.
                val summary by produceState<StatsSummary?>(null) { value = loadStats() }
                CenteredColumn(padding) { StatsContent(summary, showSmh = settings.smhEnabled) }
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
    restart?.let { (game, go) ->
        RestartDialog(game, onConfirm = { restart = null; go() }, onDismiss = { restart = null })
    }
    lobbyTrophies?.let { e ->
        TrophyDialog(e, onSee = { onLobbyTrophiesShown(); onTrophies() }, onDismiss = onLobbyTrophiesShown)
    }
}

/** "Played just now", "Played 5 minutes ago", "Played yesterday"... */
private fun playedText(at: Long): String {
    val now = System.currentTimeMillis()
    return if (now - at < DateUtils.MINUTE_IN_MILLIS) "Played just now"
    else "Played " + DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS)
}

/**
 * The game to go back to. A game under way stands out (tinted, with a solid
 * button); a finished one ("Last game") or one opened but not started ("Last
 * opened") is plain, as there's nothing to carry on with.
 */
@Composable
private fun ContinueCard(game: GameState, locked: Boolean, onContinue: () -> Unit) {
    // Only a game under way (a word entered, not finished) is highlighted to continue.
    val highlight = game.started && !game.finished
    val (title, action) = when {
        highlight -> "Continue playing" to "Continue"
        game.finished -> "Last game" to "Review"
        else -> "Last opened" to "Play"
    }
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
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (highlight) FontWeight.Bold else null,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
            ListItem(
                leadingContent = { if (game.puzzle.isRandom) GridThumb(game) },
                headlineContent = { GameName(game, locked) },
                supportingContent = { Text(progressText(game)) },
                trailingContent = {
                    if (highlight) {
                        Button(onClick = onContinue) { Text(action) }
                    } else {
                        FilledTonalButton(onClick = onContinue) { Text(action) }
                    }
                },
                colors = ListItemDefaults.colors(
                    containerColor = Color.Transparent,
                    headlineColor = text,
                    leadingIconColor = text,
                    supportingColor = text.copy(alpha = 0.8f),
                ),
                modifier = Modifier.clickable(onClickLabel = "$action ${gameName(game)}", onClick = onContinue),
            )
        }
    }
}

/** A heading over a group of lobby cards, e.g. "Today's puzzles". */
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

/**
 * "· 🔥 12 Good": the top streak running (at two days or more). The flame is
 * lit once that level has been reached today, and greyed until then.
 */
@Composable
private fun StreakFlame(level: StreakLevel) {
    val played = level.name == "Played"
    // Its own line, worded as a streak: "14 Good" beside "23 of 30 found" read as the game's goal.
    val label = "${level.current}-day " + (if (played) "" else "${level.name} ") + "streak"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = label + if (level.doneToday) "" else ", not yet today"
        },
    ) {
        Icon(
            Icons.Default.LocalFireDepartment,
            contentDescription = null,
            tint = if (level.doneToday) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * A puzzle's progress line and, once its nine-letter word has been found, that
 * word in a green chip. Nothing is shown for a word not yet found, so it isn't given away.
 */
@Composable
private fun Progress(game: GameState?, streak: StreakSummary? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(progressText(game))
        streak?.headline?.let { StreakFlame(it) }
        game?.nineLetterFound?.forEach { word -> NineLetterChip(word) }
        // Once finished, the missed ones were revealed, so show them too, outlined rather than green.
        if (game?.finished == true) game.nineLetterMissed.forEach { word -> NineLetterChip(word, found = false, label = false) }
    }
}

@Composable
private fun DailyRow(
    day: DailyDay,
    latest: Boolean,
    current: Boolean,
    /** Says it's the newspaper puzzle, for lists that mix puzzles. */
    named: Boolean = false,
    /** A button for the action rather than plain text. */
    button: Boolean = latest,
    /** The puzzle's streaks, on today's row. */
    streak: StreakSummary? = null,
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
        supportingContent = { Progress(day.game, streak) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Started puzzles can be played again from scratch, e.g. by someone else.
                if (day.game != null && onRestart != null) {
                    IconButton(onClick = onRestart) {
                        Icon(Icons.Default.Replay, contentDescription = "Restart ${day.label}")
                    }
                }
                if (button) {
                    PlayButton(action, muted = current || day.game?.finished == true, onPlay)
                } else {
                    Text(action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClickLabel = "$action ${day.label}", onClick = onPlay),
    )
}

/**
 * Today's puzzle button: filled, the strongest button on the home screen, while
 * there's playing to do; tonal once the puzzle is finished and only for review,
 * or while it's the game in progress, which the Continue card's button opens.
 */
@Composable
private fun PlayButton(action: String, muted: Boolean, onClick: () -> Unit) {
    if (muted) FilledTonalButton(onClick = onClick) { Text(action) } else Button(onClick = onClick) { Text(action) }
}

@Composable
private fun TargetDailyRow(
    day: TargetDailyDay,
    today: Boolean,
    current: Boolean,
    /** A button for the action rather than plain text. */
    button: Boolean = today,
    /** The puzzle's streaks, on today's row. */
    streak: StreakSummary? = null,
    onRestart: (() -> Unit)? = null,
    onPlay: () -> Unit,
) {
    val game = day.game
    val action = actionLabel(game, current)
    // Today's says it's the same for everyone; the number matches shared results ("Target Daily #25").
    val name = if (today) "Today's global puzzle · #${day.id.number}" else "${day.label} · ${day.id.title}"
    ListItem(
        headlineContent = { Text(name) },
        supportingContent = { Progress(game, streak) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onRestart != null) {
                    IconButton(onClick = onRestart) {
                        Icon(Icons.Default.Replay, contentDescription = "Restart ${day.id.title}")
                    }
                }
                if (button) {
                    PlayButton(action, muted = current || game?.finished == true, onPlay)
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

/** Stats for each kind of puzzle; null while loading. (Totals across games are on the trophies.) */
@Composable
private fun StatsContent(s: StatsSummary?, showSmh: Boolean) {
    if (s == null) {
        CircularProgressIndicator(Modifier.padding(16.dp))
        return
    }
    Text(
        s.since?.let { "Since ${PuzzleDates.label(it)}" } ?: "Play a game to start your stats.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    KindStatsCard("Daily puzzle", s.daily, s.dailyStreaks)
    if (showSmh) KindStatsCard(SmhPuzzle.SOURCE_NAME, s.smh, s.smhStreaks)
    RandomStatsCard(s.random)
    Text(
        "A game counts once you've found a word. A restarted puzzle counts only its first attempt. " +
            "Times are active play: only while the game is on screen.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * A section within a stats card: a divider, then a bold heading in the
 * normal text colour, with a little more room above than between its rows.
 */
@Composable
private fun StatsSubheading(text: String) {
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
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
private fun KindStatsCard(title: String, k: KindStats, streaks: StreakSummary?) {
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
            StatsSubheading("Goal reached")
            GoalBars(k.distribution)
            k.best?.let { b -> StatLine("Best", "${recordName(b)} · ${b.found} of ${b.size}") }
            GoalTimes(k.goalTimes, k.trend)
            streaks?.let { StreaksBlock(it) }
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

/**
 * Typical (median) and best time to each goal, and whether the first goal is
 * coming sooner lately. Times are only known for games played since they
 * were recorded.
 */
@Composable
private fun GoalTimes(times: List<GoalTime>, trend: Trend?) {
    val known = times.filter { it.games > 0 }
    if (known.isEmpty()) return
    StatsSubheading("Time to reach")
    known.forEach { t ->
        StatLine(t.name, "typically ${Stats.formatTime(t.typicalMs!!)} · best ${Stats.formatTime(t.bestMs!!)}")
    }
    trend?.let { tr ->
        val first = times.first().name
        val change = when {
            tr.recentMs < tr.earlierMs -> "faster than the ${tr.games} before (${Stats.formatTime(tr.earlierMs)})"
            tr.recentMs > tr.earlierMs -> "slower than the ${tr.games} before (${Stats.formatTime(tr.earlierMs)})"
            else -> "the same as the ${tr.games} before"
        }
        Text(
            "Your last ${tr.games} games: $first in ${Stats.formatTime(tr.recentMs)}, $change.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Each streak's current and best length, shields, and the last five weeks as
 * a calendar of dots: darker for a higher goal, ringed for a nine-letter word,
 * outlined for a day a shield covered.
 */
@Composable
private fun StreaksBlock(s: StreakSummary) {
    StatsSubheading("Streaks")
    val shown = s.levels.filter { it.best > 0 }
    if (shown.isEmpty() && s.nine.best == 0) {
        Text(
            "Play on the puzzle's own day to start a streak.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    shown.forEach { l ->
        StatLine(if (l.name == "Played") "Days played" else l.name, "${l.current} · best ${l.best}")
    }
    if (s.nine.best > 0) StatLine("Nine-letter word", "${s.nine.current} · best ${s.nine.best}")
    if (s.shields > 0) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                if (s.shields == 1) "1 shield: a missed day won't end your streaks"
                else "${s.shields} shields: missed days won't end your streaks",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    StreakCalendar(s.calendar, s.levels.size - 1)
}

/** Five weeks of days, oldest first, seven to a row. One hue, darker for a higher goal. */
@Composable
private fun StreakCalendar(days: List<StreakDay>, goals: Int) {
    val primary = MaterialTheme.colorScheme.primary
    val track = LocalGameColors.current.gaugeTrack
    val ink = MaterialTheme.colorScheme.onSurface
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        days.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                week.forEach { d ->
                    val fill = when {
                        d.level < 0 -> if (d.shielded) Color.Transparent else track
                        goals == 0 -> primary
                        else -> primary.copy(alpha = 0.25f + 0.75f * d.level / goals)
                    }
                    Box(
                        Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(fill)
                            .then(
                                when {
                                    d.nineLetter -> Modifier.border(2.dp, ink, CircleShape)
                                    d.shielded -> Modifier.border(1.5.dp, primary, CircleShape)
                                    else -> Modifier
                                },
                            )
                            .semantics {
                                contentDescription = PuzzleDates.label(d.date) + ": " + when {
                                    d.shielded -> "covered by a shield"
                                    d.level < 0 -> "not played"
                                    d.level == 0 -> "played"
                                    else -> "goal ${d.level} reached"
                                } + if (d.nineLetter) ", nine-letter word" else ""
                            },
                    )
                }
            }
        }
    }
    Text(
        "Last 5 weeks. Darker: a higher goal. Ringed: nine-letter word. Outlined: covered by a shield.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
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
                    StatsSubheading("${b.difficulty.label} words")
                    Row {
                        StatTile(b.played.toString(), "Played", Modifier.weight(1f))
                        StatTile(percent(b.averageShare), "Average", Modifier.weight(1f))
                        StatTile(percent(b.bestShare), "Best", Modifier.weight(1f))
                    }
                    b.firstGoal?.takeIf { it.games > 0 }?.let { t ->
                        StatLine("Time to ${t.name}", "typically ${Stats.formatTime(t.typicalMs!!)} · best ${Stats.formatTime(t.bestMs!!)}")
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
    onKeepScreen: (KeepScreen) -> Unit,
    onShowElapsed: (Boolean) -> Unit,
    onShareTime: (Boolean) -> Unit,
    onSmhEnabled: (Boolean) -> Unit,
    onSounds: (Boolean) -> Unit,
    onHaptics: (Boolean) -> Unit,
    onLengthHints: (Boolean) -> Unit,
    onGridOnRight: (Boolean) -> Unit,
    onShowIncorrect: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    var pickTheme by remember { mutableStateOf(false) }
    var pickSpelling by remember { mutableStateOf(false) }
    var pickKeepScreen by remember { mutableStateOf(false) }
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
                ListItem(
                    headlineContent = { Text("Keep screen on") },
                    supportingContent = { Text("While playing: ${settings.keepScreen.label.lowercase()}") },
                    colors = itemColors,
                    modifier = Modifier.clickable(onClickLabel = "Choose when to keep the screen on") { pickKeepScreen = true },
                )
                SwitchItem("Show elapsed time", "A clock counting up on untimed games", settings.showElapsed, onShowElapsed)
                SwitchItem("Time in shared results", "e.g. \"Very good in 9:40\"", settings.shareTime, onShareTime)
                SwitchItem(
                    SmhPuzzle.SOURCE_NAME,
                    "Also offer the Sydney Morning Herald's daily puzzle, downloaded from smh.com.au. " +
                        "Not affiliated with the SMH, which may need a subscription.",
                    settings.smhEnabled, onSmhEnabled,
                )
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
    if (pickKeepScreen) {
        ChoiceDialog("Keep screen on", KeepScreen.entries, settings.keepScreen, { it.label }, onKeepScreen) { pickKeepScreen = false }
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
