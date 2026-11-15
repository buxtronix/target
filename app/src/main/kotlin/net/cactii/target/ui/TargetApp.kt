package net.cactii.target.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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

private object Routes {
    const val GAME = "game"
    const val NEW_GAME = "new"
    const val SAVED = "saved"
    const val SMH = "smh"
    const val DAILY = "daily"
    const val OPTIONS = "options"
    const val DEFINE = "define/{word}"
    fun define(word: String) = "define/$word"
}

private fun NavHostController.back() {
    if (previousBackStackEntry != null) popBackStack()
}

@Composable
fun TargetApp(vm: GameViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settings.settings.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val context = LocalContext.current

    var showHelp by rememberSaveable { mutableStateOf(false) }
    var showChanges by rememberSaveable { mutableStateOf(false) }
    var openedNewGame by rememberSaveable { mutableStateOf(false) }
    var tourOpen by rememberSaveable { mutableStateOf(false) }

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
    // With nothing to resume, go straight to starting a game.
    LaunchedEffect(state.loading, state.game) {
        if (!state.loading && state.game == null && !openedNewGame) {
            openedNewGame = true
            nav.navigate(Routes.NEW_GAME)
        }
    }
    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn, state.playing) {
        view.keepScreenOn = settings.keepScreenOn && state.playing
        onDispose { view.keepScreenOn = false }
    }

    NavHost(nav, startDestination = Routes.GAME) {
        composable(Routes.GAME) {
            // First time a game is on screen, show the tour.
            LaunchedEffect(state.loading, state.game != null, settings.tourSeen) {
                if (!state.loading && state.game != null && !settings.tourSeen) tourOpen = true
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
                    newGame = { nav.navigate(Routes.NEW_GAME) },
                    savedGames = { nav.navigate(Routes.SAVED) },
                    options = { nav.navigate(Routes.OPTIONS) },
                    help = { showHelp = true },
                    define = { nav.navigate(Routes.define(it)) },
                    restart = vm::restartCurrent,
                ),
                showTour = tourOpen,
                onTourDone = { tourOpen = false; vm.settings.setTourSeen(true) },
            )
        }
        composable(Routes.NEW_GAME) {
            val daily by vm.daily.collectAsStateWithLifecycle()
            val targetDaily by vm.targetDaily.collectAsStateWithLifecycle()
            NewGameScreen(
                settings,
                latest = daily.firstOrNull(),
                today = targetDaily.firstOrNull(),
                currentSource = state.game?.puzzle?.source,
                onRefreshDaily = { vm.refreshDaily(); vm.refreshTargetDaily() },
                onTimed = vm.settings::setTimedGame,
                onStart = { d, timed -> vm.newGame(d, timed); nav.popBackStack(Routes.GAME, inclusive = false) },
                onPlayDaily = { id -> vm.playTargetDaily(id); nav.popBackStack(Routes.GAME, inclusive = false) },
                onOpenDaily = { nav.navigate(Routes.DAILY) },
                currentDate = state.game?.puzzle?.date,
                onPlaySmh = { date -> vm.playDaily(date); nav.popBackStack(Routes.GAME, inclusive = false) },
                onOpenSmh = { nav.navigate(Routes.SMH) },
                onBack = { nav.back() },
                onSavedGames = { nav.navigate(Routes.SAVED) { popUpTo(Routes.GAME) } },
                onOptions = { nav.navigate(Routes.OPTIONS) },
                onHelp = { showHelp = true },
            )
        }
        composable(Routes.SMH) {
            val daily by vm.daily.collectAsStateWithLifecycle()
            SmhScreen(
                daily = daily,
                currentDate = state.game?.puzzle?.date,
                onRefreshDaily = vm::refreshDaily,
                onPlay = { date -> vm.playDaily(date); nav.popBackStack(Routes.GAME, inclusive = false) },
                onRestart = { date -> vm.restartDaily(date); nav.popBackStack(Routes.GAME, inclusive = false) },
                onBack = { nav.back() },
            )
        }
        composable(Routes.DAILY) {
            val days by vm.targetDaily.collectAsStateWithLifecycle()
            TargetDailyScreen(
                days = days,
                currentSource = state.game?.puzzle?.source,
                onRefresh = vm::refreshTargetDaily,
                onPlay = { id -> vm.playTargetDaily(id); nav.popBackStack(Routes.GAME, inclusive = false) },
                onRestart = { id -> vm.restartTargetDaily(id); nav.popBackStack(Routes.GAME, inclusive = false) },
                onBack = { nav.back() },
            )
        }
        composable(Routes.SAVED) {
            SavedGamesScreen(
                hasCurrentGame = state.game != null,
                loadSlots = vm::savedSlots,
                onSaveCurrent = vm::saveToSlot,
                onLoad = { vm.loadSlot(it); nav.popBackStack(Routes.GAME, inclusive = false) },
                onDelete = vm::deleteSlot,
                onBack = { nav.back() },
            )
        }
        composable(Routes.OPTIONS) {
            OptionsScreen(
                settings,
                onTheme = vm.settings::setTheme,
                onSpelling = vm.settings::setSpelling,
                onKeepScreenOn = vm.settings::setKeepScreenOn,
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
            versionName = packageInfo.versionName.orEmpty(),
            onChanges = { showHelp = false; showChanges = true },
            onDismiss = { showHelp = false },
            // Offered when there's a game to show it over.
            onTour = state.game?.let { { showHelp = false; nav.popBackStack(Routes.GAME, inclusive = false); tourOpen = true } },
        )
    }
    if (showChanges) ChangesDialog(onDismiss = { showChanges = false })
}
