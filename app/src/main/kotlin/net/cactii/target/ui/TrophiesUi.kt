package net.cactii.target.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.cactii.target.TrophyEvent
import net.cactii.target.TrophyState
import net.cactii.target.game.PuzzleDates
import net.cactii.target.game.Tier
import net.cactii.target.game.Trophy
import net.cactii.target.game.TrophyProgress

/** A metal's colours: light and dark for the medal's sheen, and the colour for marks on it. */
class Metal(val light: Color, val dark: Color, val on: Color) {
    /** Confetti in the metal's shades. */
    val confetti: List<Color> get() = listOf(light, dark, light.copy(alpha = 0.8f), Color.White)
}

/** Each tier's metal (none for [Tier.NONE]). */
fun metal(tier: Tier): Metal? = when (tier) {
    Tier.NONE -> null
    Tier.BRONZE -> Metal(Color(0xFFE6A878), Color(0xFFA8673A), Color(0xFF3B1E08))
    Tier.SILVER -> Metal(Color(0xFFEEF1F4), Color(0xFF9AA3AD), Color(0xFF2B2F33))
    Tier.GOLD -> Metal(Color(0xFFFFE58A), Color(0xFFC9971C), Color(0xFF3A2A00))
    Tier.PLATINUM -> Metal(Color(0xFFF2F8FC), Color(0xFF8FB3C8), Color(0xFF1E3340))
}

/** A trophy's medal: a disc in the tier's metal, or an outline before Bronze. */
@Composable
fun Medal(tier: Tier, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val m = metal(tier)
    val muted = MaterialTheme.colorScheme.outline
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .then(
                if (m != null) Modifier.background(Brush.linearGradient(listOf(m.light, m.dark, m.light)))
                else Modifier.border(2.dp, muted.copy(alpha = 0.6f), CircleShape),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Default.EmojiEvents,
            contentDescription = null,
            tint = m?.on ?: muted.copy(alpha = 0.6f),
            modifier = Modifier.size(size * 0.55f),
        )
    }
}

/** "1,000". */
private fun count(n: Int) = "%,d".format(n)

/** Every trophy: its medal, tier and progress to the next. Tap for the thresholds and dates. */
@Composable
fun TrophiesScreen(state: TrophyState, onOpened: () -> Unit, onBack: () -> Unit) {
    // What was new when the screen opened keeps its dot for this visit, though
    // opening it marks everything as seen.
    val newOnOpen = remember { state.awards.values.filter { it.tier > it.seen }.map { it.trophy }.toSet() }
    LaunchedEffect(Unit) { onOpened() }
    var details by remember { mutableStateOf<TrophyProgress?>(null) }
    SubScreen("Trophies", onBack) { padding ->
        // Two columns on a phone; wider screens (tablets, landscape) get three or four.
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            val columns = when {
                maxWidth >= 840.dp -> 4
                maxWidth >= 600.dp -> 3
                else -> 2
            }
            Column(
                Modifier.widthIn(max = 220.dp * columns).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Earn Bronze, Silver, Gold and Platinum by playing. Tap a trophy to see what each needs.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.progress.chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { p ->
                            TrophyCard(p, isNew = p.trophy in newOnOpen, Modifier.weight(1f)) { details = p }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
    details?.let { p -> TrophyDetails(p, state.awards[p.trophy]?.dates.orEmpty()) { details = null } }
}

@Composable
private fun TrophyCard(p: TrophyProgress, isNew: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val tier = p.tier
    val next = p.next
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)),
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "${p.trophy.title}: ${tier.label}" +
                (next?.let { ", ${count(p.value)} of ${count(it)} for ${Tier.entries[tier.ordinal + 1].label}" } ?: "")
        },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // The medal inside a ring that fills, clockwise from the top, towards
            // the next tier, in that tier's metal.
            val fraction = p.fraction
            val ringMetal = metal(if (next == null) tier else Tier.entries[tier.ordinal + 1])!!
            val track = LocalGameColors.current.gaugeTrack
            Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 6.dp.toPx()
                    val inset = stroke / 2
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    if (fraction > 0f) {
                        drawArc(
                            ringMetal.dark, -90f, 360f * fraction, false, Offset(inset, inset), arcSize,
                            style = Stroke(stroke, cap = StrokeCap.Round),
                        )
                    }
                }
                Medal(tier, size = 74.dp)
                if (isNew) {
                    Box(
                        Modifier.align(Alignment.TopEnd).size(14.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error),
                    )
                }
            }
            Text(p.trophy.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(
                if (tier == Tier.NONE) "Locked" else tier.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                p.progressLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** A trophy's thresholds, and when each tier was reached. */
@Composable
private fun TrophyDetails(p: TrophyProgress, dates: List<String>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Medal(p.tier, size = 56.dp) },
        title = { Text(p.trophy.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(p.trophy.story, style = MaterialTheme.typography.bodyLarge, fontStyle = FontStyle.Italic)
                p.nextStep?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold) }
                p.trophy.thresholds.forEachIndexed { i, needed ->
                    val tier = Tier.entries[i + 1]
                    val earned = dates.getOrNull(i)?.takeIf { p.tier >= tier }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Medal(if (p.tier >= tier) tier else Tier.NONE, size = 28.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tier.label, fontWeight = FontWeight.Bold)
                            Text(
                                earned?.let { "Earned ${PuzzleDates.label(it)}" }
                                    ?: if (p.trophy.streak) "A ${count(needed)}-day streak" else "${count(needed)} ${p.trophy.unit}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Close") } },
    )
}

/** The lobby's announcement of tiers reached outside a game. */
@Composable
fun TrophyDialog(event: TrophyEvent, onSee: () -> Unit, onDismiss: () -> Unit) {
    val best = event.unlocks.maxOf { it.tier }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Medal(best, size = 64.dp) },
        title = { Text(if (event.unlocks.size == 1) "New trophy!" else "New trophies!") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                event.unlocks.forEach { u ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Medal(u.tier, size = 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("${u.tier.label} · ${u.trophy.title}")
                    }
                }
            }
        },
        confirmButton = { TextButton(onSee) { Text("See trophies") } },
        dismissButton = { TextButton(onDismiss) { Text("Close") } },
    )
}

/** For banners: "Silver trophy" over the trophy's name. */
fun trophyBannerText(trophy: Trophy, tier: Tier) = "${tier.label} trophy" to trophy.title
