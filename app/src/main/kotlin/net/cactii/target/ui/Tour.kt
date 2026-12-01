package net.cactii.target.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * The stops on the first-time tour of the game screen, in order. A stop with
 * [target] highlights the part of the screen registered for it with
 * [tourTarget], and is skipped when that part isn't on screen (no timer in an
 * untimed game, say).
 */
enum class TourStep(
    val title: String,
    val text: String,
    val target: Boolean = true,
    /** The stop whose target this one highlights, if it shares one. */
    private val sharesTargetOf: TourStep? = null,
    /** A stop on the lobby's tour rather than the game screen's. */
    val lobby: Boolean = false,
) {
    WELCOME(
        "Welcome to Target",
        "Make as many words as you can from nine letters. This quick tour shows you how.",
        target = false,
    ),
    GRID("The grid", "Tap letters to make a word. Each word must include the centre letter."),
    RULES(
        "Word rules",
        "Words must be at least 4 letters long and use each letter at most once. " +
            "No names or plurals ending in S, though verb forms like BATS are fine. Find the 9-letter word!",
        sharesTargetOf = GRID,
    ),
    WORD_LINE("Your word", "The word you are making shows here."),
    BUTTONS(
        "The buttons",
        "Shuffle the grid, delete letters from your word, and submit your word.",
    ),
    WORDS("Your words", "The words you find go here. Tap to see them all. Then tap a word to see its definition."),
    LENGTHS("Word lengths", "These show how many words there are of each length. They fill up as you find them."),
    GOALS("Goals", "Each ring fills up as you find words. Fill the last ring by finding every word."),
    BONUS(
        "Bonus words",
        "More obscure words are bonus words. When you find one, a gold star appears on the ring. " +
            "Bonus words don't count towards goals.",
        sharesTargetOf = GOALS,
    ),
    TIMER("The clock", "Each word you find adds time. The game ends when the time runs out."),
    FINISH("Finish", "Tap the flag when you are done. You'll see the words you missed."),
    MENU("Menu", "Options and help are here. For a random puzzle, you can also keep the game until you delete it."),
    LOBBY("Home screen", "Go here to start another puzzle, go back to an earlier one, or see your stats."),

    // ---- The lobby's tour, first thing on a fresh install ----
    LOBBY_WELCOME(
        "Welcome to Target",
        "Make as many words as you can from nine letters. This is your home screen: here's a quick look around.",
        target = false, lobby = true,
    ),
    LOBBY_TODAY("Today's puzzles", "Today's global puzzle: a new one every day, the same for everyone, so you can compare with friends. Tap Play to start it.", lobby = true),
    LOBBY_RANDOM("Random puzzle", "Or start a random puzzle: pick how many words to find, and play against the clock if you like.", lobby = true),
    LOBBY_TABS(
        "Your games and stats",
        "Your games has the past week's puzzles and games you've kept. Stats shows how you're doing.",
        lobby = true,
    ),
    LOBBY_TROPHIES("Trophies", "Earn Bronze, Silver, Gold and Platinum trophies as you play. A short tour of the game comes when you start one.", lobby = true),
    ;

    /** The stop whose registered target this one highlights. */
    val anchor: TourStep get() = sharesTargetOf ?: this
}

/** Where each tour target is on screen, in root coordinates, and the stop on show. */
class TourTargets {
    val bounds = mutableStateMapOf<TourStep, Rect>()

    /** The stop the tour is showing, or null when it's closed. */
    var showing by mutableStateOf<TourStep?>(null)
}

val LocalTourTargets = staticCompositionLocalOf<TourTargets?> { null }

/** Marks this element as the part of the screen that [step] of the tour points at. */
fun Modifier.tourTarget(step: TourStep): Modifier = composed {
    val targets = LocalTourTargets.current
    DisposableEffect(targets, step) { onDispose { targets?.bounds?.remove(step) } }
    if (targets == null) this else onGloballyPositioned { targets.bounds[step] = it.boundsInRoot() }
}

/**
 * The tour: dims the screen apart from a cut-out around the current stop's
 * target, with a card explaining it. Tap anywhere or Next to move on.
 */
