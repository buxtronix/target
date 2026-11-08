package net.cactii.target.ui

import android.view.SoundEffectConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import net.cactii.target.Flash
import net.cactii.target.game.GameState

/** Plays the system click sound, if sounds are on. */
@Composable
fun rememberClick(enabled: Boolean): () -> Unit {
    val view = LocalView.current
    return remember(view, enabled) { { if (enabled) view.playSoundEffect(SoundEffectConstants.CLICK) } }
}

/** The 3×3 letter grid. The centre square is shaded; picked letters are highlighted. */
@Composable
fun LetterGrid(
    letters: String,
    selection: List<Int>,
    enabled: Boolean,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGameColors.current
    BoxWithConstraints(modifier.aspectRatio(1f)) {
        val cell = maxWidth / 3
        val line = (maxWidth / 90).coerceAtLeast(2.dp)
        val fontSize = with(LocalDensity.current) { (cell * 0.55f).toSp() }
        Column(Modifier.fillMaxSize().border(line, colors.gridLine)) {
            for (row in 0 until 3) {
                Row(Modifier.weight(1f)) {
                    for (col in 0 until 3) {
                        val index = row * 3 + col
                        val picked = index in selection
                        val centre = index == 4
                        val background by animateColorAsState(
                            when {
                                picked && centre -> colors.selectedCentreCell
                                picked -> colors.selectedCell
                                centre -> colors.centreCell
                                else -> Color.Transparent
                            },
                            label = "cell",
                        )
                        val letter = letters.getOrNull(index)?.toString() ?: ""
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .border(line / 2, colors.gridLine)
                                .background(background)
                                .clickable(enabled = enabled && !picked, role = Role.Button) { onTap(index) }
                                .semantics {
                                    contentDescription = if (centre) "Centre letter $letter" else "Letter $letter"
                                    selected = picked
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                letter,
                                fontSize = fontSize,
                                fontWeight = FontWeight.Bold,
                                color = if (centre && !picked) colors.onCentreCell else colors.letter,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Good / Very good / Excellent targets and the player's count. */
@Composable
fun TargetsPanel(game: GameState, modifier: Modifier = Modifier, horizontal: Boolean = false) {
    val colors = LocalGameColors.current
    val p = game.puzzle
    val entries = listOf(
        "Good" to p.goodTarget, "Very good" to p.veryGoodTarget, "Excellent" to p.excellentTarget,
    )
    val panel = Modifier.clip(RoundedCornerShape(8.dp)).background(colors.panel).padding(10.dp)
    if (horizontal) {
        Row(modifier.then(panel), horizontalArrangement = Arrangement.SpaceBetween) {
            entries.forEach { (label, n) -> Target(label, n, Modifier.weight(1f)) }
            Target("You", game.correctCount, Modifier.weight(1f), colors.good)
        }
    } else {
        Column(modifier.then(panel), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            entries.forEach { (label, n) -> Target(label, n) }
            Target("You", game.correctCount, color = colors.good)
        }
    }
}

@Composable
private fun Target(label: String, words: Int, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = color)
        Text(
            "$words words",
            style = MaterialTheme.typography.bodyLarge,
            color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else color,
        )
    }
}

/** The countdown bar: green when there's plenty of time, red as it runs out. */
@Composable
fun TimerBar(game: GameState, modifier: Modifier = Modifier) {
    val fraction = if (game.totalMs > 0) game.remainingMs.toFloat() / game.totalMs else 0f
    val colors = LocalGameColors.current
    val barColor = lerp(colors.bad, colors.good, fraction.coerceIn(0f, 1f))
    val seconds = (game.remainingMs + 999) / 1000
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        LinearProgressIndicator(
            progress = { fraction },
            color = barColor,
            trackColor = barColor.copy(alpha = 0.2f),
            modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)),
            drawStopIndicator = {},
        )
        Spacer(Modifier.width(12.dp))
        Text(
            "%d:%02d".format(seconds / 60, seconds % 60),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { contentDescription = "$seconds seconds left" },
        )
    }
}

/**
 * The word being built, with Delete and Submit. Results ("GOOD! +25s") flash
 * over the word briefly; when the game is over it shows the rating.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WordEntry(
    word: String,
    flash: Flash?,
    restingText: String,
    enabled: Boolean,
    sounds: Boolean,
    onDelete: () -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGameColors.current
    val click = rememberClick(sounds)
    var shownFlash by remember { mutableStateOf<Flash?>(null) }
    LaunchedEffect(flash?.id) {
        shownFlash = flash
        if (flash != null) {
            delay(1300)
            shownFlash = null
        }
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .weight(1f)
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                .background(colors.panel),
            contentAlignment = Alignment.CenterStart,
        ) {
            val current = shownFlash
            val showWord = current == null
            Text(
                if (showWord) word.ifEmpty { if (enabled) "" else restingText } else "",
                fontFamily = Handwriting,
                fontSize = 30.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            androidx.compose.animation.AnimatedVisibility(
                visible = current != null,
                enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.8f),
                exit = fadeOut(tween(400)),
                modifier = Modifier.align(Alignment.Center),
            ) {
                val f = current ?: flash
                Text(
                    f?.text ?: "",
                    fontFamily = Handwriting,
                    fontSize = 30.sp,
                    maxLines = 1,
                    softWrap = false,
                    color = when (f?.kind) {
                        Flash.Kind.GOOD -> colors.good
                        Flash.Kind.BAD -> colors.bad
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )
            }
            HorizontalDivider(
                Modifier.align(Alignment.BottomCenter),
                thickness = 3.dp,
                color = colors.gridLine,
            )
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(8.dp))
                .combinedClickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClickLabel = "Delete letter",
                    onLongClickLabel = "Clear word",
                    onLongClick = { click(); onClear() },
                    onClick = { click(); onDelete() },
                ),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Delete letter (hold to clear)")
            }
        }
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = { click(); onSubmit() },
            enabled = enabled,
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 18.dp),
            modifier = Modifier.height(56.dp),
        ) { Text("Submit", style = MaterialTheme.typography.titleMedium) }
    }
}

/** The player's words and, once the game is over, the ones they missed. */
@Composable
fun WordList(
    game: GameState,
    onWordClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    columnWidth: Dp = 0.dp,
) {
    val colors = LocalGameColors.current
    val state = rememberLazyListState()
    val words = remember(game.playerWords) { game.playerWords.sorted() }
    val missed = remember(game.finished, game.playerWords, game.puzzle) {
        if (game.finished) game.missedWords else emptyList()
    }
    // Scroll to the missed words when the game ends.
    LaunchedEffect(game.finished) {
        if (game.finished && missed.isNotEmpty()) state.animateScrollToItem(words.size + 1)
    }
    LazyColumn(modifier, state = state) {
        item { ListHeader("YOUR WORDS (${game.correctCount})") }
        if (words.isEmpty()) {
            item {
                Text(
                    "Tap letters, then Submit.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        items(words, key = { "p:$it" }) { word ->
            val correct = game.isCorrect(word)
            WordRow(
                word,
                color = if (correct) colors.good else colors.bad,
                strike = !correct,
                description = if (correct) word else "$word, not a valid word",
                onClick = { onWordClick(word) },
            )
        }
        if (missed.isNotEmpty()) {
            item { ListHeader("MISSED WORDS (${missed.size})") }
            items(missed, key = { "m:$it" }) { word ->
                WordRow(word, MaterialTheme.colorScheme.onSurface, strike = false, description = word) {
                    onWordClick(word)
                }
            }
        }
    }
}

@Composable
private fun ListHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
            .padding(vertical = 6.dp),
    )
}

@Composable
private fun WordRow(word: String, color: Color, strike: Boolean, description: String, onClick: () -> Unit) {
    Text(
        word,
        fontFamily = Handwriting,
        fontSize = 22.sp,
        color = color,
        textDecoration = if (strike) TextDecoration.LineThrough else null,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Look up definition", onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
