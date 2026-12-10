package com.crimson.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.crimson.launcher.commands.CommandAction
import com.crimson.launcher.domain.AppCategory
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.BackgroundMode
import com.crimson.launcher.domain.GestureAction
import com.crimson.launcher.graphics.CyberBackground
import com.crimson.launcher.graphics.rememberAnimationClock
import com.crimson.launcher.graphics.rememberMinuteClock
import com.crimson.launcher.launcher.LauncherViewModel
import com.crimson.launcher.launcher.SystemActions
import com.crimson.launcher.ui.command.CommandScreen
import com.crimson.launcher.ui.components.AppActionSheet
import com.crimson.launcher.ui.components.AppMenuState
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.CustomizeSheet
import com.crimson.launcher.ui.components.LocalIconCache
import com.crimson.launcher.ui.components.SwipeDirection
import com.crimson.launcher.ui.components.launcherSwipes
import com.crimson.launcher.ui.components.neonPlate
import com.crimson.launcher.ui.components.scanlines
import com.crimson.launcher.ui.dashboard.DashboardScreen
import com.crimson.launcher.ui.drawer.DrawerScreen
import com.crimson.launcher.ui.home.FavouritesScreen
import com.crimson.launcher.ui.home.HomeActions
import com.crimson.launcher.ui.home.HomeScreen
import com.crimson.launcher.ui.settings.SettingsActions
import com.crimson.launcher.ui.settings.SettingsScreen
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.CrimsonTheme
import com.crimson.launcher.ui.theme.LocalCrimson
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.CompositionLocalProvider

enum class Panel { HOME, DRAWER, COMMAND, DASHBOARD, FAVOURITES, SETTINGS }

