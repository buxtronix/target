package net.cactii.target.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import net.cactii.target.R

/** The hand-written font used for words in the Newspaper theme, as in the original game. */
val Handwriting = FontFamily(Font(R.font.handwriting))

/** A size for the theme's word font: [handwritingSp] at the handwriting's scale. */
@Composable
fun wordSize(handwritingSp: Int): TextUnit = (handwritingSp * LocalGameColors.current.wordScale).sp

/** The three looks the app can take. */
enum class AppStyle {
    /** Warm paper and black ink, like the puzzle page of a newspaper. */
    NEWSPAPER,

    /** Clean and bright, with a single blue accent. */
    LIGHT,

    /** Charcoal with soft accents, for low light. */
    DARK,
}

/** Colours specific to the game, beyond Material's scheme. */
@Immutable
data class GameColors(
    val dark: Boolean,
    /** Draw the paper texture behind everything. */
    val paper: Boolean,
    /** The font for words: the player's, the word being built, the word lists. */
    val wordFont: FontFamily,
    /** Sizes for [wordFont] are given for the handwriting; other fonts look bigger and are scaled by this. */
    val wordScale: Float,
    /** Correct words, reached goals. */
    val good: Color,
    /** Text and icons drawn on [good]. */
    val onGood: Color,
    /** Wrong words, running out of time. */
    val bad: Color,
    /** Text drawn on [bad]. */
    val onBad: Color,
    /** Bonus words (accepted, but not counted): text on the page. */
    val bonus: Color,
    /** Bonus badges and banners: a brighter gold fill. */
    val bonusFill: Color,
    /** Text and icons drawn on [bonusFill]. */
    val onBonusFill: Color,
    val gridLine: Color,
    val letter: Color,
    val centreCell: Color,
    val onCentreCell: Color,
    /** Letters picked for the current word. */
    val selectedCell: Color,
    val selectedCentreCell: Color,
    val onSelectedCentreCell: Color,
    /** Soft fill behind grouped content (the word strip, panels). */
    val panel: Color,
    /** The unfilled part of a goal gauge. */
    val gaugeTrack: Color,
    /** The filled part of the goal being worked on. */
    val gaugeActive: Color,
    val confetti: List<Color>,
)

// ---- Newspaper: off-white newsprint, black ink, a highlighter pen ----

private object Newsprint {
    val paper = Color(0xFFF2ECDF)
    val sheet = Color(0xFFF8F4EA)
    val ink = Color(0xFF1F1D1A)
    val greyInk = Color(0xFF5C564C)
    val rule = Color(0xFFCFC6B4)
    val green = Color(0xFF2E6B3F)
    val red = Color(0xFFA8322A)
    val highlighter = Color(0xFFF3D46B)
    val gold = Color(0xFFD4A72C)
}

private val NewspaperGame = GameColors(
    dark = false,
    paper = true,
    wordFont = Handwriting,
    wordScale = 1f,
    good = Newsprint.green,
    onGood = Newsprint.sheet,
    bad = Newsprint.red,
    onBad = Newsprint.sheet,
    bonus = Color(0xFF94690A),
    bonusFill = Color(0xFFE8B931),
    onBonusFill = Newsprint.ink,
    gridLine = Newsprint.ink,
    letter = Newsprint.ink,
    centreCell = Newsprint.ink,
    onCentreCell = Newsprint.sheet,
    selectedCell = Newsprint.highlighter.copy(alpha = 0.75f),
    selectedCentreCell = Newsprint.gold,
    onSelectedCentreCell = Newsprint.ink,
    panel = Newsprint.ink.copy(alpha = 0.06f),
    gaugeTrack = Newsprint.ink.copy(alpha = 0.12f),
    gaugeActive = Newsprint.ink,
    confetti = listOf(Newsprint.red, Newsprint.green, Newsprint.gold, Color(0xFF2F4E6F), Newsprint.ink, Color(0xFFB86B2E)),
)

