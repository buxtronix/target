package net.cactii.target.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.Brush
import net.cactii.target.TrophyEvent
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.launch
import net.cactii.target.Flash
import net.cactii.target.GameUiState
import net.cactii.target.data.Settings
import net.cactii.target.game.DailyPuzzles
import net.cactii.target.game.GameState
import net.cactii.target.game.Stats
import net.cactii.target.game.Streaks
import net.cactii.target.game.GameRecord
import net.cactii.target.game.Target

// A correct word pops up at the word line, holds, then flies into its goal.
private const val POP_MS = 220
private const val HOLD_MS = 500
private const val FLY_MS = 600
/** From submitting a correct word to it landing in its goal. */
private const val LAND_MS = POP_MS + HOLD_MS + FLY_MS

/** A found word's marker flies to its length bar a little faster than the word flies to its goal. */
private const val MARK_MS = 450

/** The length bar fills as the marker lands. */
private const val MARK_LAND_MS = POP_MS + HOLD_MS + MARK_MS
/** A word flying into a goal ring or bonus badge, from the submission [id]. */
private data class Flight(val word: String, val goal: Int, val id: Long)

/** A bonus word's banner shows this long before the word flies to its goal's badge. */
private const val BONUS_HOLD_MS = 900
/** The badge updates as the flying word fades into it, before the flight quite ends. */
private const val BONUS_LAND_MS = BONUS_HOLD_MS + FLY_MS * 3 / 4

/** Where a goal ring's bonus badge sits, relative to the ring's centre. */
private val BONUS_BADGE_OFFSET_X = 26.dp
private val BONUS_BADGE_OFFSET_Y = (-18).dp

/** Vibration feedback, if turned on. */
private class Haptics(private val feedback: HapticFeedback, private val enabled: Boolean) {
    fun tap() = perform(HapticFeedbackType.KeyboardTap)
    fun confirm() = perform(HapticFeedbackType.Confirm)
    fun reject() = perform(HapticFeedbackType.Reject)
    fun big() = perform(HapticFeedbackType.LongPress)
    private fun perform(type: HapticFeedbackType) {
        if (enabled) feedback.performHapticFeedback(type)
    }
}

/** Screen positions of things the overlay animates between, relative to the play area. */
private class Anchors {
    val gauges = mutableStateMapOf<Int, Offset>()
    /** Each word-length bar's centre, by word length, while the bars are on show. */
    val lengths = mutableStateMapOf<Int, Offset>()
    var word by mutableStateOf(Offset.Zero)
    var origin by mutableStateOf(Offset.Zero)
}

/** Which goal a player with [count] correct words is working towards (the last once all are reached). */
private fun activeGoal(targets: List<Target>, count: Int): Int =
    targets.indexOfFirst { count < it.words }.let { if (it < 0) targets.lastIndex else it }

/**
 * The game, laid out top to bottom: goals, recent words, the word being
 * built, the timer, the grid and the action buttons. In landscape the
 * grid and buttons sit beside the rest.
 */