@Composable
fun LauncherRoot(vm: LauncherViewModel, onAnimatingChanged: (Boolean) -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val battery by vm.battery.collectAsStateWithLifecycle()
    val memory by vm.memory.collectAsStateWithLifecycle()
    val storage by vm.storage.collectAsStateWithLifecycle()
    val network by vm.network.collectAsStateWithLifecycle()
    val powerSave by vm.powerSave.collectAsStateWithLifecycle()
    val batteryHistory by vm.batteryHistory.collectAsStateWithLifecycle()
    val memoryHistory by vm.memoryHistory.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)

    var panel by rememberSaveable { mutableStateOf(Panel.HOME) }
    var drawerQuery by rememberSaveable { mutableStateOf("") }
    var drawerCategory by rememberSaveable { mutableStateOf<AppCategory?>(null) }
    var drawerFocus by remember { mutableStateOf(false) }
    var menuKey by rememberSaveable { mutableStateOf<String?>(null) }
    var customizeOpen by rememberSaveable { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }

    val appsByKey = remember(apps) { apps.associateBy { it.key } }
    val menuApp = menuKey?.let { appsByKey[it] }
    val isDefaultHome = remember(resumed) { SystemActions.isDefaultHome(context) }
    val now by rememberMinuteClock(resumed)

    fun buzz() { if (settings.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    fun goHome() { panel = Panel.HOME; menuKey = null; customizeOpen = false; drawerQuery = ""; drawerCategory = null; keyboard?.hide() }
    fun open(p: Panel) { buzz(); panel = p; drawerFocus = false }

    LaunchedEffect(Unit) { vm.homeEvents.collect { goHome() } }
    LaunchedEffect(Unit) { vm.messages.collectLatest { toast = it; delay(2400); toast = null } }

    // Motion policy: pause when hidden, in battery saver, or with reduced motion.
    val motionAllowed = resumed && !powerSave && !settings.reducedMotion && settings.animationIntensity > 0.01f
    val bgAnimate = motionAllowed && settings.background != BackgroundMode.STATIC
    val hudAnimate = motionAllowed && panel == Panel.HOME && menuApp == null && !customizeOpen
    val animating = bgAnimate || hudAnimate
    LaunchedEffect(animating) { onAnimatingChanged(animating) }
    val clock = rememberAnimationClock(animating)

    fun execute(action: CommandAction) {
        keyboard?.hide()
        when (action) {
            is CommandAction.SearchApps -> { drawerQuery = action.query; drawerCategory = action.category; drawerFocus = false; panel = Panel.DRAWER }
            CommandAction.ShowBattery, CommandAction.OpenDashboard -> panel = Panel.DASHBOARD
            CommandAction.OpenLauncherSettings -> panel = Panel.SETTINGS
            CommandAction.OpenDrawer -> { drawerQuery = ""; drawerCategory = null; panel = Panel.DRAWER }
            else -> { vm.runSystemAction(action); goHome() }
        }
    }

    fun launch(app: AppEntry) { vm.launch(app); keyboard?.hide() }

    fun gesture(a: GestureAction) {
        when (a) {
            GestureAction.NONE -> Unit
            GestureAction.COMMAND -> open(Panel.COMMAND)
            GestureAction.DRAWER -> open(Panel.DRAWER)
            GestureAction.DASHBOARD -> open(Panel.DASHBOARD)
            GestureAction.FAVOURITES -> open(Panel.FAVOURITES)
            GestureAction.SETTINGS -> open(Panel.SETTINGS)
            GestureAction.CAMERA -> { buzz(); if (!SystemActions.camera(context)) vm.toast("NO CAMERA APP FOUND") }
        }
    }

    val swipeHandler = rememberUpdatedState { d: SwipeDirection ->
        when (d) {
            SwipeDirection.UP -> open(Panel.DRAWER)
            SwipeDirection.DOWN -> open(Panel.COMMAND)
            SwipeDirection.LEFT -> open(Panel.DASHBOARD)
            SwipeDirection.RIGHT -> open(Panel.FAVOURITES)
        }
    }
    val doubleTap = rememberUpdatedState(settings.doubleTap)

    BackHandler(enabled = true) {
        when {
            menuKey != null -> menuKey = null
            customizeOpen -> customizeOpen = false
            panel != Panel.HOME -> goHome()
            else -> Unit // Home is the root: never exit the launcher.
        }
    }

    CrimsonTheme(settings) {
        val c = LocalCrimson.current
        CompositionLocalProvider(LocalIconCache provides vm.iconCache) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(c.background)
                    .launcherSwipes(enabled = panel == Panel.HOME && menuKey == null && !customizeOpen) { swipeHandler.value(it) },
            ) {
                val bg = remember { CyberBackground() }
                Canvas(Modifier.fillMaxSize()) {
                    with(bg) { draw(clock.floatValue, settings.background, settings.animationIntensity, bgAnimate, c.accent) }
                }
                // Empty-space layer: double tap + long press (behind content, so icons keep their own gestures).
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = { if (panel == Panel.HOME) gesture(doubleTap.value) },
                                onLongPress = { if (panel == Panel.HOME) { buzz(); customizeOpen = true } },
                            )
                        },
                )

                HomeScreen(
                    settings = settings, appsByKey = appsByKey, now = now, battery = battery, network = network,
                    memory = memory, storage = storage, powerSave = powerSave, isDefaultHome = isDefaultHome,
                    clock = clock, hudAnimate = hudAnimate,
                    actions = HomeActions(
                        openDrawer = { open(Panel.DRAWER) },
                        openCommand = { open(Panel.COMMAND) },
                        openDashboard = { open(Panel.DASHBOARD) },
                        openFavourites = { open(Panel.FAVOURITES) },
                        openSettings = { open(Panel.SETTINGS) },
                        setDefaultHome = { SystemActions.homeSettings(context) },
                        launch = ::launch,
                        longPress = { buzz(); menuKey = it.key },
                    ),
                )

                val reduced = settings.reducedMotion || powerSave
                fun enter(from: SwipeDirection): EnterTransition = if (reduced) fadeIn(tween(120)) else when (from) {
                    SwipeDirection.UP -> slideInVertically(tween(280)) { it } + fadeIn(tween(200))
                    SwipeDirection.DOWN -> slideInVertically(tween(240)) { -it / 3 } + fadeIn(tween(200))
                    SwipeDirection.LEFT -> slideInHorizontally(tween(260)) { it } + fadeIn(tween(200))
                    SwipeDirection.RIGHT -> slideInHorizontally(tween(260)) { -it } + fadeIn(tween(200))
                }
                fun exit(to: SwipeDirection): ExitTransition = if (reduced) fadeOut(tween(100)) else when (to) {
                    SwipeDirection.UP -> slideOutVertically(tween(220)) { it } + fadeOut(tween(180))
                    SwipeDirection.DOWN -> slideOutVertically(tween(200)) { -it / 3 } + fadeOut(tween(160))
                    SwipeDirection.LEFT -> slideOutHorizontally(tween(220)) { it } + fadeOut(tween(180))
                    SwipeDirection.RIGHT -> slideOutHorizontally(tween(220)) { -it } + fadeOut(tween(180))
                }

                AnimatedVisibility(panel == Panel.DRAWER, enter = enter(SwipeDirection.UP), exit = exit(SwipeDirection.UP)) {
                    val recents = remember(settings.recents, appsByKey) { settings.recents.mapNotNull { appsByKey[it] } }
                    DrawerScreen(
                        apps = apps, recents = recents, settings = settings,
                        query = drawerQuery, onQuery = { drawerQuery = it },
                        category = drawerCategory, onCategory = { drawerCategory = it },
                        focusSearch = drawerFocus,
                        onLaunch = { launch(it) },
                        onLongPress = { buzz(); menuKey = it.key },
                        onRunAsCommand = { q -> vm.suggest(q).firstOrNull()?.let { execute(it.action) } ?: vm.toast("NO COMMAND MATCHED") },
                        onClose = { goHome() },
                    )
                }
                AnimatedVisibility(panel == Panel.COMMAND, enter = enter(SwipeDirection.DOWN), exit = exit(SwipeDirection.DOWN)) {
                    CommandScreen(
                        suggest = vm::suggest, appsVersion = apps, iconStyle = settings.iconStyle,
                        onExecute = ::execute, onClose = { goHome() },
                    )
                }
                AnimatedVisibility(panel == Panel.DASHBOARD, enter = enter(SwipeDirection.LEFT), exit = exit(SwipeDirection.LEFT)) {
                    DashboardScreen(battery, memory, storage, network, powerSave, vm.device, batteryHistory, memoryHistory, onClose = { goHome() })
                }
                AnimatedVisibility(panel == Panel.FAVOURITES, enter = enter(SwipeDirection.RIGHT), exit = exit(SwipeDirection.RIGHT)) {
                    val favs = remember(settings.favorites, appsByKey) { settings.favorites.mapNotNull { appsByKey[it] } }
                    FavouritesScreen(
                        favourites = favs, iconStyle = settings.iconStyle,
                        onLaunch = { launch(it) }, onMove = { a, d -> vm.movePin(a.key, d) }, onUnpin = { vm.togglePin(it.key) },
                        onClose = { goHome() },
                    )
                }
                AnimatedVisibility(panel == Panel.SETTINGS, enter = enter(SwipeDirection.UP), exit = exit(SwipeDirection.UP)) {
                    val dockApps = remember(settings.dock, appsByKey) { settings.dock.orEmpty().mapNotNull { appsByKey[it] } }
                    SettingsScreen(
                        settings = settings, dockApps = dockApps, powerSave = powerSave,
                        actions = SettingsActions(
                            update = vm::updateSettings,
                            moveDock = vm::moveDock,
                            removeDock = vm::toggleDock,
                            resetDock = { vm.resetDock() },
                            openHomeSettings = { SystemActions.homeSettings(context) },
                        ),
                        onClose = { goHome() },
                    )
                }

                // Subtle CRT scanline texture over everything (own cached layer, no input).
                Spacer(Modifier.fillMaxSize().scanlines(c.accent, alpha = 0.03f))

                AnimatedVisibility(customizeOpen, enter = fadeIn(), exit = fadeOut()) {
                    CustomizeSheet(settings, vm::updateSettings, onAllSettings = { customizeOpen = false; panel = Panel.SETTINGS }, onDismiss = { customizeOpen = false })
                }
                if (menuApp != null) {
                    val pinIndex = settings.favorites.indexOf(menuApp.key)
                    AppActionSheet(
                        app = menuApp, style = settings.iconStyle,
                        state = AppMenuState(pinIndex >= 0, menuApp.key in settings.dock.orEmpty(), pinIndex, settings.favorites.size),
                        onOpen = { menuKey = null; launch(menuApp) },
                        onTogglePin = { vm.togglePin(menuApp.key); menuKey = null },
                        onMovePin = { d -> vm.movePin(menuApp.key, d) },
                        onToggleDock = { vm.toggleDock(menuApp.key); menuKey = null },
                        onAppInfo = { menuKey = null; vm.openAppInfo(menuApp) },
                        onDismiss = { menuKey = null },
                    )
                }

                toast?.let { msg ->
                    Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(top = 60.dp, start = 24.dp, end = 24.dp), contentAlignment = Alignment.TopCenter) {
                        CText(
                            msg,
                            Modifier.neonPlate(c.accent, c.surface, remember { ChamferShape(8.dp) }, glow = 1f).padding(horizontal = 16.dp, vertical = 10.dp),
                            size = 13.sp, family = CrimsonFonts.orbitron, weight = FontWeight.SemiBold, spacing = 1.5.sp,
                        )
                    }
                }
            }
        }
    }
}
