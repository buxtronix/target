package net.cactii.target.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import android.os.SystemClock
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import net.cactii.target.data.KeepScreen
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import net.cactii.target.GameViewModel
import net.cactii.target.data.SettingsStore

private object Routes {
    const val GAME = "game"
    /** The home screen, titled "Target". */
    const val LOBBY = "lobby"
    const val OPTIONS = "options"
    const val TROPHIES = "trophies"
    const val DEFINE = "define/{word}"
    fun define(word: String) = "define/$word"
}

private fun NavHostController.back() {
    if (previousBackStackEntry != null) popBackStack()
}

/** Back to the lobby. When the app opened on the game, the lobby isn't below it yet, so it replaces the game. */
private fun NavHostController.toLobby() {
    if (!popBackStack(Routes.LOBBY, inclusive = false)) {
        navigate(Routes.LOBBY) { popUpTo(Routes.GAME) { inclusive = true } }
    }
}

/** To the game, from the lobby or a screen opened from it, leaving the lobby below. */
private fun NavHostController.toGame() {
    if (!popBackStack(Routes.GAME, inclusive = false)) {
        navigate(Routes.GAME) {
            popUpTo(Routes.LOBBY)
            launchSingleTop = true
        }
    }
}

@Composable
fun TargetApp(vm: GameViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settings.settings.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val context = LocalContext.current

    var showHelp by rememberSaveable { mutableStateOf(false) }
    var showChanges by rememberSaveable { mutableStateOf(false) }
    // Where the app opens, worked out once the saved game has loaded: the game
    // if it was left from an unfinished game, otherwise the lobby.
    var start by rememberSaveable { mutableStateOf<String?>(null) }
    var tourOpen by rememberSaveable { mutableStateOf(false) }
    var lobbyTourOpen by rememberSaveable { mutableStateOf(false) }

    val packageInfo = remember { context.packageManager.getPackageInfo(context.packageName, 0) }
    // Show what's new once after an update, but not on a fresh install: a new
    // player has nothing to compare with. Android sets the last update time to
    // the install time on a fresh install, and moves it on with each update.
    LaunchedEffect(Unit) {
        val version = PackageInfoCompat.getLongVersionCode(packageInfo).toInt()
        if (vm.settings.lastVersionSeen != version) {
            vm.settings.lastVersionSeen = version
            val freshInstall = packageInfo.firstInstallTime == packageInfo.lastUpdateTime
            if (!freshInstall) showChanges = true
        }
    }
    LaunchedEffect(state.loading) {
        if (start == null && !state.loading) {
            val leftFromGame = vm.settings.lastScreen == SettingsStore.SCREEN_GAME
            start = if (leftFromGame && state.playing) Routes.GAME else Routes.LOBBY
        }
    }
    // Keep the screen on while a game is being played: always, never, or for
    // two minutes after the last touch. Touches restart the wait.
    val view = LocalView.current
    val touches = remember { MutableStateFlow(SystemClock.uptimeMillis()) }
    LaunchedEffect(settings.keepScreen, state.playing) {
        when {
            !state.playing || settings.keepScreen == KeepScreen.NEVER -> view.keepScreenOn = false
            settings.keepScreen == KeepScreen.ALWAYS -> view.keepScreenOn = true
            else -> touches.collectLatest {
                view.keepScreenOn = true
                delay(KeepScreen.IDLE_MS)
                view.keepScreenOn = false
            }
        }
    }
    DisposableEffect(Unit) { onDispose { view.keepScreenOn = false } }
    val elapsed = vm.elapsed.collectAsStateWithLifecycle()

    val startRoute = start
    if (startRoute == null) {
        PaperBackground {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
    } else NavHost(
        nav, startDestination = startRoute,
        // Sees every touch on the way down, without taking it.
        modifier = Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial)
                    touches.value = SystemClock.uptimeMillis()
                }
            }
        },
    ) {
        composable(Routes.GAME) {
            LaunchedEffect(Unit) { vm.settings.lastScreen = SettingsStore.SCREEN_GAME }
            BackHandler { nav.toLobby() }
            // First time a game is on screen, show the tour, once What's new is out of the
            // way (someone updating from 1.x comes straight back into their game).
            LaunchedEffect(state.loading, state.game != null, settings.tourSeen, showChanges) {
                if (!state.loading && state.game != null && !settings.tourSeen && !showChanges) tourOpen = true
            }
            LaunchedEffect(tourOpen) { vm.setTourOpen(tourOpen) }
            // The timer runs only while this screen is showing and the app is in front.
            LifecycleResumeEffect(Unit) {
                vm.setGameVisible(true)
                onPauseOrDispose { vm.setGameVisible(false) }
            }
            GameScreen(
                state, settings,
                onMessageShown = vm::messageShown,
                GameActions(
                    tapLetter = vm::tapLetter,
                    delete = vm::deleteLetter,
                    clear = vm::clearWord,
                    submit = vm::submit,
                    shuffle = vm::shuffle,
                    finish = vm::finishGame,
                    lobby = { nav.toLobby() },
                    keep = vm::setCurrentLocked,
                    elapsed = elapsed,
                    trophyShown = vm::trophyShown,
                    options = { nav.navigate(Routes.OPTIONS) },
                    help = { showHelp = true },
                    define = { nav.navigate(Routes.define(it)) },
                    restart = vm::restartCurrent,
                ),
                showTour = tourOpen,
                onTourDone = { tourOpen = false; vm.settings.setTourSeen(true) },
            )
        }
        composable(Routes.LOBBY) {
            LaunchedEffect(Unit) { vm.settings.lastScreen = SettingsStore.SCREEN_LOBBY }
            // First time in the lobby (a fresh install, or the update that brought
            // it): a short tour, once What's new is out of the way.
            LaunchedEffect(settings.lobbyTourSeen, showChanges) {
                if (!settings.lobbyTourSeen && !showChanges) lobbyTourOpen = true
            }
            val daily by vm.daily.collectAsStateWithLifecycle()
            val targetDaily by vm.targetDaily.collectAsStateWithLifecycle()
            val kept by vm.kept.collectAsStateWithLifecycle()
            val streaks by vm.streaks.collectAsStateWithLifecycle()
            val trophies by vm.trophies.collectAsStateWithLifecycle()
            LobbyScreen(
                settings,
                current = state.game.takeIf { !state.loading },
                currentLocked = state.locked,
                currentIsDay = state.home == null,
                smhDays = daily,
                dailyDays = targetDaily,
                kept = kept,
                streaks = streaks,
                trophies = trophies,
                lobbyTrophies = state.lobbyTrophies,
                onLobbyTrophiesShown = vm::lobbyTrophiesShown,
                onTrophies = { nav.navigate(Routes.TROPHIES) },
                message = state.message,
                onMessageShown = vm::messageShown,
                onRefresh = {
                    vm.refreshDaily(); vm.refreshTargetDaily(); vm.refreshKept()
                    vm.refreshStreaks(announce = true); vm.checkTrophies(inGame = false)
                },
                onContinue = { nav.toGame() },
                onTimed = vm.settings::setTimedGame,
                onStart = { d, timed -> vm.newGame(d, timed); nav.toGame() },
                onPlayDaily = { id -> vm.playTargetDaily(id); nav.toGame() },
                onRestartDaily = { id -> vm.restartTargetDaily(id); nav.toGame() },
                onPlaySmh = { date -> vm.playDaily(date); nav.toGame() },
                onRestartSmh = { date -> vm.restartDaily(date); nav.toGame() },
                onOpenKept = { key -> vm.openKept(key); nav.toGame() },
                onLock = vm::setLocked,
                onDelete = vm::deleteKept,
                onUndoDelete = vm::undoDelete,
                loadStats = vm::statsSummary,
                onOptions = { nav.navigate(Routes.OPTIONS) },
                onHelp = { showHelp = true },
                showTour = lobbyTourOpen,
                onTourDone = { lobbyTourOpen = false; vm.settings.setLobbyTourSeen(true) },
            )
        }
        composable(Routes.TROPHIES) {
            val trophies by vm.trophies.collectAsStateWithLifecycle()
            TrophiesScreen(trophies, onOpened = vm::trophiesSeen, onBack = { nav.back() })
        }
        composable(Routes.OPTIONS) {
            OptionsScreen(
                settings,
                onTheme = vm.settings::setTheme,
                onSpelling = vm.settings::setSpelling,
                onKeepScreen = vm.settings::setKeepScreen,
                onShowElapsed = vm.settings::setShowElapsed,
                onShareTime = vm.settings::setShareTime,
                onSmhEnabled = vm.settings::setSmhEnabled,
                onSounds = vm.settings::setSounds,
                onHaptics = vm.settings::setHaptics,
                onLengthHints = vm.settings::setLengthHints,
                onGridOnRight = vm.settings::setGridOnRight,
                onShowIncorrect = vm.settings::setShowIncorrectWords,
                onBack = { nav.back() },
            )
        }
        composable(Routes.DEFINE) { entry ->
            DefinitionScreen(entry.arguments?.getString("word").orEmpty(), onBack = { nav.back() })
        }
    }

    if (showHelp) {
        HelpDialog(
            // With the build number, so testers can say which build they have: "2.0 (21)".
            versionName = "${packageInfo.versionName.orEmpty()} (${PackageInfoCompat.getLongVersionCode(packageInfo)})",
            onChanges = { showHelp = false; showChanges = true },
            onDismiss = { showHelp = false },
            // Offered when there's a game to show it over.
            // The tour for the screen Help was opened from: the lobby's, or the game's.
            onTour = if (start == null) null else {
                {
                    showHelp = false
                    if (nav.currentBackStackEntry?.destination?.route == Routes.LOBBY) {
                        lobbyTourOpen = true
                    } else if (state.game != null) {
                        nav.toGame()
                        tourOpen = true
                    }
                }
            },
        )
    }
    if (showChanges) ChangesDialog(onDismiss = { showChanges = false })
}
