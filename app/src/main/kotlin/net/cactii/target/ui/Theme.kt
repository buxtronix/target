package net.cactii.target.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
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
import net.cactii.target.R

/** The hand-written font used for words, as in the original game. */
val Handwriting = FontFamily(Font(R.font.handwriting))

/** Colours specific to the game, beyond Material's scheme. */
@Immutable
data class GameColors(
    val dark: Boolean,
    val good: Color,
    val bad: Color,
    val gridLine: Color,
    val centreCell: Color,
    val onCentreCell: Color,
    val selectedCell: Color,
    val selectedCentreCell: Color,
    val letter: Color,
    val panel: Color,
)

private val LightGame = GameColors(
    dark = false,
    good = Color(0xFF1B7A1B),
    bad = Color(0xFFC62828),
    gridLine = Color(0xFF111111),
    centreCell = Color(0xFF6E6E6E),
    onCentreCell = Color.White,
    selectedCell = Color(0xC8FFEE33),
    selectedCentreCell = Color(0xFFC9B81F),
    letter = Color(0xFF111111),
    panel = Color(0x14000000),
)

private val DarkGame = GameColors(
    dark = true,
    good = Color(0xFF7BD67B),
    bad = Color(0xFFFF8A80),
    gridLine = Color(0xFFD8D4CA),
    centreCell = Color(0xFF8C887F),
    onCentreCell = Color(0xFF111111),
    selectedCell = Color(0x99C9B81F),
    selectedCentreCell = Color(0xFFE0CF3A),
    letter = Color(0xFFEDEAE2),
    panel = Color(0x1AFFFFFF),
)

val LocalGameColors = staticCompositionLocalOf { LightGame }

private val LightScheme = lightColorScheme(
    primary = Color(0xFF4A4A4F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE2DED4),
    onPrimaryContainer = Color(0xFF1E1E21),
    secondary = Color(0xFF1B7A1B),
    background = Color(0xFFEFEBE2),
    surface = Color(0xFFF5F2EA),
    surfaceContainer = Color(0xFFEAE6DC),
    onSurfaceVariant = Color(0xFF55524B),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFD3D0C8),
    onPrimary = Color(0xFF26262A),
    primaryContainer = Color(0xFF3B3B40),
    onPrimaryContainer = Color(0xFFEDEAE2),
    secondary = Color(0xFF7BD67B),
    background = Color(0xFF1B1A18),
    surface = Color(0xFF22211E),
    surfaceContainer = Color(0xFF2A2926),
)

@Composable
fun TargetTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalGameColors provides if (dark) DarkGame else LightGame) {
        MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, content = content)
    }
}

/**
 * The paper background from the original game (a plain dark surface in dark
 * mode). Text drawn over it uses the theme's on-background colour; without
 * this, text outside a Material surface defaults to black.
 */
@Composable
fun PaperBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (!LocalGameColors.current.dark) {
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