@Composable
fun PlayLayout(
    state: GameUiState,
    game: GameState,
    settings: Settings,
    actions: GameActions,
    restingText: String,
    onLookUp: (String) -> Unit,
) {
    val anchors = remember { Anchors() }
    val targets = game.puzzle.targets
    val sound = rememberClick(settings.sounds)
    val hapticFeedback = LocalHapticFeedback.current
    val haptics = remember(hapticFeedback, settings.haptics) { Haptics(hapticFeedback, settings.haptics) }
    val click = { sound(); haptics.tap() }
    var showWords by remember { mutableStateOf(false) }

    // Only animate submissions made while this screen is showing. Leaving for
    // Options or a definition and coming back recreates the screen, and the
    // last result must not play again.
    var lastAnimated by rememberSaveable { mutableLongStateOf(state.flash?.id ?: 0L) }
    val alreadyAnimated = remember { lastAnimated }
    val flash = state.flash?.takeIf { it.id > alreadyAnimated }
    LaunchedEffect(flash?.id) { flash?.let { lastAnimated = it.id } }

    // The gauges lag behind the real count while a word is flying into them.
    var shownCount by remember(game.puzzle) { mutableIntStateOf(game.correctCount) }
    LaunchedEffect(game.correctCount) {
        if (game.correctCount > shownCount) delay(LAND_MS.toLong())
        shownCount = game.correctCount
    }
    // Likewise the word-length bars, while a found word's marker flies into one.
    var shownLengths by remember(game.puzzle) { mutableStateOf(foundByLength(game)) }
    LaunchedEffect(game.correctCount) {
        val now = foundByLength(game)
        if (now.values.sum() > shownLengths.values.sum()) delay(MARK_LAND_MS.toLong())
        shownLengths = now
    }
    // Likewise the bonus badges, while a bonus word flies into one.
    var shownBonus by remember(game.puzzle) { mutableStateOf(game.bonusPerGoal) }
    LaunchedEffect(game.bonusFound.size) {
        if (game.bonusFound.size > shownBonus.sum()) delay(BONUS_LAND_MS.toLong())
        shownBonus = game.bonusPerGoal
    }
    // Buzz for each submission; a bigger one when a goal is reached, as the word lands.
    LaunchedEffect(flash?.id) {
        val f = flash ?: return@LaunchedEffect
        if (f.kind == Flash.Kind.GOOD || f.kind == Flash.Kind.BONUS) haptics.confirm() else haptics.reject()
        if (f.reachedGoal != null || f.nineLetter) {
            delay(LAND_MS.toLong())
            haptics.big()
        }
        if (f.timeUp) haptics.big()
    }
    // When the game ends, show every word, found and missed. Let the "Time's up!"
    // or "Every word found!" celebration play first.
    var wasFinished by remember(game.puzzle) { mutableStateOf(game.finished) }
    val pendingTrophies by rememberUpdatedState(state.trophyEvent)
    LaunchedEffect(game.finished) {
        if (game.finished && !wasFinished) {
            when {
                flash?.timeUp == true -> delay(2_200)
                game.complete -> delay(LAND_MS + 2_000L)
            }
            // A trophy reached by the last word gets its banner before the sheet covers it.
            snapshotFlow { pendingTrophies }.first { it == null }
            showWords = true
        }
        wasFinished = game.finished
    }

    val goals: @Composable (Modifier, Boolean) -> Unit = { m, vertical ->
        // While the tour explains the goals, show example progress if there's none yet:
        // the first goal reached and the next part-filled, then bonus stars on them.
        val showing = LocalTourTargets.current?.showing
        val explaining = showing == TourStep.GOALS || showing == TourStep.BONUS
        val count = if (explaining && game.correctCount == 0 && targets.size >= 2) {
            targets[0].words + (targets[1].words - targets[0].words) / 2
        } else {
            shownCount
        }
        val active = activeGoal(targets, count)
        val bonus = shownBonus.let { real ->
            if (showing == TourStep.BONUS && real.all { it == 0 }) {
                List(targets.size) { i -> if (i < active) 1 else if (i == active) 2 else 0 }
            } else {
                real
            }
        }
        GoalGauges(targets, count, bonus, anchors, m.tourTarget(TourStep.GOALS), vertical)
    }
    val words: @Composable (Modifier) -> Unit = { m ->
        WordArea(game, settings.showIncorrectWords, onClick = { showWords = true }, modifier = m.tourTarget(TourStep.WORDS))
    }
    val lengths: @Composable (Modifier) -> Unit = { m -> LengthHints(game, shownLengths, anchors, m.tourTarget(TourStep.LENGTHS)) }
    val wordLine: @Composable (Modifier) -> Unit = { m ->
        // A quiet hint as soon as the letters spell a word already in the list.
        val word = state.currentWord
        val hint = when {
            !state.playing || word !in game.playerWords -> null
            game.isCorrect(word) -> "Already found"
            else -> "Already tried"
        }
        // While the tour points at the word line, show a word being typed if it's empty: three
        // letters from the grid with the centre one. Answers have four or more, so it gives none away.
        val demo = LocalTourTargets.current?.showing == TourStep.WORD_LINE && word.isEmpty()
        val letters = game.puzzle.letters
        CurrentWordLine(
            if (demo) "${letters[0]}${letters[4]}${letters[2]}" else word,
            flash, hint.takeUnless { demo }, if (state.playing) "" else restingText, anchors,
            m.tourTarget(TourStep.WORD_LINE),
        )
    }
    // The countdown on a timed game, or the elapsed clock if the player asked for it.
    val showClock = !game.finished && (game.timed || settings.showElapsed)
    val timer: @Composable (Modifier) -> Unit = { m ->
        when {
            game.timed && !game.finished -> TimerBar(game, m.tourTarget(TourStep.TIMER))
            settings.showElapsed && !game.finished -> ElapsedClock(actions.elapsed, m)
            else -> Spacer(m.height(0.dp))
        }
    }
    val grid: @Composable (Modifier) -> Unit = { m ->
        LetterGrid(
            game.puzzle.letters, state.selection, enabled = state.playing,
            onTap = { click(); actions.tapLetter(it) }, modifier = m.tourTarget(TourStep.GRID),
        )
    }
    val buttons: @Composable (Modifier) -> Unit = { m ->
        ActionButtons(
            state.playing, state.currentWord.length, game.puzzle.readyToSubmit(state.currentWord),
            click, actions, m.tourTarget(TourStep.BUTTONS),
        )
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { anchors.origin = it.positionInRoot() },
    ) {
        val wide = maxWidth > maxHeight && maxWidth >= 560.dp
        if (wide && maxHeight < 480.dp) {
            // A phone on its side: too short for goals, lengths and words in one
            // column. The goals stand in a column of their own at the outer edge,
            // so the words get nearly the full height beside the grid.
            val gridSize = (maxHeight - 16.dp - 72.dp - 12.dp).coerceAtLeast(120.dp)
            Row(
                Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val side: @Composable () -> Unit = { goals(Modifier.width(96.dp).fillMaxHeight(), true) }
                val info: @Composable () -> Unit = {
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (settings.lengthHints) lengths(Modifier.fillMaxWidth())
                        Box(Modifier.weight(1f).fillMaxWidth()) { words(Modifier.fillMaxWidth()) }
                        wordLine(Modifier.fillMaxWidth())
                        if (showClock) timer(Modifier.fillMaxWidth())
                    }
                }
                val board: @Composable () -> Unit = {
                    Column(
                        Modifier.width(maxOf(gridSize, 280.dp)).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    ) {
                        grid(Modifier.size(gridSize))
                        buttons(Modifier.fillMaxWidth())
                    }
                }
                if (settings.gridOnRight) { side(); info(); board() } else { board(); info(); side() }
            }
        } else if (wide) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                val info: @Composable () -> Unit = {
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        goals(Modifier.fillMaxWidth(), false)
                        if (settings.lengthHints) lengths(Modifier.fillMaxWidth())
                        // The words fill whatever height is left.
                        Box(Modifier.weight(1f).fillMaxWidth()) { words(Modifier.fillMaxWidth()) }
                        wordLine(Modifier.fillMaxWidth())
                        timer(Modifier.fillMaxWidth())
                    }
                }
                val board: @Composable () -> Unit = {
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        grid(Modifier.weight(1f, fill = false))
                        buttons(Modifier.widthIn(max = 420.dp).fillMaxWidth())
                    }
                }
                if (settings.gridOnRight) { info(); board() } else { board(); info() }
            }
        } else {
            Column(
                Modifier.fillMaxSize().widthIn(max = 600.dp).align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp).padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                goals(Modifier.fillMaxWidth().padding(top = 4.dp), false)
                Spacer(Modifier.height(10.dp))
                // The grid gets its size first (up to three quarters of the width,
                // leaving room for the word line, timer and buttons); the words
                // fill whatever height is left above, and the words-by-length row
                // shows when there's room for it.
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val below = 76.dp + 8.dp + (if (showClock) 44.dp else 0.dp) + 16.dp + 72.dp
                    val minWords = 48.dp
                    val gridSize = minOf(maxWidth * 0.75f, maxHeight - below - minWords - 12.dp).coerceAtLeast(120.dp)
                    val spare = maxHeight - below - gridSize - 12.dp
                    val showLengths = settings.lengthHints && spare >= minWords + LENGTH_ROW_HEIGHT + 8.dp
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // Word lengths sit with the goals they relate to.
                        if (showLengths) {
                            lengths(Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                        }
                        Box(Modifier.weight(1f).fillMaxWidth()) { words(Modifier.fillMaxWidth()) }
                        Spacer(Modifier.height(8.dp))
                        wordLine(Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        if (showClock) {
                            timer(Modifier.fillMaxWidth())
                            Spacer(Modifier.height(12.dp))
                        }
                        grid(Modifier.size(gridSize))
                        Spacer(Modifier.height(16.dp))
                        buttons(Modifier.fillMaxWidth())
                    }
                }
            }
        }

        // Animations drawn over the whole game.
        Effects(flash, targets, game.correctCount, anchors, state.trophyEvent, actions.trophyShown)
    }

    if (showWords) {
        WordsSheet(game, state.record, settings, onDismiss = { showWords = false }, onWordClick = {
            showWords = false
            onLookUp(it)
        })
    }
}