private val NewspaperScheme = lightColorScheme(
    primary = Newsprint.ink,
    onPrimary = Newsprint.sheet,
    primaryContainer = Color(0xFFE3DAC8),
    onPrimaryContainer = Newsprint.ink,
    secondary = Newsprint.green,
    onSecondary = Newsprint.sheet,
    secondaryContainer = Color(0xFFD9E5D6),
    onSecondaryContainer = Color(0xFF173A22),
    tertiary = Newsprint.red,
    onTertiary = Newsprint.sheet,
    background = Newsprint.paper,
    onBackground = Newsprint.ink,
    surface = Newsprint.sheet,
    onSurface = Newsprint.ink,
    surfaceVariant = Color(0xFFE8E0D0),
    onSurfaceVariant = Newsprint.greyInk,
    surfaceContainerLowest = Color(0xFFFBF8F1),
    surfaceContainerLow = Newsprint.sheet,
    surfaceContainer = Color(0xFFF1EBDF),
    surfaceContainerHigh = Color(0xFFEDE6D8),
    surfaceContainerHighest = Color(0xFFE7DFCF),
    outline = Color(0xFF8F8676),
    outlineVariant = Newsprint.rule,
    error = Newsprint.red,
    onError = Newsprint.sheet,
)

// ---- Light: clean white and cool greys, one blue accent ----

private object Clean {
    val background = Color(0xFFF6F7F9)
    val white = Color(0xFFFFFFFF)
    val text = Color(0xFF1A1D23)
    val subtle = Color(0xFF5A6270)
    val blue = Color(0xFF2F5BD3)
    val paleBlue = Color(0xFFDCE5FB)
    val green = Color(0xFF177A41)
    val red = Color(0xFFC4322E)
}

private val LightGame = GameColors(
    dark = false,
    paper = false,
    wordFont = FontFamily.SansSerif,
    wordScale = 0.8f,
    good = Clean.green,
    onGood = Clean.white,
    bad = Clean.red,
    onBad = Clean.white,
    bonus = Color(0xFFA16207),
    bonusFill = Color(0xFFF6BE34),
    onBonusFill = Color(0xFF3A2600),
    gridLine = Color(0xFF3A404A),
    letter = Clean.text,
    centreCell = Clean.blue,
    onCentreCell = Clean.white,
    selectedCell = Color(0xFFC9D8FA),
    selectedCentreCell = Color(0xFF1D3F9E),
    onSelectedCentreCell = Clean.white,
    panel = Color(0xFFE9ECF1),
    gaugeTrack = Color(0xFFE1E5EB),
    gaugeActive = Clean.blue,
    confetti = listOf(Clean.blue, Clean.green, Color(0xFFF2B42D), Clean.red, Color(0xFF8A4FD8), Color(0xFF17A2B8)),
)

private val LightScheme = lightColorScheme(
    primary = Clean.blue,
    onPrimary = Clean.white,
    primaryContainer = Clean.paleBlue,
    onPrimaryContainer = Color(0xFF0E2A6E),
    secondary = Clean.green,
    onSecondary = Clean.white,
    secondaryContainer = Color(0xFFD5F0DF),
    onSecondaryContainer = Color(0xFF0B3D20),
    tertiary = Clean.red,
    onTertiary = Clean.white,
    background = Clean.background,
    onBackground = Clean.text,
    surface = Clean.white,
    onSurface = Clean.text,
    surfaceVariant = Color(0xFFE6E9EF),
    onSurfaceVariant = Clean.subtle,
    surfaceContainerLowest = Clean.white,
    surfaceContainerLow = Color(0xFFFBFBFC),
    surfaceContainer = Color(0xFFF2F4F7),
    surfaceContainerHigh = Color(0xFFEDF0F4),
    surfaceContainerHighest = Color(0xFFE6E9EF),
    outline = Color(0xFF8A929E),
    outlineVariant = Color(0xFFD3D8E0),
    error = Clean.red,
    onError = Clean.white,
)

// ---- Dark: charcoal with soft, desaturated accents ----

