package net.cactii.target

import android.content.res.Resources
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.core.graphics.drawable.toDrawable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import net.cactii.target.data.ThemeMode
import net.cactii.target.ui.AppStyle
import net.cactii.target.ui.TargetApp
import net.cactii.target.ui.TargetTheme

class MainActivity : ComponentActivity() {
    private val vm: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val settings by vm.settings.settings.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val style = when (settings.theme) {
                ThemeMode.SYSTEM -> if (systemDark) AppStyle.DARK else AppStyle.NEWSPAPER
                ThemeMode.NEWSPAPER -> AppStyle.NEWSPAPER
                ThemeMode.LIGHT -> AppStyle.LIGHT
                ThemeMode.DARK -> AppStyle.DARK
            }
            val dark = style == AppStyle.DARK
            // The window and the next launch's splash screen in this theme's colours.
            DisposableEffect(style, settings.theme) {
                matchWindowTo(style, followSystem = settings.theme == ThemeMode.SYSTEM)
                onDispose {}
            }
            // Status and navigation bar icons follow the app's theme, not the system's.
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            TargetTheme(style) { TargetApp(vm) }
        }
    }

    /**
     * Gives the window [style]'s background, so nothing shows in the wrong
     * colour while screens change. On Android 13+ also tells the system to use
     * it for the next launch's splash screen; Android 12 and older can't be
     * told, and show the phone's light or dark colour until the app draws.
     * With [followSystem] the splash goes back to following the phone.
     */
    private fun matchWindowTo(style: AppStyle, followSystem: Boolean) {
        val (theme, colour) = when (style) {
            AppStyle.NEWSPAPER -> R.style.Launch_Newspaper to R.color.window_newspaper
            AppStyle.LIGHT -> R.style.Launch_Light to R.color.window_light
            AppStyle.DARK -> R.style.Launch_Dark to R.color.window_dark
        }
        window.setBackgroundDrawable(getColor(colour).toDrawable())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            splashScreen.setSplashScreenTheme(if (followSystem) Resources.ID_NULL else theme)
        }
    }
}