// ---- Goals ----

@Composable
private fun GoalGauges(
    targets: List<Target>,
    count: Int,
    bonus: List<Int>,
    anchors: Anchors,
    modifier: Modifier,
    vertical: Boolean = false,
) {
    val active = activeGoal(targets, count)
    // One gauge per goal, spread along a row, or down a column on a short landscape screen.
    val gauges: @Composable (Modifier) -> Unit = { each ->
        targets.forEachIndexed { i, target ->
            val previous = if (i == 0) 0 else targets[i - 1].words
            val reached = count >= target.words
            val fraction = when {
                reached -> 1f
                i == active -> ((count - previous).toFloat() / (target.words - previous).coerceAtLeast(1)).coerceIn(0f, 1f)
                else -> 0f
            }
            Gauge(
                target, count, fraction, reached, active = i == active && !reached,
                bonus = bonus.getOrElse(i) { 0 },
                modifier = each,
                onCentre = { anchors.gauges[i] = it },
            )
        }
    }
    if (vertical) {
        Column(modifier, verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
            gauges(Modifier)
        }
    } else {
        Row(modifier, horizontalArrangement = Arrangement.SpaceEvenly) { gauges(Modifier.weight(1f)) }
    }
}

@Composable
private fun Gauge(
    target: Target,
    count: Int,
    fraction: Float,
    reached: Boolean,
    active: Boolean,
    bonus: Int,
    modifier: Modifier,
    onCentre: (Offset) -> Unit,
) {
    val colors = LocalGameColors.current
    val shown by animateFloatAsState(fraction, tween(500, easing = FastOutSlowInEasing), label = "gauge")
    // A little pop when a goal is reached.
    val pop = remember { Animatable(1f) }
    var wasReached by remember { mutableStateOf(reached) }
    LaunchedEffect(reached) {
        if (reached && !wasReached) {
            pop.animateTo(1.25f, tween(150))
            pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        }
        wasReached = reached
    }
    val arcColor = if (reached) colors.good else colors.gaugeActive
    val track = colors.gaugeTrack
    Column(
        modifier.semantics {
            contentDescription = "${target.label}: ${target.words} words" + (if (reached) ", reached" else "") +
                (if (bonus > 0) ", $bonus bonus word${if (bonus == 1) "" else "s"}" else "")
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(64.dp)
                .scale(pop.value)
                .onGloballyPositioned { c ->
                    val b = c.boundsInRoot()
                    onCentre(b.center)
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 6.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                if (shown > 0f) {
                    drawArc(
                        arcColor, -90f, 360f * shown, false, Offset(inset, inset), arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
            }
            if (reached) {
                Icon(Icons.Default.Check, contentDescription = null, tint = colors.good, modifier = Modifier.size(32.dp))
                // The goal's count stays visible in a small badge at 12 o'clock on the ring.
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-8).dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(colors.good),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${target.words}",
                        color = colors.onGood,
                        fontSize = if (target.words >= 100) 8.sp else 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            } else {
                Text(
                    // The active goal shows progress, e.g. "12/32".
                    if (active) "$count/${target.words}" else "${target.words}",
                    style = if (active && count >= 10) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleLarge,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active) MaterialTheme.colorScheme.onBackground
                    else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                )
            }
            // Bonus words found while working towards this goal: shown, not counted.
            if (bonus > 0) BonusBadge(bonus, Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = 4.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            target.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            color = if (reached) colors.good else MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
        )
    }
}

/** A small gold "★N" on a goal ring, with a pop each time N goes up. */
@Composable
private fun BonusBadge(bonus: Int, modifier: Modifier) {
    val colors = LocalGameColors.current
    val pop = remember { Animatable(1f) }
    var last by remember { mutableIntStateOf(bonus) }
    LaunchedEffect(bonus) {
        if (bonus > last) {
            pop.animateTo(1.5f, tween(150))
            pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        }
        last = bonus
    }
    Box(
        modifier
            .scale(pop.value)
            .height(20.dp)
            .widthIn(min = 20.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.bonusFill)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        // An icon rather than a ★ character, which sits low in the font.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
            Icon(Icons.Default.Star, contentDescription = null, tint = colors.onBonusFill, modifier = Modifier.size(11.dp))
            Text(
                "$bonus",
                color = colors.onBonusFill,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                style = LocalTextStyle.current.copy(
                    lineHeight = 11.sp,
                    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
                ),
            )
        }
    }
}