private object Night {
    val background = Color(0xFF121418)
    val surface = Color(0xFF1B1E24)
    val text = Color(0xFFE6E8EC)
    val subtle = Color(0xFFA2A9B4)
    val blue = Color(0xFF8DB2F5)
    val deepBlue = Color(0xFF0D1E3D)
    val green = Color(0xFF7FCB98)
    val red = Color(0xFFF08C84)
}

private val DarkGame = GameColors(
    dark = true,
    paper = false,
    wordFont = FontFamily.SansSerif,
    wordScale = 0.8f,
    good = Night.green,
    onGood = Color(0xFF0C2615),
    bad = Night.red,
    onBad = Color(0xFF3A0B08),
    bonus = Color(0xFFF2B84B),
    bonusFill = Color(0xFFF2B84B),
    onBonusFill = Color(0xFF3A2600),
    gridLine = Color(0xFF59606B),
    letter = Night.text,
    centreCell = Night.blue,
    onCentreCell = Night.deepBlue,
    selectedCell = Color(0xFF34466A),
    selectedCentreCell = Color(0xFFC3D6FB),
    onSelectedCentreCell = Night.deepBlue,
    panel = Color(0x14FFFFFF),
    gaugeTrack = Color(0x26FFFFFF),
    gaugeActive = Night.blue,
    confetti = listOf(Night.blue, Night.green, Color(0xFFF2CF73), Night.red, Color(0xFFC3A0F2), Color(0xFF7FD3DE)),
)

private val DarkScheme = darkColorScheme(
    primary = Night.blue,
    onPrimary = Night.deepBlue,
    primaryContainer = Color(0xFF2A3445),
    onPrimaryContainer = Color(0xFFD7E3FB),
    secondary = Night.green,
    onSecondary = Color(0xFF0C2615),
    secondaryContainer = Color(0xFF1F3A2A),
    onSecondaryContainer = Color(0xFFCDEBD7),
    tertiary = Night.red,
    onTertiary = Color(0xFF3A0B08),
    background = Night.background,
    onBackground = Night.text,
    surface = Night.surface,
    onSurface = Night.text,
    surfaceVariant = Color(0xFF2A2E36),
    onSurfaceVariant = Night.subtle,
    surfaceContainerLowest = Color(0xFF0E1013),
    surfaceContainerLow = Color(0xFF181B20),
    surfaceContainer = Color(0xFF1D2026),
    surfaceContainerHigh = Color(0xFF23272E),
    surfaceContainerHighest = Color(0xFF2B3038),
    outline = Color(0xFF6F7682),
    outlineVariant = Color(0xFF3A3F48),
    error = Night.red,
    onError = Color(0xFF3A0B08),
)

val LocalGameColors = staticCompositionLocalOf { NewspaperGame }

/** Newspaper headings are set in a serif face; the other styles keep the default. */
private fun newspaperTypography(): Typography {
    val base = Typography()
    val serif = FontFamily.Serif
    return base.copy(
        headlineSmall = base.headlineSmall.copy(fontFamily = serif),
        titleLarge = base.titleLarge.copy(fontFamily = serif),
        titleMedium = base.titleMedium.copy(fontFamily = serif),
    )
}

@Composable
fun TargetTheme(style: AppStyle, content: @Composable () -> Unit) {
    val (scheme: ColorScheme, game: GameColors) = when (style) {
        AppStyle.NEWSPAPER -> NewspaperScheme to NewspaperGame
        AppStyle.LIGHT -> LightScheme to LightGame
        AppStyle.DARK -> DarkScheme to DarkGame
    }
    CompositionLocalProvider(LocalGameColors provides game) {
        MaterialTheme(
            colorScheme = scheme,
            typography = if (style == AppStyle.NEWSPAPER) newspaperTypography() else Typography(),
            content = content,
        )
    }
}

/**
 * The screen background: the paper texture in the newspaper style, a plain
 * colour otherwise. Text drawn over it uses the theme's on-background colour;
 * without this, text outside a Material surface defaults to black.
 */
@Composable
fun PaperBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (LocalGameColors.current.paper) {
            Image(
                painterResource(R.drawable.background),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            content()
        }
    }
}
