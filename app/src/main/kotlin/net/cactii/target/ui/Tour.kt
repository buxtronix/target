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
import androidx.compose.ui.graphics.graphicsLayer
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
enum class TourStep(val title: String, val text: String, val target: Boolean = true) {
    WELCOME(
        "Welcome to Target",
        "Make as many words as you can from the nine letters. Here's a quick look around.",
        target = false,
    ),
    GRID(
        "The letters",
        "Tap letters to spell a word. Every word must use the centre letter, each letter only once, " +
            "and be four letters or more. Every puzzle hides at least one nine-letter word.",
    ),
    BUTTONS(
        "Shuffle, delete, submit",
        "Shuffle the outer letters for a fresh look, delete the last letter (hold to clear the word), " +
            "and submit when your word is ready.",
    ),
    WORD_LINE("Your word", "The word you're building shows here, with a note if you've tried it already."),
    GOALS(
        "Goals",
        "Goals to reach. Each ring fills as you find words, and the last means you found them all. A gold ★ " +
            "on a ring counts the bonus words found on the way: rarer words that are accepted but don't count " +
            "towards the goals.",
    ),
    LENGTHS("Words by length", "How many words there are of each length, filling in as you find them."),
    WORDS(
        "Your words",
        "Everything you've found, newest first. Tap here to expand the full list, where you can also tap a word " +
            "for its definition.",
    ),
    TIMER("The clock", "In a timed game every word you find adds time. When it runs out, the game ends."),
    FINISH("Finish", "Done? The flag ends the game and shows the words you missed."),
    MENU(
        "Menu",
        "Start a new game: today's daily puzzle, a random one, or the SMH puzzle. Saved games, options " +
            "and help are here too.",
    ),
}

/** Where each tour target is on screen, in root coordinates. */
class TourTargets {
    val bounds = mutableStateMapOf<TourStep, Rect>()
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
fun TourOverlay(targets: TourTargets, onDone: () -> Unit) {
    val density = LocalDensity.current
    var current by rememberSaveable { mutableStateOf(TourStep.WELCOME) }
    val steps = TourStep.entries.filter { !it.target || it in targets.bounds }
    val step = current.takeIf { it in steps } ?: steps.firstOrNull { it.ordinal > current.ordinal } ?: steps.last()
    val index = steps.indexOf(step)
    fun next() = if (index < steps.lastIndex) current = steps[index + 1] else onDone()
    fun back() { if (index > 0) current = steps[index - 1] }
    BackHandler(onBack = onDone)

    var origin by remember { mutableStateOf(Offset.Zero) }
    val pad = with(density) { 8.dp.toPx() }
    val target = targets.bounds[step]?.translate(-origin)?.inflate(pad)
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
        Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
            size = this.size
            drawRect(Color.Black.copy(alpha = 0.62f))
            if (right > left && bottom > top) {
                drawRoundRect(
                    Color.Black, Offset(left, top), Size(right - left, bottom - top),
                    CornerRadius(16.dp.toPx()), blendMode = BlendMode.Clear,
                )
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