// ---- Words found ----

private val LENGTH_ROW_HEIGHT = 30.dp

/**
 * The word count and the player's words, newest first, wrapping onto as many
 * rows as fit. If they don't all fit, the last item says how many more there
 * are. Tap anywhere for the full list.
 */
@Composable
private fun WordArea(game: GameState, showIncorrect: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = LocalGameColors.current
    val words = game.playerWords.asReversed().filter { showIncorrect || game.isCorrect(it) || game.isBonus(it) }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.panel,
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClickLabel = "Show all words", onClick = onClick),
    ) {
        Box(Modifier.padding(horizontal = 6.dp, vertical = 5.dp)) {
            WordFlow(
                count = game.correctCount,
                words = words,
                kindOf = game::wordKind,
                emptyText = if (game.finished) "See all words" else "Your words appear here",
            )
        }
    }
}

/** Lays out the count, words and a "+N more" or expand marker in wrapping rows, within the height available. */
@Composable
private fun WordFlow(count: Int, words: List<String>, kindOf: (String) -> WordKind, emptyText: String) {
    val colors = LocalGameColors.current
    SubcomposeLayout { constraints ->
        val maxWidth = constraints.maxWidth
        val maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else Int.MAX_VALUE
        val gapX = 10.dp.roundToPx()
        val gapY = 2.dp.roundToPx()
        val loose = Constraints(maxWidth = maxWidth)

        val badge = subcompose("badge") { CountBadge(count) }.first().measure(loose)
        val chips = if (words.isEmpty()) {
            listOf(subcompose("empty") {
                Text(
                    emptyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }.first().measure(loose))
        } else {
            words.mapIndexed { i, w ->
                subcompose("w:$w") { WordChip(w, kindOf(w), newest = i == 0, nine = w.length == 9 && kindOf(w) == WordKind.COUNTED) }.first().measure(loose)
            }
        }
        val expand = subcompose("expand") {
            Icon(Icons.Default.ExpandLess, contentDescription = null, modifier = Modifier.padding(horizontal = 4.dp))
        }.first().measure(loose)
        val rowHeight = maxOf(badge.height, chips.maxOf { it.height }, expand.height)

        // Places the badge, the first [shown] chips and [tail] in rows; returns null if they don't fit.
        fun arrange(shown: Int, tail: Placeable): List<Pair<Placeable, IntOffset>>? {
            val placed = mutableListOf<Pair<Placeable, IntOffset>>()
            var x = 0
            var y = 0
            for (p in listOf(badge) + chips.take(shown) + tail) {
                if (x > 0 && x + p.width > maxWidth) {
                    x = 0
                    y += rowHeight + gapY
                }
                if (y + rowHeight > maxHeight) return null
                placed += p to IntOffset(x, y + (rowHeight - p.height) / 2)
                x += p.width + gapX
            }
            return placed
        }

        var layoutItems = arrange(chips.size, expand)
        if (layoutItems == null && words.isNotEmpty()) {
            // Show as many words as fit with a "+N more" marker at the end.
            val widest = subcompose("more-measure") { MoreChip(words.size) }.first().measure(loose)
            var shown = chips.size - 1
            while (shown > 0 && arrange(shown, widest) == null) shown--
            val more = subcompose("more") { MoreChip(words.size - shown) }.first().measure(loose)
            layoutItems = arrange(shown, more) ?: arrange(0, more)
        }
        val items = layoutItems ?: listOf(badge to IntOffset(0, 0))
        val height = items.maxOf { it.second.y + it.first.height }.coerceAtMost(maxHeight)
        layout(maxWidth, height) {
            items.forEach { (p, at) -> p.place(at) }
        }
    }
}

@Composable
private fun CountBadge(count: Int) {
    val colors = LocalGameColors.current
    Box(
        Modifier.size(32.dp).clip(CircleShape).background(colors.good),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "$count",
            color = colors.onGood,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { contentDescription = "$count words found" },
        )
    }
}

@Composable
private fun WordChip(word: String, kind: WordKind, newest: Boolean, nine: Boolean = false) {
    val colors = LocalGameColors.current
    val accent = when (kind) {
        WordKind.COUNTED -> colors.good
        WordKind.BONUS -> colors.bonus
        WordKind.WRONG -> colors.bad
    }
    Text(
        if (kind == WordKind.BONUS) "★$word" else word,
        fontFamily = LocalGameColors.current.wordFont,
        fontSize = wordSize(20),
        maxLines = 1,
        softWrap = false,
        fontWeight = if (newest || nine) FontWeight.Bold else null,
        color = when {
            nine -> colors.good
            kind == WordKind.COUNTED -> MaterialTheme.colorScheme.onSurface
            else -> accent
        },
        textDecoration = if (kind == WordKind.WRONG) TextDecoration.LineThrough else null,
        // The newest word, and a nine-letter word, sit on a tint of their colour.
        modifier = (if (newest || nine) Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(accent.copy(alpha = 0.18f))
            .padding(horizontal = 6.dp) else Modifier.padding(horizontal = 2.dp))
            .semantics { if (kind == WordKind.BONUS) contentDescription = "$word, bonus word" },
    )
}