@Composable
fun TourOverlay(targets: TourTargets, onDone: () -> Unit, lobby: Boolean = false, welcome: Boolean = false) {
    val density = LocalDensity.current
    // The lobby's tour, or the game screen's. The game's skips its welcome when
    // the lobby's tour has given one (a fresh install), but not for someone
    // updating from 1.x, who comes straight back into their game.
    val first = when {
        lobby -> TourStep.LOBBY_WELCOME
        welcome -> TourStep.WELCOME
        else -> TourStep.GRID
    }
    var current by rememberSaveable { mutableStateOf(first) }
    val steps = TourStep.entries.filter { s ->
        s.lobby == lobby && (s != TourStep.WELCOME || welcome) && (!s.target || s.anchor in targets.bounds)
    }
    DisposableEffect(targets) { onDispose { targets.showing = null } }
    BackHandler(onBack = onDone)
    // Opened over a screen that hasn't been laid out yet, no target is known
    // for a frame. Wait for them rather than show an empty tour.
    if (steps.isEmpty()) return
    val step = current.takeIf { it in steps } ?: steps.firstOrNull { it.ordinal > current.ordinal } ?: steps.last()
    val index = steps.indexOf(step)
    LaunchedEffect(step) { targets.showing = step }
    fun next() = if (index < steps.lastIndex) current = steps[index + 1] else onDone()
    fun back() { if (index > 0) current = steps[index - 1] }

    var origin by remember { mutableStateOf(Offset.Zero) }
    val pad = with(density) { 8.dp.toPx() }
    val target = targets.bounds[step.anchor]?.translate(-origin)?.inflate(pad)
    // The cut-out glides between targets; with no target it shrinks to nothing in the middle.
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            .pointerInput(Unit) { detectTapGestures { next() } },
    ) {
        val spec = tween<Float>(350)
        var size by remember { mutableStateOf(Size.Zero) }
        val centre = Offset(size.width / 2, size.height / 2)
        val left by animateFloatAsState(target?.left ?: centre.x, spec, label = "left")
        val top by animateFloatAsState(target?.top ?: centre.y, spec, label = "top")
        val right by animateFloatAsState(target?.right ?: centre.x, spec, label = "right")
        val bottom by animateFloatAsState(target?.bottom ?: centre.y, spec, label = "bottom")
        // On a dark theme dimming alone barely shows, so the scrim is darker
        // there, and a light ring outlines the cut-out on every theme.
        val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val scrim = Color.Black.copy(alpha = if (dark) 0.78f else 0.62f)
        Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
            size = this.size
            drawRect(scrim)
            if (right > left && bottom > top) {
                val corner = CornerRadius(16.dp.toPx())
                val topLeft = Offset(left, top)
                val hole = Size(right - left, bottom - top)
                drawRoundRect(Color.Black, topLeft, hole, corner, blendMode = BlendMode.Clear)
                drawRoundRect(Color.White.copy(alpha = 0.9f), topLeft, hole, corner, style = Stroke(2.5.dp.toPx()))
            }
        }
        // The card sits below a target in the top half of the screen, above one in the bottom half.
        Layout(content = { TourCard(step, index, steps.size, ::next, ::back, onDone) }) { measurables, constraints ->
            val margin = 16.dp.roundToPx()
            val width = minOf(constraints.maxWidth - 2 * margin, 420.dp.roundToPx())
            val card = measurables.first().measure(Constraints(maxWidth = width))
            val gap = 12.dp.roundToPx()
            val y = when {
                target == null -> (constraints.maxHeight - card.height) / 2
                target.center.y < constraints.maxHeight / 2 -> target.bottom.roundToInt() + gap
                else -> target.top.roundToInt() - gap - card.height
            }.coerceIn(margin, (constraints.maxHeight - card.height - margin).coerceAtLeast(margin))
            layout(constraints.maxWidth, constraints.maxHeight) {
                card.place((constraints.maxWidth - card.width) / 2, y)
            }
        }
    }
}

@Composable
private fun TourCard(step: TourStep, index: Int, count: Int, onNext: () -> Unit, onBack: () -> Unit, onSkip: () -> Unit) {
    val last = index == count - 1
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 8.dp,
        // Taps on the card itself don't advance the tour.
        modifier = Modifier.widthIn(max = 420.dp).pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(
            Modifier.padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "${index + 1} of $count",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(step.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(step.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!last) TextButton(onClick = onSkip) { Text("Skip") }
                Spacer(Modifier.weight(1f))
                if (index > 0) TextButton(onClick = onBack) { Text("Back") }
                Button(onClick = onNext) { Text(if (last) "Done" else "Next") }
            }
        }
    }
}
