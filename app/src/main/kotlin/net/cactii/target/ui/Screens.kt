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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import net.cactii.target.DailyDay
import net.cactii.target.TargetDailyDay
import net.cactii.target.data.DefinitionResult
import net.cactii.target.data.DictClient
import net.cactii.target.data.SavedSlot
import net.cactii.target.data.Settings
import net.cactii.target.data.ThemeMode
import net.cactii.target.game.DailyId
import net.cactii.target.game.Difficulty
import net.cactii.target.game.GameState
import net.cactii.target.game.PuzzleDates
import net.cactii.target.game.SmhPuzzle
import net.cactii.target.game.Spelling

/** A screen with a back arrow and title over the paper background. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubScreen(title: String, onBack: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    PaperBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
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

// ---- New game ----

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewGameScreen(
    settings: Settings,
    latest: DailyDay?,
    today: TargetDailyDay?,
    currentSource: String?,
    onRefreshDaily: () -> Unit,
    onTimed: (Boolean) -> Unit,
    onStart: (Difficulty, Boolean) -> Unit,
    onPlayDaily: (DailyId) -> Unit,
    onOpenDaily: () -> Unit,
    currentDate: String?,
    onPlaySmh: (String) -> Unit,
    onOpenSmh: () -> Unit,
    onBack: () -> Unit,
    onSavedGames: () -> Unit,
    onOptions: () -> Unit,
    onHelp: () -> Unit,
) {
    var difficulty by rememberSaveable { mutableStateOf<Difficulty?>(null) }
    LaunchedEffect(Unit) { onRefreshDaily() }

    SubScreen("New game", onBack) { padding ->
        CenteredColumn(padding) {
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
                        TargetDailyRow(day, today = true, current = day.id.source == currentSource) { onPlayDaily(day.id) }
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
                        DailyRow(day, latest = true, current = day.date == currentDate) { onPlaySmh(day.date) }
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

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onSavedGames, Modifier.weight(1f)) { Text("Saved games") }
                OutlinedButton(onClick = onHelp, Modifier.weight(1f)) { Text("How to play") }
            }
        }
    }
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
    val colors = LocalGameColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(progressText(game))
        game?.nineLetterFound?.forEach { word ->
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.good.copy(alpha = 0.15f))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "Nine-letter word found: $word" },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Default.Check, contentDescription = null, tint = colors.good, modifier = Modifier.size(16.dp))
                Text(
                    word,
                    fontFamily = colors.wordFont,
                    fontSize = wordSize(20),
                    fontWeight = FontWeight.Bold,
                    color = colors.good,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun DailyRow(
    day: DailyDay,
    latest: Boolean,
    current: Boolean,
    onRestart: (() -> Unit)? = null,
    onPlay: () -> Unit,
) {
    val action = when {
        current -> "Playing"
        day.game == null -> "Play"
        day.game.finished -> "Review"
        else -> "Resume"
    }
    ListItem(
        headlineContent = { Text(if (latest) "Latest · ${day.label}" else day.label) },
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
    val action = when {
        current -> "Playing"
        game == null -> "Play"
        game.finished -> "Review"
        else -> "Resume"
    }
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

// ---- Saved games ----

@Composable
fun SavedGamesScreen(
    hasCurrentGame: Boolean,
    loadSlots: suspend () -> List<SavedSlot>,
    onSaveCurrent: suspend () -> Unit,
    onLoad: suspend (SavedSlot) -> Unit,
    onDelete: suspend (SavedSlot) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    val slots by produceState<List<SavedSlot>?>(null, refresh) { value = loadSlots() }
    var confirmDelete by remember { mutableStateOf<SavedSlot?>(null) }
    var savedCurrent by rememberSaveable { mutableStateOf(false) }

    SubScreen("Saved games", onBack) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    FilledTonalButton(
                        onClick = { scope.launch { onSaveCurrent(); savedCurrent = true; refresh++ } },
                        enabled = hasCurrentGame && !savedCurrent,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (savedCurrent) "Current game saved" else "Save current game") }
                }
                val list = slots
                when {
                    list == null -> item { CircularProgressIndicator(Modifier.padding(24.dp)) }
                    list.isEmpty() -> item {
                        Text(
                            "No saved games yet. Save a game here to come back to it later.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                    else -> items(list, key = { it.file.name }) { slot ->
                        SavedSlotCard(
                            slot,
                            onLoad = { scope.launch { onLoad(slot) } },
                            onDelete = { confirmDelete = slot },
                        )
                    }
                }
            }
        }
    }
    confirmDelete?.let { slot ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete this saved game?") },
            confirmButton = {
                TextButton({ confirmDelete = null; scope.launch { onDelete(slot); refresh++ } }) { Text("Delete") }
            },
            dismissButton = { TextButton({ confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SavedSlotCard(slot: SavedSlot, onLoad: () -> Unit, onDelete: () -> Unit) {
    val game = slot.state
    Card(
        onClick = onLoad,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            LetterGrid(game.puzzle.letters, emptyList(), enabled = false, onTap = {}, modifier = Modifier.size(84.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Found ${game.correctCount} of ${game.puzzle.answers.size}",
                    style = MaterialTheme.typography.titleMedium,
                )
                game.puzzle.date?.let {
                    Text(
                        "${SmhPuzzle.SOURCE_NAME} · ${PuzzleDates.label(it)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    buildString {
                        append(if (game.finished) "Finished" else if (game.timed) "Timed" else "Untimed")
                        append(" · saved ")
                        append(DateUtils.getRelativeTimeSpanString(slot.savedAt))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onLoad, contentPadding = PaddingValues(0.dp)) { Text("Load game") }
            }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Delete saved game") }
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
