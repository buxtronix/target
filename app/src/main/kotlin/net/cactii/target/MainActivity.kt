package net.cactii.target

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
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
            // Status and navigation bar icons follow the app's theme, not the system's.
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            TargetTheme(style) { TargetApp(vm) }
        }
    }
}