@Composable
private fun MoreChip(more: Int) {
    Text(
        "+$more more",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/** For each word length: the length above a thin bar that fills as its words are found. */
@Composable
private fun LengthHints(game: GameState, found: Map<Int, Int>, anchors: Anchors, modifier: Modifier) {
    val totals = remember(game.puzzle) { game.puzzle.answers.groupingBy { it.length }.eachCount().toSortedMap() }
    val counts = totals.map { (length, total) -> Triple(length, found[length] ?: 0, total) }
    LengthBars(counts, anchors, modifier)
}

/** Counted words found, by length. */
private fun foundByLength(game: GameState): Map<Int, Int> =
    game.playerWords.filter(game::isCorrect).groupingBy { it.length }.eachCount()

private fun lengthDescription(length: Int, found: Int, total: Int) =
    "$length-letter words: ${total - found} left, $found of $total found"

/** The length above a thin bar that fills as its words are found. */
@Composable
private fun LengthBars(counts: List<Triple<Int, Int, Int>>, anchors: Anchors, modifier: Modifier) {
    val colors = LocalGameColors.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // Hidden bars have nowhere for a marker to land.
    DisposableEffect(Unit) { onDispose { anchors.lengths.clear() } }
    Row(
        modifier.height(LENGTH_ROW_HEIGHT),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        counts.forEach { (length, found, total) ->
            val done = found >= total
            val fraction by animateFloatAsState((found.toFloat() / total).coerceIn(0f, 1f), label = "length")
            // A brief swell as a found word's marker lands.
            val pulse = remember { Animatable(1f) }
            var lastFound by remember { mutableIntStateOf(found) }
            LaunchedEffect(found) {
                if (found > lastFound) {
                    pulse.snapTo(1f)
                    pulse.animateTo(1f, keyframes { durationMillis = 360; 2.2f at 120 })
                }
                lastFound = found
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.semantics(mergeDescendants = true) {
                    contentDescription = lengthDescription(length, found, total)
                },
            ) {
                Text(
                    "$length",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (done) colors.good else muted,
                )
                Box(
                    Modifier.width(40.dp).height(4.dp)
                        .onGloballyPositioned { anchors.lengths[length] = it.boundsInRoot().center }
                        .graphicsLayer { scaleY = pulse.value; scaleX = 1f + (pulse.value - 1f) * 0.08f }
                        .clip(RoundedCornerShape(2.dp)).background(colors.gaugeTrack),
                ) {
                    Box(
                        Modifier.fillMaxHeight().fillMaxWidth(fraction)
                            .background(if (done) colors.good else colors.gaugeActive.copy(alpha = 0.7f)),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WordsSheet(
    game: GameState,
    record: GameRecord?,
    settings: Settings,
    onDismiss: () -> Unit,
    onWordClick: (String) -> Unit,
) {
    val showIncorrect = settings.showIncorrectWords
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        // Once finished: how long each goal took, e.g. "Good in 3:05 · 14:20 in all".
        record?.takeIf { game.finished }?.let(Stats::timeLine)?.let { line ->
            Text(
                line,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
            )
        }
        val share = if (game.finished) shareTextFor(game, record, settings) else null
        if (share != null) {
            val context = LocalContext.current
            OutlinedButton(
                onClick = { shareResult(context, share) },
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Share result")
            }
        }
        val shown = if (showIncorrect) game else game.copy(playerWords = game.playerWords.filter { game.isCorrect(it) || game.isBonus(it) })
        WordList(shown, onWordClick, Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp))
    }
}

// ---- The word being built ----

@Composable
private fun CurrentWordLine(
    word: String,
    flash: Flash?,
    hint: String?,
    resting: String,
    anchors: Anchors,
    modifier: Modifier,
) {
    val colors = LocalGameColors.current
    val shake = remember { Animatable(0f) }
    // While a rejected word shakes, it stays on show in red even if the selection was cleared.
    var rejected by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var message by remember { mutableStateOf<Flash?>(null) }
    // Each submission restarts this, cancelling the last one part way; the
    // finally blocks clear what it put on show, so nothing is left stuck.
    LaunchedEffect(flash?.id) {
        // A shake cut short would leave the word off centre.
        shake.snapTo(0f)
        // Time running out has its own banner; nothing to say or shake here.
        val f = flash?.takeIf { !it.timeUp } ?: return@LaunchedEffect
        try {
            message = f
            if (f.kind == Flash.Kind.BAD || f.kind == Flash.Kind.INFO) {
                rejected = f.word to f.id
                launch {
                    shake.animateTo(0f, keyframes {
                        durationMillis = 420
                        -18f at 50; 18f at 110; -14f at 170; 14f at 230; -8f at 290; 8f at 350; 0f at 420
                    })
                }
                delay(650)
                rejected = null
            }
            // Longer messages ("American spelling. Change it in Options") stay up long enough to read.
            delay(if (f.text.length > 24) 2600 else 1400)
        } finally {
            if (rejected?.second == f.id) rejected = null
            if (message?.id == f.id) message = null
        }
    }
    val shownWord = rejected?.first ?: word
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .onGloballyPositioned { anchors.word = it.boundsInRoot().center }
                .offset { IntOffset(shake.value.dp.roundToPx(), 0) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                shownWord.ifEmpty { resting },
                fontFamily = LocalGameColors.current.wordFont,
                fontSize = wordSize(36),
                maxLines = 1,
                softWrap = false,
                // A word already in the list is dimmed while it's being typed.
                color = when {
                    rejected != null -> colors.bad
                    hint != null -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    else -> MaterialTheme.colorScheme.onBackground
                },
            )
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.8f).height(2.dp)
                    .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)),
            )
        }
        // Reserve the space so the layout doesn't jump when a message appears.
        Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) {
            val m = message
            // A result message takes priority; otherwise the already-entered hint.
            androidx.compose.animation.AnimatedVisibility(m != null || hint != null, enter = fadeIn(), exit = fadeOut()) {
                Text(
                    m?.text ?: hint ?: "",
                    style = MaterialTheme.typography.titleSmall,
                    color = when (m?.kind) {
                        Flash.Kind.GOOD -> colors.good
                        Flash.Kind.BONUS -> colors.bonus
                        Flash.Kind.BAD -> colors.bad
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

// ---- Buttons ----

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActionButtons(
    playing: Boolean,
    wordLength: Int,
    ready: Boolean,
    click: () -> Unit,
    actions: GameActions,
    modifier: Modifier,
) {
    val hasWord = wordLength > 0
    Row(modifier, horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        RoundButton(
            enabled = playing, description = "Shuffle letters",
            onClick = { click(); actions.shuffle() },
        ) { Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(28.dp)) }
        RoundButton(
            enabled = playing && hasWord, description = "Delete letter",
            onClick = { click(); actions.delete() },
            onLongClick = { click(); actions.clear() }, longClickLabel = "Clear word",
        ) { Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = null, modifier = Modifier.size(28.dp)) }
        // Submit lights up once the word is long enough and uses the centre letter; before
        // that it can still be tapped, which explains "Too short" or "Must use the …".
        RoundButton(
            enabled = playing && hasWord, description = "Submit word", primary = true,
            dimmed = !ready,
            onClick = { click(); actions.submit() },
        ) { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(34.dp)) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RoundButton(
    enabled: Boolean,
    description: String,
    onClick: () -> Unit,
    primary: Boolean = false,
    /** Looks inactive but can still be tapped. */
    dimmed: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
    icon: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (primary) scheme.primary else scheme.primaryContainer
    val content = if (primary) scheme.onPrimary else scheme.onPrimaryContainer
    Surface(
        shape = CircleShape,
        color = if (enabled && !dimmed) container else container.copy(alpha = 0.4f),
        contentColor = if (enabled && !dimmed) content else content.copy(alpha = 0.5f),
        modifier = Modifier
            .size(if (primary) 72.dp else 60.dp)
            .clip(CircleShape)
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = description,
                onLongClick = onLongClick,
                onLongClickLabel = longClickLabel,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) { icon() }
    }
}

// ---- Effects over the game ----

@Composable
private fun Effects(
    flash: Flash?,
    targets: List<Target>,
    count: Int,
    anchors: Anchors,
    trophyEvent: TrophyEvent?,
    onTrophyShown: (Long) -> Unit,
) {
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize()) {
        // A correct word pops up from the word line, holds a moment, then
        // flies into the goal it counts towards.
        val pop = remember { Animatable(1f) }
        val flight = remember { Animatable(0f) }
        var flying by remember { mutableStateOf<Flight?>(null) }
        LaunchedEffect(flash?.id) {
            val f = flash ?: return@LaunchedEffect
            if (f.kind == Flash.Kind.GOOD && f.word.isNotEmpty()) {
                try {
                    flying = Flight(f.word, activeGoal(targets, count - 1), f.id)
                    flight.snapTo(0f)
                    pop.snapTo(1f)
                    pop.animateTo(1.3f, keyframes {
                        durationMillis = POP_MS
                        1.5f at (POP_MS * 0.6f).toInt()
                    })
                    delay(HOLD_MS.toLong())
                    flight.animateTo(1f, tween(FLY_MS, easing = FastOutSlowInEasing))
                } finally {
                    // Also when the next word cuts this one's flight short.
                    if (flying?.id == f.id) flying = null
                }
            }
        }
        // As the word sets off for its goal, a small marker drops into the bar
        // for its length (when the bars are on show).
        val markFlight = remember { Animatable(0f) }
        var marking by remember { mutableStateOf<Flight?>(null) }
        LaunchedEffect(flash?.id) {
            val f = flash ?: return@LaunchedEffect
            if (f.kind == Flash.Kind.GOOD && f.word.isNotEmpty()) {
                try {
                    delay((POP_MS + HOLD_MS).toLong())
                    if (anchors.lengths[f.word.length] == null) return@LaunchedEffect
                    markFlight.snapTo(0f)
                    marking = Flight(f.word, f.word.length, f.id)
                    markFlight.animateTo(1f, tween(MARK_MS, easing = FastOutSlowInEasing))
                } finally {
                    if (marking?.id == f.id) marking = null
                }
            }
        }
        marking?.let { m ->
            val start = anchors.word - anchors.origin
            val end = (anchors.lengths[m.goal] ?: anchors.word) - anchors.origin
            val p = markFlight.value
            val pos = Offset(
                start.x + (end.x - start.x) * p,
                start.y + (end.y - start.y) * p - sin(p * Math.PI).toFloat() * with(density) { 24.dp.toPx() },
            )
            val markColor = LocalGameColors.current.good
            Box(
                Modifier
                    .size(10.dp)
                    .graphicsLayer {
                        translationX = pos.x - size.width / 2
                        translationY = pos.y - size.height / 2
                        alpha = if (p < 0.85f) 1f else (1f - (p - 0.85f) / 0.15f)
                    }
                    .background(markColor, CircleShape),
            )
        }

        // A bonus word shows in its banner, then flies into the bonus badge of
        // the goal being worked towards.
        val bonusFlight = remember { Animatable(0f) }
        var bonusFlying by remember { mutableStateOf<Flight?>(null) }
        LaunchedEffect(flash?.id) {
            val f = flash ?: return@LaunchedEffect
            if (f.kind == Flash.Kind.BONUS && f.word.isNotEmpty()) {
                try {
                    bonusFlight.snapTo(0f)
                    delay(BONUS_HOLD_MS.toLong())
                    bonusFlying = Flight(f.word, activeGoal(targets, count), f.id)
                    bonusFlight.animateTo(1f, tween(FLY_MS, easing = FastOutSlowInEasing))
                } finally {
                    if (bonusFlying?.id == f.id) bonusFlying = null
                }
            }
        }
        bonusFlying?.let { (word, goal) ->
            val start = anchors.word - anchors.origin
            val badge = with(density) { Offset(BONUS_BADGE_OFFSET_X.toPx(), BONUS_BADGE_OFFSET_Y.toPx()) }
            val end = (anchors.gauges[goal]?.plus(badge) ?: anchors.word) - anchors.origin
            val p = bonusFlight.value
            val pos = Offset(
                start.x + (end.x - start.x) * p,
                start.y + (end.y - start.y) * p - sin(p * Math.PI).toFloat() * with(density) { 40.dp.toPx() },
            )
            Text(
                "★ $word",
                fontFamily = LocalGameColors.current.wordFont,
                fontSize = wordSize(28),
                color = LocalGameColors.current.bonus,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .graphicsLayer {
                        val s = 1f - 0.85f * p
                        scaleX = s; scaleY = s
                        alpha = if (p < 0.7f) 1f else (1f - (p - 0.7f) / 0.3f)
                        translationX = pos.x - size.width / 2
                        translationY = pos.y - size.height / 2
                    },
            )
        }

        flying?.let { (word, goal) ->
            val lift = with(density) { 6.dp.toPx() } * ((pop.value - 1f) / 0.3f).coerceIn(0f, 1.5f)
            val start = anchors.word - anchors.origin - Offset(0f, lift)
            val end = (anchors.gauges[goal] ?: anchors.word) - anchors.origin
            val p = flight.value
            // Arc upwards slightly as it travels.
            val pos = Offset(
                start.x + (end.x - start.x) * p,
                start.y + (end.y - start.y) * p - sin(p * Math.PI).toFloat() * with(density) { 40.dp.toPx() },
            )
            Text(
                word,
                fontFamily = LocalGameColors.current.wordFont,
                fontSize = wordSize(36),
                color = LocalGameColors.current.good,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .graphicsLayer {
                        val s = pop.value * (1f - 0.88f * p)
                        scaleX = s; scaleY = s
                        alpha = if (p < 0.7f) 1f else (1f - (p - 0.7f) / 0.3f)
                        translationX = pos.x - size.width / 2
                        translationY = pos.y - size.height / 2
                    },
            )
        }

        // Celebrations: reaching a goal, the nine-letter word, or completing the puzzle.
        var banner by remember { mutableStateOf<Pair<String, Long>?>(null) }
        var bannerKind by remember { mutableStateOf(Flash.Kind.GOOD) }
        // Keeps the text while the banner fades out.
        var bannerText by remember { mutableStateOf("") }
        // A second line: a streak this word extended, e.g. "4 days running".
        var bannerSub by remember { mutableStateOf<String?>(null) }
        // Confetti bursts on show; a record time adds a second one.
        val bursts = remember { mutableStateListOf<Burst>() }
        // Each celebration plays out in full, even if another word is submitted
        // meanwhile; cut short, it would leave its banner on screen.
        val celebrations = rememberCoroutineScope()
        // One banner at a time: a trophy waits for the goal banner before it.
        val bannerQueue = remember { Mutex() }
        // A trophy banner's metal; null for the others.
        var bannerMetal by remember { mutableStateOf<Metal?>(null) }
        suspend fun celebrate(f: Flash) = bannerQueue.withLock {
            bannerMetal = null
            if (f.timeUp) {
                bannerKind = Flash.Kind.BAD
                bannerText = "Time's up!"
                bannerSub = null
                banner = bannerText to f.id
                delay(2_000)
                if (banner?.second == f.id) banner = null
                return
            }
            if (f.kind == Flash.Kind.BONUS) {
                // A bonus word doesn't fly to a goal: it shows in gold where it was made.
                bannerKind = Flash.Kind.BONUS
                bannerText = "★ ${f.word} ★"
                bannerSub = null
                banner = bannerText to f.id
                bursts += Burst(anchors.word - anchors.origin, big = false, id = f.id)
                // The banner gives way as the word flies off to its badge.
                delay(BONUS_HOLD_MS.toLong())
                if (banner?.second == f.id) banner = null
                return
            }
            if (f.kind != Flash.Kind.GOOD) return
            // The celebration, and the streak it extends: (text, streak days, the streak's name).
            val (plain, streak, streakName) = when {
                f.complete -> Triple("Every word found!", f.goalStreak, targets.lastOrNull()?.label)
                f.nineLetter -> Triple("Nine-letter word!", f.nineStreak, "nine-letter")
                f.reachedGoal != null -> Triple("${f.reachedGoal.label}!", f.goalStreak, f.reachedGoal.label)
                // The day's first word only celebrates a milestone.
                f.playedStreak in Streaks.MILESTONES -> Triple("", f.playedStreak, null)
                else -> return
            }
            // A milestone gets its own banner and the big confetti; otherwise a
            // streak of two or more days is a quiet second line.
            val milestone = streak in Streaks.MILESTONES
            val text = when {
                milestone && streakName != null -> "$streak-day $streakName streak!"
                milestone -> "$streak-day streak!"
                else -> plain
            }
            // A milestone banner already says the streak; its second line names the goal, if any.
            val streakLine = when {
                milestone -> plain.ifEmpty { null }
                streak >= 2 -> "$streak days running"
                else -> null
            }
            // Faster than ever to this goal: say so under the streak, if any.
            val bestLine = f.beatBestMs?.let { "Fastest yet! Best was ${Stats.formatTime(it)}" }
            val sub = listOfNotNull(streakLine, bestLine).joinToString("\n").ifEmpty { null }
            delay(LAND_MS.toLong())
            bannerKind = Flash.Kind.GOOD
            val goal = targets.indexOf(f.reachedGoal).takeIf { it >= 0 }
            val from = goal?.let { anchors.gauges[it] } ?: anchors.word
            bursts += Burst(from - anchors.origin, big = f.complete || f.nineLetter || milestone, id = f.id)
            banner = text to f.id
            bannerText = text
            bannerSub = sub
            if (f.beatBestMs != null) {
                // A second pop of confetti, from the banner, for the record time.
                delay(450)
                bursts += Burst(anchors.word - anchors.origin, big = true, id = -f.id)
            }
            delay(if (milestone || f.beatBestMs != null) 2600 else 1800)
            if (banner?.second == f.id) banner = null
        }
        LaunchedEffect(flash?.id) {
            val f = flash ?: return@LaunchedEffect
            celebrations.launch { celebrate(f) }
        }
        // A trophy tier reached: its own banner in the metal, with matching confetti.
        LaunchedEffect(trophyEvent?.id) {
            val e = trophyEvent ?: return@LaunchedEffect
            celebrations.launch {
                // Let the word land first, if nothing else is showing.
                delay(LAND_MS.toLong())
                for (u in e.unlocks) {
                    bannerQueue.withLock {
                        val m = metal(u.tier) ?: return@withLock
                        val (title, name) = trophyBannerText(u.trophy, u.tier)
                        val id = e.id * 16 + u.trophy.ordinal
                        bannerMetal = m
                        bannerText = title
                        bannerSub = name
                        banner = title to id
                        bursts += Burst(anchors.word - anchors.origin, big = true, id = -id, colors = m.confetti)
                        delay(2600)
                        if (banner?.second == id) banner = null
                        // Give the fade a moment before another banner.
                        delay(400)
                    }
                }
                onTrophyShown(e.id)
            }
        }
        bursts.toList().forEach { b -> key(b.id) { Confetti(b) { bursts.remove(b) } } }
        // The banner covers the word line, which is empty once the word has flown off.
        val bannerCentre = anchors.word - anchors.origin
        Box(
            Modifier.fillMaxSize().layout { measurable, constraints ->
                val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    val x = (bannerCentre.x - p.width / 2).roundToInt().coerceIn(0, (constraints.maxWidth - p.width).coerceAtLeast(0))
                    val y = (bannerCentre.y - p.height / 2).roundToInt().coerceAtLeast(0)
                    p.place(x, y)
                }
            },
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = banner != null,
                enter = fadeIn() + scaleIn(initialScale = 0.6f, animationSpec = spring(Spring.DampingRatioMediumBouncy)),
                exit = fadeOut(tween(400)),
            ) {
                val colors = LocalGameColors.current
                val metalNow = bannerMetal
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = when {
                        metalNow != null -> Color.Transparent
                        bannerKind == Flash.Kind.BAD -> colors.bad
                        bannerKind == Flash.Kind.BONUS -> colors.bonusFill
                        else -> colors.good
                    },
                    contentColor = when {
                        metalNow != null -> metalNow.on
                        bannerKind == Flash.Kind.BAD -> colors.onBad
                        bannerKind == Flash.Kind.BONUS -> colors.onBonusFill
                        else -> colors.onGood
                    },
                    shadowElevation = 8.dp,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .then(
                                if (metalNow != null) {
                                    Modifier.background(Brush.linearGradient(listOf(metalNow.light, metalNow.dark, metalNow.light)))
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                    ) {
                        Text(
                            bannerText,
                            fontFamily = LocalGameColors.current.wordFont,
                            fontSize = wordSize(28),
                            maxLines = 1,
                            softWrap = false,
                        )
                        bannerSub?.lines()?.forEach { line ->
                            Text(line, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

private class Burst(val origin: Offset, val big: Boolean, val id: Long, val colors: List<Color>? = null)

private class Particle(
    val angle: Float, val speed: Float, val spin: Float, val color: Color, val w: Float, val h: Float,
)


/** A short burst of confetti from [burst]'s origin, falling under gravity. */
@Composable
private fun Confetti(burst: Burst, onDone: () -> Unit) {
    val palette = burst.colors ?: LocalGameColors.current.confetti
    val particles = remember(burst.id, palette) {
        val r = Random(burst.id)
        List(if (burst.big) 90 else 45) {
            Particle(
                angle = (-Math.PI / 2 + (r.nextFloat() - 0.5f) * Math.PI * 1.4).toFloat(),
                speed = 500f + r.nextFloat() * (if (burst.big) 1100f else 700f),
                spin = (r.nextFloat() - 0.5f) * 1080f,
                color = palette[r.nextInt(palette.size)],
                w = 5f + r.nextFloat() * 5f, // dp
                h = 3f + r.nextFloat() * 3f,
            )
        }
    }
    val time = remember(burst.id) { Animatable(0f) }
    LaunchedEffect(burst.id) {
        time.animateTo(1.8f, tween(1800, easing = LinearEasing))
        onDone()
    }
    Canvas(Modifier.fillMaxSize()) {
        val t = time.value
        val gravity = 1600f
        val fade = (1f - (t - 1.2f) / 0.6f).coerceIn(0f, 1f)
        particles.forEach { p ->
            val x = burst.origin.x + cos(p.angle) * p.speed * t * 0.9f
            val y = burst.origin.y + sin(p.angle) * p.speed * t + gravity * t * t / 2
            rotate(p.spin * t, Offset(x, y)) {
                drawRect(
                    p.color.copy(alpha = fade),
                    topLeft = Offset(x - p.w.dp.toPx() / 2, y - p.h.dp.toPx() / 2),
                    size = Size(p.w.dp.toPx(), p.h.dp.toPx()),
                )
            }
        }
    }
}
