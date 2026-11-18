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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import net.cactii.target.game.Stats
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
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
                                color = when {
                                    centre && picked -> colors.onSelectedCentreCell
                                    centre -> colors.onCentreCell
                                    else -> colors.letter
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The countdown bar: green when there's plenty of time, red as it runs out. */
@Composable
fun TimerBar(game: GameState, modifier: Modifier = Modifier) {
    val fraction = if (game.totalMs > 0) game.remainingMs.toFloat() / game.totalMs else 0f
    val colors = LocalGameColors.current
    // The theme's accent while there's time; its warning colour for the last quarter.
    val lowTime = fraction < 0.25f
    val barColor by animateColorAsState(if (lowTime) colors.bad else colors.gaugeActive, label = "timer")
    val seconds = (game.remainingMs + 999) / 1000
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        LinearProgressIndicator(
            progress = { fraction },
            color = barColor,
            trackColor = colors.gaugeTrack,
            modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)),
            drawStopIndicator = {},
        )
        Spacer(Modifier.width(12.dp))
        Text(
            "%d:%02d".format(seconds / 60, seconds % 60),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = if (lowTime) colors.bad else Color.Unspecified,
            modifier = Modifier.semantics { contentDescription = "$seconds seconds left" },
        )
    }
}

/** The game's active time counting up, shown quietly where a timed game's countdown goes. */
@Composable
fun ElapsedClock(elapsed: State<Long>, modifier: Modifier = Modifier) {
    val ms = elapsed.value
    Text(
        Stats.formatTime(ms),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = "Time played ${Stats.formatTime(ms)}" },
    )
}

/**
 * A nine-letter word. Found: a tick and the word in green on a green tint.
 * Missed: an outline, the word in bold and a "nine-letter word" label, since
 * without the green it would otherwise look like any other word.
 */
@Composable
fun NineLetterChip(
    word: String,
    modifier: Modifier = Modifier,
    found: Boolean = true,
    onClick: (() -> Unit)? = null,
    /** The "nine-letter word" label on a missed one; lists of games leave it off for room. */
    label: Boolean = true,
) {
    val colors = LocalGameColors.current
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier
            .clip(shape)
            .then(
                if (found) Modifier.background(colors.good.copy(alpha = 0.15f))
                else Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, shape),
            )
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Look up definition", onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = if (found) "Nine-letter word found: $word" else "Nine-letter word, missed: $word"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (found) 4.dp else 8.dp),
    ) {
        if (found) Icon(Icons.Default.Check, contentDescription = null, tint = colors.good, modifier = Modifier.size(16.dp))
        Text(
            word,
            fontFamily = colors.wordFont,
            fontSize = wordSize(20),
            fontWeight = FontWeight.Bold,
            color = if (found) colors.good else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        if (!found && label) {
            Text(
                "nine-letter word",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** How a word the player entered is shown. */
enum class WordKind { COUNTED, BONUS, WRONG }

fun GameState.wordKind(word: String) = when {
    isCorrect(word) -> WordKind.COUNTED
    isBonus(word) -> WordKind.BONUS
    else -> WordKind.WRONG
}

/**
 * The player's words, then the bonus words they found and, once the game is
 * over, the words and bonus words they missed.
 */
@Composable
fun WordList(
    game: GameState,
    onWordClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGameColors.current
    val state = rememberLazyGridState()
    // A found nine-letter word goes first, on a line of its own; the rest in columns.
    val nine = remember(game.playerWords, game.puzzle) { game.nineLetterFound }
    val words = remember(game.playerWords, game.puzzle) {
        game.playerWords.filterNot { game.isBonus(it) || it in nine }.sorted()
    }
    val bonus = remember(game.playerWords, game.puzzle) { game.bonusFound.sorted() }
    val missed = remember(game.finished, game.playerWords, game.puzzle) {
        if (game.finished) game.missedWords else emptyList()
    }
    // A missed nine-letter word goes first among the missed, on a line of its own.
    val missedNine = remember(missed) { missed.filter { it.length == 9 } }
    val missedBonus = remember(game.finished, game.playerWords, game.puzzle) {
        if (game.finished) game.missedBonus else emptyList()
    }
    // Scroll to the missed words when the game ends.
    LaunchedEffect(game.finished) {
        if (game.finished && missed.isNotEmpty()) {
            state.animateScrollToItem(nine.size + words.size + 1 + if (bonus.isEmpty()) 0 else bonus.size + 1)
        }
    }
    // As many columns as fit, so short words don't leave most of the width empty:
    // wide enough for a nine-letter word in the theme's word font.
    val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
    val columnWidth = if (colors.wordFont == Handwriting) 128.dp else 112.dp
    LazyVerticalGrid(GridCells.Adaptive(minSize = columnWidth), modifier, state = state) {
        item(span = full) { ListHeader("YOUR WORDS (${game.correctCount})") }
        if (words.isEmpty() && nine.isEmpty()) {
            item(span = full) {
                Text(
                    "Tap letters, then Submit.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        items(nine, key = { "n:$it" }, span = { GridItemSpan(maxLineSpan) }) { word ->
            Box(Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                NineLetterChip(word, onClick = { onWordClick(word) })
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
        if (bonus.isNotEmpty()) {
            item(span = full) { ListHeader("★ BONUS WORDS (${bonus.size}) · NOT COUNTED") }
            items(bonus, key = { "b:$it" }) { word ->
                WordRow(word, colors.bonus, strike = false, description = "$word, bonus word") { onWordClick(word) }
            }
        }
        if (missed.isNotEmpty()) {
            item(span = full) { ListHeader("MISSED WORDS (${missed.size})") }
            items(missedNine, key = { "mn:$it" }, span = { GridItemSpan(maxLineSpan) }) { word ->
                Box(Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                    NineLetterChip(word, found = false, onClick = { onWordClick(word) })
                }
            }
            items(missed.filterNot { it in missedNine }, key = { "m:$it" }) { word ->
                WordRow(word, MaterialTheme.colorScheme.onSurface, strike = false, description = word) {
                    onWordClick(word)
                }
            }
        }
        if (missedBonus.isNotEmpty()) {
            item(span = full) { ListHeader("★ BONUS WORDS YOU COULD HAVE FOUND (${missedBonus.size})") }
            items(missedBonus, key = { "mb:$it" }) { word ->
                WordRow(
                    word, colors.bonus.copy(alpha = 0.75f), strike = false, description = "$word, bonus word",
                ) { onWordClick(word) }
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
        fontFamily = LocalGameColors.current.wordFont,
        fontSize = wordSize(22),
        color = color,
        textDecoration = if (strike) TextDecoration.LineThrough else null,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Look up definition", onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = 8.dp, vertical = 6.dp),
    )
}
