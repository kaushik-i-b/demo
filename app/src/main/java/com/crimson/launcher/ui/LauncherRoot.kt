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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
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
import com.crimson.launcher.domain.FOLDER_PREFIX
import com.crimson.launcher.domain.GestureAction
import com.crimson.launcher.domain.IconGesture
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.domain.PowerMode
import com.crimson.launcher.domain.WallpaperMode
import com.crimson.launcher.graphics.CyberBackground
import com.crimson.launcher.graphics.rememberAnimationClock
import com.crimson.launcher.graphics.rememberMinuteClock
import com.crimson.launcher.intelligence.Assistants
import com.crimson.launcher.launcher.LauncherViewModel
import com.crimson.launcher.launcher.SystemActions
import com.crimson.launcher.notifications.NotificationState
import com.crimson.launcher.ui.command.CommandScreen
import com.crimson.launcher.ui.components.AppActionSheet
import com.crimson.launcher.ui.components.AppMenuActions
import com.crimson.launcher.ui.components.AppMenuState
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.CustomizeSheet
import com.crimson.launcher.ui.components.FolderSheet
import com.crimson.launcher.ui.components.IconGestureHandlers
import com.crimson.launcher.ui.components.IconLook
import com.crimson.launcher.ui.components.LocalIconCache
import com.crimson.launcher.ui.components.LocalIconLook
import com.crimson.launcher.ui.components.SwipeDirection
import com.crimson.launcher.ui.components.launcherSwipes
import com.crimson.launcher.ui.components.neonPlate
import com.crimson.launcher.ui.components.scanlines
import com.crimson.launcher.ui.dashboard.DashboardScreen
import com.crimson.launcher.ui.drawer.DrawerScreen
import com.crimson.launcher.ui.home.FavouritesScreen
import com.crimson.launcher.ui.home.HomeActions
import com.crimson.launcher.ui.home.HomeScreen
import com.crimson.launcher.ui.home.UltraActions
import com.crimson.launcher.ui.home.UltraHome
import com.crimson.launcher.ui.settings.SettingsActions
import com.crimson.launcher.ui.settings.SettingsData
import com.crimson.launcher.ui.settings.SettingsScreen
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.CrimsonTheme
import com.crimson.launcher.ui.theme.LocalCrimson
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

enum class Panel { HOME, DRAWER, COMMAND, DASHBOARD, FAVOURITES, SETTINGS, WIDGETS, LAB, THEME, SEARCH_SETTINGS, BACKUP, GLYPH, PROFILES, CONTROL, NOTIFICATIONS, EDGE, LOCK_STUDIO, CHARGE, CUSTOMIZE }

/** Callbacks into the Activity (things Compose can't do itself). */
class HostCallbacks(
    val onAnimatingChanged: (Boolean) -> Unit,
    val onWallpaperMode: (Boolean) -> Unit,
    val onWindowColor: (Int) -> Unit = {},
)

@Composable
fun LauncherRoot(vm: LauncherViewModel, host: HostCallbacks, extraPanels: ExtraPanels = ExtraPanels()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val allApps by vm.allApps.collectAsStateWithLifecycle()
    val battery by vm.battery.collectAsStateWithLifecycle()
    val memory by vm.memory.collectAsStateWithLifecycle()
    val storage by vm.storage.collectAsStateWithLifecycle()
    val network by vm.network.collectAsStateWithLifecycle()
    val powerSave by vm.powerSave.collectAsStateWithLifecycle()
    val power by vm.power.collectAsStateWithLifecycle()
    val batteryHistory by vm.batteryHistory.collectAsStateWithLifecycle()
    val memoryHistory by vm.memoryHistory.collectAsStateWithLifecycle()
    val counts by vm.notificationCounts.collectAsStateWithLifecycle()
    val media by vm.media.collectAsStateWithLifecycle()
    val torchOn by vm.torchOn.collectAsStateWithLifecycle()
    val pendingConfirm by vm.confirm.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)

    var panel by rememberSaveable { mutableStateOf(Panel.HOME) }
    var drawerQuery by rememberSaveable { mutableStateOf("") }
    var drawerCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var drawerFocus by remember { mutableStateOf(false) }
    var menuKey by rememberSaveable { mutableStateOf<String?>(null) }
    var folderId by rememberSaveable { mutableStateOf<String?>(null) }
    var customizeOpen by rememberSaveable { mutableStateOf(false) }
    var commandVoice by remember { mutableStateOf(false) }
    /** Sub-panels opened from Settings return to Settings on back/close. */
    var parentPanel by rememberSaveable { mutableStateOf<Panel?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }

    val allByKey = remember(allApps) { allApps.associateBy { it.key } }
    val appsByKey = remember(apps) { apps.associateBy { it.key } }
    val menuApp = menuKey?.let { allByKey[it] }
    val isDefaultHome = remember(resumed) { SystemActions.isDefaultHome(context) }
    val notifGranted = remember(resumed) { NotificationState.isGranted(context) }
    val now by rememberMinuteClock(resumed)
    val calendarPkg = remember(allApps) { SystemActions.calendarPackage(context, allApps) }

    fun buzz() { if (settings.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    fun goHome() {
        parentPanel = null
        vm.searchQuery.value = ""
        panel = Panel.HOME; menuKey = null; folderId = null; customizeOpen = false; drawerQuery = ""; drawerCategory = null; commandVoice = false; keyboard?.hide()
        vm.notifFilter.value = null
    }
    fun open(p: Panel) { buzz(); panel = p; drawerFocus = false }

    LaunchedEffect(Unit) { vm.homeEvents.collect { goHome() } }
    LaunchedEffect(Unit) { vm.assistEvents.collect { menuKey = null; customizeOpen = false; commandVoice = true; panel = Panel.COMMAND } }
    LaunchedEffect(Unit) { vm.messages.collectLatest { toast = it; delay(2600); toast = null } }
    LaunchedEffect(settings.wallpaper) { host.onWallpaperMode(settings.wallpaper == WallpaperMode.SYSTEM) }

    // Power policy decides motion; visibility (resumed) gates everything.
    val ultra = power.ultra
    val bgAnimate = resumed && power.animations && settings.background in setOf(BackgroundMode.HUD, BackgroundMode.FULL) && !ultra
    val hudAnimate = resumed && power.animations && settings.animatedHud && panel == Panel.HOME && menuApp == null && !customizeOpen && !ultra
    val animating = bgAnimate || hudAnimate
    LaunchedEffect(animating) { host.onAnimatingChanged(animating) }
    val clock = rememberAnimationClock(animating)
    // Entering Ultra (manually, by tile or automatically) always lands on the Ultra home.
    LaunchedEffect(ultra) { if (ultra) goHome() }

    fun launch(app: AppEntry) { vm.launch(app); keyboard?.hide() }

    fun execute(action: CommandAction) {
        keyboard?.hide()
        when (action) {
            is CommandAction.SearchApps -> { drawerQuery = action.query; drawerCategory = action.category?.name; drawerFocus = false; panel = Panel.DRAWER }
            CommandAction.ShowBattery, CommandAction.OpenDashboard -> panel = Panel.DASHBOARD
            CommandAction.OpenLauncherSettings -> panel = Panel.SETTINGS
            CommandAction.OpenDrawer -> { drawerQuery = ""; drawerCategory = null; panel = Panel.DRAWER }
            is CommandAction.OpenPanel -> when (action.panel) {
                "ULTRA" -> { vm.toggleUltra(); goHome() }
                else -> panel = runCatching { Panel.valueOf(action.panel) }.getOrDefault(Panel.HOME)
            }
            else -> if (vm.runSystemAction(action)) goHome() else vm.executeIntelligence(action) { d ->
                when (d) {
                    com.crimson.launcher.intelligence.UiDirective.Home -> goHome()
                    com.crimson.launcher.intelligence.UiDirective.Stay -> Unit
                    is com.crimson.launcher.intelligence.UiDirective.Search -> { vm.searchQuery.value = d.query; panel = Panel.COMMAND }
                    is com.crimson.launcher.intelligence.UiDirective.Panel -> { parentPanel = null; panel = runCatching { Panel.valueOf(d.name) }.getOrDefault(Panel.HOME) }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        vm.panelEvents.collect { name ->
            parentPanel = null; menuKey = null; folderId = null
            if (name == "CONTROL") vm.ccOpenLatencyMs.value = -android.os.SystemClock.uptimeMillis()
            panel = runCatching { Panel.valueOf(name) }.getOrDefault(Panel.HOME)
        }
    }

    fun gesture(a: GestureAction) {
        when (a) {
            GestureAction.NONE -> Unit
            GestureAction.SEARCH -> open(Panel.COMMAND)
            GestureAction.DRAWER -> open(Panel.DRAWER)
            GestureAction.DASHBOARD -> open(Panel.DASHBOARD)
            GestureAction.FAVOURITES -> open(Panel.FAVOURITES)
            GestureAction.WIDGETS -> open(if (extraPanels.widgets != null) Panel.WIDGETS else Panel.DASHBOARD)
            GestureAction.SETTINGS -> open(Panel.SETTINGS)
            GestureAction.PERFORMANCE_LAB -> open(if (extraPanels.lab != null) Panel.LAB else Panel.DASHBOARD)
            GestureAction.ASSISTANT -> { buzz(); vm.launchAssistant() }
            GestureAction.CAMERA -> { buzz(); if (!SystemActions.camera(context)) vm.toast("NO CAMERA APP FOUND") }
            GestureAction.FLASHLIGHT -> { buzz(); vm.toggleTorch() }
            GestureAction.ULTRA_TOGGLE -> { buzz(); vm.toggleUltra() }
            GestureAction.CONTROL_CENTRE -> { vm.ccOpenLatencyMs.value = -android.os.SystemClock.uptimeMillis(); open(Panel.CONTROL) }
            GestureAction.NOTIFICATIONS -> open(Panel.NOTIFICATIONS)
            GestureAction.EDGE -> open(Panel.EDGE)
        }
    }

    fun iconAction(app: AppEntry, g: IconGesture) {
        buzz()
        when (g) {
            IconGesture.NONE -> Unit
            IconGesture.SHORTCUTS, IconGesture.MENU -> menuKey = app.key
            IconGesture.APP_INFO -> vm.openAppInfo(app)
            IconGesture.TOGGLE_PIN -> vm.togglePin(app.key)
        }
    }
    val gs = settings.gestures
    fun iconGestures(app: AppEntry): IconGestureHandlers? {
        if (gs.iconSwipeUp == IconGesture.NONE && gs.iconSwipeDown == IconGesture.NONE && gs.iconDoubleTap == IconGesture.NONE) return null
        return IconGestureHandlers(
            onSwipeUp = if (gs.iconSwipeUp != IconGesture.NONE) ({ iconAction(app, gs.iconSwipeUp) }) else null,
            onSwipeDown = if (gs.iconSwipeDown != IconGesture.NONE) ({ iconAction(app, gs.iconSwipeDown) }) else null,
            onDoubleTap = if (gs.iconDoubleTap != IconGesture.NONE) ({ iconAction(app, gs.iconDoubleTap) }) else null,
        )
    }

    val swipeHandler = rememberUpdatedState { d: SwipeDirection ->
        when (d) {
            SwipeDirection.UP -> gesture(settings.gestures.swipeUp)
            SwipeDirection.DOWN -> gesture(settings.gestures.swipeDown)
            SwipeDirection.LEFT -> gesture(settings.gestures.swipeLeft)
            SwipeDirection.RIGHT -> gesture(settings.gestures.swipeRight)
        }
    }
    val doubleTap = rememberUpdatedState(settings.gestures.doubleTap)

    BackHandler(enabled = true) {
        when {
            menuKey != null -> menuKey = null
            folderId != null -> folderId = null
            customizeOpen -> customizeOpen = false
            parentPanel != null && panel != Panel.SETTINGS && panel != Panel.HOME -> { panel = parentPanel!!; parentPanel = null }
            panel != Panel.HOME -> goHome()
            else -> Unit // Home is the root: never exit the launcher.
        }
    }

    val iconLook = IconLook(
        settings = settings.icons,
        counts = if (settings.icons.notificationDots && !ultra) counts else emptyMap(),
        calendarPackage = calendarPkg,
        playingPackage = media?.takeIf { it.playing }?.packageName,
        dayOfMonth = now.dayOfMonth,
    )

    val photoUi = remember(vm) { com.crimson.launcher.photos.PhotoUi(vm.photoStore, vm::assignWidgetPhoto, vm::toast) }
    val homePhoto = settings.photos.homePhoto?.takeIf { (settings.wallpaper == WallpaperMode.PHOTO || settings.look.accentFromPhoto) && photoUi.store.exists(it) }
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    val screenAspect = cfg.screenWidthDp.toFloat() / cfg.screenHeightDp.coerceAtLeast(1)
    val photoAnalysis = com.crimson.launcher.photos.rememberPhotoAnalysisFor(photoUi, homePhoto, settings.photos.homeTransform, screenAspect)
    CompositionLocalProvider(
        com.crimson.launcher.photos.LocalPhotoUi provides photoUi,
        com.crimson.launcher.ui.theme.LocalPhotoAccent provides photoAnalysis?.accent,
    ) {
    CrimsonTheme(settings, decorative = power.decorative && !ultra) {
        val c = LocalCrimson.current
        val windowArgb = c.background.copy(alpha = 1f).toArgb()
        LaunchedEffect(windowArgb) { host.onWindowColor(windowArgb) }
        CompositionLocalProvider(LocalIconCache provides vm.iconCache, LocalIconLook provides iconLook) {
            val showWallpaper = settings.wallpaper == WallpaperMode.SYSTEM
            val showPhoto = !ultra && settings.wallpaper == WallpaperMode.PHOTO && homePhoto != null
            Box(
                Modifier
                    .fillMaxSize()
                    .background(if (ultra) Color.Black else if (showWallpaper) Color.Black.copy(alpha = 0.45f) else c.background)
                    .launcherSwipes(enabled = panel == Panel.HOME && menuKey == null && folderId == null && !customizeOpen && !ultra) { swipeHandler.value(it) },
            ) {
                if (showPhoto) com.crimson.launcher.photos.PhotoBackground(
                    homePhoto!!, settings.photos.homeTransform, settings.photos.dim,
                    // Static blur is skipped while power saving (never real-time).
                    blur = if (power.decorative) settings.photos.blur else 0,
                    analysis = photoAnalysis, darkText = !settings.look.dark,
                )
                if (!ultra && !showWallpaper && !showPhoto && settings.background != BackgroundMode.STATIC) {
                    val bg = remember { CyberBackground() }
                    Canvas(Modifier.fillMaxSize()) {
                        with(bg) { draw(clock.floatValue, settings.background, settings.animationIntensity, bgAnimate, c.accent) }
                    }
                }
                // Charge dashboard opens itself on power connect only when the user asked for it.
                val chargingNow = battery?.charging == true
                LaunchedEffect(chargingNow) { if (chargingNow && settings.charge.autoOpen && panel == Panel.HOME && resumed && !ultra) panel = Panel.CHARGE }
                // Empty-space layer: double tap + long press (behind content, so icons keep their own gestures).
                if (!ultra) Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = { if (panel == Panel.HOME) gesture(doubleTap.value) },
                                onLongPress = { if (panel == Panel.HOME) { buzz(); customizeOpen = true } },
                            )
                        },
                )

                if (ultra) {
                    val essentials = remember(settings.power.essentialApps, allByKey) { settings.power.essentialApps.orEmpty().mapNotNull { allByKey[it] } }
                    UltraHome(
                        now = now, battery = battery, essentials = essentials, torchOn = torchOn,
                        actions = UltraActions(
                            launch = ::launch,
                            toggleTorch = if (vm.flashlight.available) ({ vm.toggleTorch() }) else null,
                            emergency = { SystemActions.emergencyDialer(context) },
                            allApps = { drawerQuery = ""; drawerCategory = null; panel = Panel.DRAWER },
                            exit = { buzz(); vm.setPowerMode(settings.power.modeBeforeAuto ?: settings.power.lastMode.takeIf { it != PowerMode.ULTRA } ?: PowerMode.BALANCED) },
                            androidSaver = { SystemActions.batterySaverSettings(context) },
                        ),
                    )
                } else {
                    HomeScreen(
                        settings = settings, appsByKey = allByKey, now = now, battery = battery, network = network,
                        memory = memory, storage = storage, powerSave = powerSave, isDefaultHome = isDefaultHome,
                        clock = clock, hudAnimate = hudAnimate, powerLabel = power.mode.title,
                        actions = HomeActions(
                            openDrawer = { open(Panel.DRAWER) },
                            openCommand = { open(Panel.COMMAND) },
                            openDashboard = { open(Panel.DASHBOARD) },
                            openFavourites = { open(Panel.FAVOURITES) },
                            openSettings = { open(Panel.SETTINGS) },
                            openWidgets = { gesture(GestureAction.WIDGETS) },
                            assistant = if (power.ai) ({ buzz(); vm.launchAssistant() }) else null,
                            setDefaultHome = { SystemActions.homeSettings(context) },
                            launch = ::launch,
                            longPress = { buzz(); menuKey = it.key },
                            openFolder = { buzz(); folderId = it },
                            iconGestures = ::iconGestures,
                        ),
                    )
                    if (settings.edge.enabled && settings.edge.showHandle && panel == Panel.HOME) com.crimson.launcher.ui.edge.EdgeHandle(
                        settings.edge.side, { open(Panel.EDGE) },
                        Modifier.align(if (settings.edge.side == com.crimson.launcher.domain.EdgeSide.RIGHT) Alignment.CenterEnd else Alignment.CenterStart),
                    )
                }

                val reduced = settings.reducedMotion || !power.animations
                fun enter(from: SwipeDirection): EnterTransition = if (reduced) fadeIn(tween(110)) else when (from) {
                    SwipeDirection.UP -> slideInVertically(tween(260)) { it } + fadeIn(tween(180))
                    SwipeDirection.DOWN -> slideInVertically(tween(220)) { -it / 3 } + fadeIn(tween(180))
                    SwipeDirection.LEFT -> slideInHorizontally(tween(240)) { it } + fadeIn(tween(180))
                    SwipeDirection.RIGHT -> slideInHorizontally(tween(240)) { -it } + fadeIn(tween(180))
                }
                fun exit(to: SwipeDirection): ExitTransition = if (reduced) fadeOut(tween(90)) else when (to) {
                    SwipeDirection.UP -> slideOutVertically(tween(200)) { it } + fadeOut(tween(160))
                    SwipeDirection.DOWN -> slideOutVertically(tween(180)) { -it / 3 } + fadeOut(tween(150))
                    SwipeDirection.LEFT -> slideOutHorizontally(tween(200)) { it } + fadeOut(tween(160))
                    SwipeDirection.RIGHT -> slideOutHorizontally(tween(200)) { -it } + fadeOut(tween(160))
                }

                AnimatedVisibility(panel == Panel.DRAWER, enter = enter(SwipeDirection.UP), exit = exit(SwipeDirection.UP)) {
                    val recents = remember(settings.recents, appsByKey) { settings.recents.mapNotNull { appsByKey[it] } }
                    val frequent by vm.frequentApps.collectAsStateWithLifecycle()
                    val privateApps by vm.privateApps.collectAsStateWithLifecycle()
                    val privateUnlocked by vm.privateUnlocked.collectAsStateWithLifecycle()
                    val drawerVisibility by vm.visibility.collectAsStateWithLifecycle()
                    val now0 = remember { System.currentTimeMillis() }
                    LaunchedEffect(Unit) { vm.refreshUsage() }
                    val activity = context as? android.app.Activity
                    com.crimson.launcher.ui.drawer.DrawerScreen(
                        data = com.crimson.launcher.ui.drawer.DrawerData(
                            apps = apps, recents = recents, frequent = frequent,
                            newlyInstalled = remember(apps) { com.crimson.launcher.domain.DrawerModel.recentlyInstalled(apps, now0) },
                            privateApps = privateApps, privateUnlocked = privateUnlocked,
                            visibility = drawerVisibility,
                        ),
                        settings = settings,
                        query = drawerQuery, onQuery = { drawerQuery = it },
                        categoryId = drawerCategory, onCategory = { drawerCategory = it },
                        focusSearch = drawerFocus,
                        a = com.crimson.launcher.ui.drawer.DrawerActions(
                            launch = { launch(it) },
                            longPress = { buzz(); menuKey = it.key },
                            runAsCommand = { q -> vm.suggest(q).firstOrNull()?.let { execute(it.action) } ?: vm.toast("NO COMMAND MATCHED") },
                            searchEverything = { q -> vm.searchQuery.value = q; drawerQuery = ""; panel = Panel.COMMAND },
                            close = { goHome() },
                            setLayout = { l -> vm.updateSettings { it.copy(drawer = it.drawer.copy(layout = l)) } },
                            assign = { k, id -> vm.assignCategory(k, id); buzz() },
                            rename = vm::renameCategory,
                            create = vm::createCategory,
                            delete = vm::deleteCategory,
                            move = vm::moveCategory,
                            restoreBuiltIns = { vm.restoreCategories() },
                            unlockPrivate = {
                                if (!settings.drawer.privateRequiresAuth || activity == null) vm.privateUnlocked.value = true
                                else com.crimson.launcher.launcher.PrivateAuth.authenticate(activity) { ok, msg -> if (ok) vm.privateUnlocked.value = true else msg?.let { vm.toast(it) } }
                            },
                            lockPrivate = { vm.lockPrivate() },
                            showHidden = { app -> vm.showHidden(app) },
                            showAllProfileHidden = { vm.showAllProfileHidden(); vm.toast("ALL PROFILE-HIDDEN APPS ARE VISIBLE") },
                        ),
                    )
                }
                AnimatedVisibility(panel == Panel.COMMAND, enter = enter(SwipeDirection.DOWN), exit = exit(SwipeDirection.DOWN)) {
                    val cmd = extraPanels.command
                    if (cmd != null) cmd(commandVoice, ::execute, { goHome() })
                    else CommandScreen(suggest = vm::suggest, appsVersion = apps, iconStyle = settings.iconStyle, onExecute = ::execute, onClose = { goHome() })
                }
                AnimatedVisibility(panel == Panel.DASHBOARD, enter = enter(SwipeDirection.LEFT), exit = exit(SwipeDirection.LEFT)) {
                    DashboardScreen(battery, memory, storage, network, powerSave, vm.device, batteryHistory, memoryHistory, onClose = { goHome() })
                }
                if (!ultra) AnimatedVisibility(panel == Panel.CONTROL || panel == Panel.NOTIFICATIONS, enter = enter(SwipeDirection.DOWN), exit = exit(SwipeDirection.DOWN)) {
                    val states by vm.controlStates.collectAsStateWithLifecycle()
                    val notifs by vm.notifications.collectAsStateWithLifecycle()
                    val notifFilter by vm.notifFilter.collectAsStateWithLifecycle()
                    val listenerOn by com.crimson.launcher.notifications.NotificationState.connected.collectAsStateWithLifecycle()
                    LaunchedEffect(states) {
                        val v = vm.ccOpenLatencyMs.value
                        if (states != null && v < 0) vm.ccOpenLatencyMs.value = android.os.SystemClock.uptimeMillis() + v
                    }
                    var notifPrefs by remember { mutableStateOf(false) }
                    val byPkg = remember(allByKey) { allByKey.values.filter { !it.isWork }.associateBy { it.packageName } }
                    val notifActions = com.crimson.launcher.ui.control.NotificationActions(
                        enable = { vm.updateSettings { it.copy(notifications = it.notifications.copy(dashboard = true)) } },
                        grantAccess = { SystemActions.notificationAccessSettings(context) },
                        open = { n -> if (!com.crimson.launcher.notifications.NotificationState.open(n)) vm.toast("THE APP DID NOT PROVIDE AN ACTION") },
                        dismiss = { n -> com.crimson.launcher.notifications.NotificationState.dismiss(n.key) },
                        clearAll = { list -> com.crimson.launcher.notifications.NotificationState.clearAll(list.filter { it.clearable }.map { it.key }) },
                        action = { act, reply -> if (!com.crimson.launcher.notifications.NotificationState.runAction(context, act, reply)) vm.toast("THAT ACTION IS NO LONGER AVAILABLE") else if (reply != null) vm.toast("REPLY SENT") },
                        setRule = { pkg, cat -> vm.updateSettings { s -> s.copy(notifications = s.notifications.copy(rules = if (cat == null) s.notifications.rules - pkg else s.notifications.rules + (pkg to cat))) } },
                        settings = { notifPrefs = true },
                    )
                    val dashboard: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
                        with(com.crimson.launcher.ui.control.NotificationDashboardScope) {
                            Dashboard(notifs, settings.notifications, listenerOn, byPkg, settings.iconStyle, notifActions, initialFilter = notifFilter)
                        }
                    }
                    com.crimson.launcher.ui.control.ControlCentreScreen(
                        settings = if (panel == Panel.NOTIFICATIONS) settings.copy(controlCentre = settings.controlCentre.copy(collapsed = settings.controlCentre.collapsed + "controls" + "sliders" + "media", showNotifications = true)) else settings,
                        states = states, now = now, batteryPercent = battery?.percent, charging = battery?.charging == true,
                        media = media, glyphAvailable = com.crimson.launcher.glyph.GlyphSupport.available(context) && power.glyph,
                        a = com.crimson.launcher.ui.control.ControlCentreActions(
                            refresh = vm::refreshControls,
                            tap = { id ->
                                buzz()
                                when (id) {
                                    com.crimson.launcher.domain.ControlId.CAMERA -> { if (!SystemActions.camera(context)) vm.toast("NO CAMERA APP FOUND") }
                                    com.crimson.launcher.domain.ControlId.CALCULATOR -> { if (!SystemActions.calculator(context)) vm.toast("NO CALCULATOR FOUND") }
                                    com.crimson.launcher.domain.ControlId.ASSISTANT -> vm.launchAssistant()
                                    com.crimson.launcher.domain.ControlId.GLYPH -> { parentPanel = null; panel = Panel.GLYPH }
                                    else -> vm.controlTap(id)
                                }
                            },
                            longPress = { id -> vm.controls.open(vm.controls.intentFor(id)) },
                            setBrightness = vm::setBrightness, setVolume = vm::setVolume,
                            grantWriteSettings = { vm.controls.open(vm.controls.writeSettingsIntent()) },
                            update = { t -> vm.updateSettings { it.copy(controlCentre = t(it.controlCentre)) } },
                            media = com.crimson.launcher.ui.control.MediaActions(
                                play = { com.crimson.launcher.notifications.NotificationState.play() }, pause = { com.crimson.launcher.notifications.NotificationState.pause() }, next = { com.crimson.launcher.notifications.NotificationState.next() }, prev = { com.crimson.launcher.notifications.NotificationState.previous() },
                                outputs = { vm.controls.open(vm.controls.intentFor(com.crimson.launcher.domain.ControlId.MEDIA_OUTPUT)) },
                            ),
                            close = { goHome() },
                        ),
                        notifications = dashboard,
                    )
                    if (notifPrefs) com.crimson.launcher.ui.control.NotificationPrefsSheet(settings.notifications, { t -> vm.updateSettings { it.copy(notifications = t(it.notifications)) } }) { notifPrefs = false }
                }
                AnimatedVisibility(panel == Panel.CUSTOMIZE, enter = enter(SwipeDirection.UP), exit = exit(SwipeDirection.UP)) {
                    val wpResult by vm.wallpaperResult.collectAsStateWithLifecycle()
                    val ccStates by vm.controlStates.collectAsStateWithLifecycle()
                    LaunchedEffect(Unit) { vm.refreshControls() }
                    fun sub(name: String) { parentPanel = Panel.CUSTOMIZE; panel = Panel.valueOf(name) }
                    com.crimson.launcher.ui.customize.CustomizeScreen(
                        settings, allApps, isDefaultHome, wpResult,
                        homePreview = { draft ->
                            CrimsonTheme(draft, global = false) {
                                CompositionLocalProvider(LocalIconLook provides iconLook.copy(settings = draft.icons)) {
                                    com.crimson.launcher.ui.customize.ScaledScreen(description = "Home preview") {
                                        val cc = LocalCrimson.current
                                        Box(Modifier.fillMaxSize().background(cc.background)) {
                                            val hp = draft.photos.homePhoto
                                            if (draft.wallpaper == WallpaperMode.PHOTO && hp != null) com.crimson.launcher.photos.PhotoBackground(hp, draft.photos.homeTransform, draft.photos.dim, 0, photoAnalysis, !draft.look.dark)
                                            HomeScreen(
                                                settings = draft, appsByKey = allByKey, now = now, battery = battery, network = network,
                                                memory = memory, storage = storage, powerSave = powerSave, isDefaultHome = true,
                                                clock = clock, hudAnimate = false, powerLabel = power.mode.title,
                                                actions = HomeActions({}, {}, {}, {}, {}, {}, null, {}, {}, {}, {}, { null }),
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        controlPreview = { draft ->
                            CrimsonTheme(draft, global = false) {
                                com.crimson.launcher.ui.customize.ScaledScreen(description = "Control Centre preview") {
                                    com.crimson.launcher.ui.control.ControlCentreScreen(
                                        draft, ccStates, now, battery?.percent, battery?.charging == true, media, false,
                                        com.crimson.launcher.ui.control.ControlCentreActions({}, {}, {}, {}, {}, {}, {}, com.crimson.launcher.ui.control.MediaActions({}, {}, {}, {}, {}), {}),
                                    ) { }
                                }
                            }
                        },
                        a = com.crimson.launcher.ui.customize.CustomizeActions(
                            update = vm::updateSettings,
                            openPanel = ::sub,
                            setDefaultHome = { SystemActions.homeSettings(context) },
                            applyWallpaper = { id, t, home, lock -> vm.applyWallpaper(id, t, home, lock) },
                            openThemePhotos = { sub("THEME") },
                            toast = vm::toast,
                            close = { if (parentPanel != null) { panel = parentPanel!!; parentPanel = null } else goHome() },
                        ),
                    )
                }
                AnimatedVisibility(panel == Panel.LOCK_STUDIO, enter = enter(SwipeDirection.UP), exit = exit(SwipeDirection.UP)) {
                    val wpResult by vm.wallpaperResult.collectAsStateWithLifecycle()
                    com.crimson.launcher.ui.lock.LockStudioScreen(
                        settings, now, battery?.percent, battery?.charging == true, counts.values.sum(), media?.title, wpResult,
                        com.crimson.launcher.ui.lock.LockStudioActions(
                            update = { t -> vm.updateSettings { it.copy(lock = t(it.lock)) } },
                            applyWallpaper = { id, t, home, lock -> vm.applyWallpaper(id, t, home, lock) },
                            openCompanion = {
                                vm.updateSettings { it.copy(lock = it.lock.copy(companion = true)) }
                                runCatching { context.startActivity(android.content.Intent(context, com.crimson.launcher.lock.CompanionClockActivity::class.java).putExtra("preview", true)) }
                            },
                            addTile = if (android.os.Build.VERSION.SDK_INT >= 33) ({ com.crimson.launcher.power.TileRequests.requestCompanionTile(context) { msg -> vm.toast(msg) } }) else null,
                            openSystem = { i -> if (!SystemActions.open(context, i)) vm.toast("THAT SYSTEM SCREEN IS NOT AVAILABLE") },
                            close = { if (parentPanel != null) { panel = parentPanel!!; parentPanel = null } else goHome() },
                        ),
                    )
                }
                AnimatedVisibility(panel == Panel.CHARGE, enter = enter(SwipeDirection.UP), exit = exit(SwipeDirection.UP)) {
                    com.crimson.launcher.ui.charge.ChargeScreen(
                        settings, battery, batteryHistory, now, powerSave = powerSave || !power.decorative,
                        glyphAvailable = com.crimson.launcher.glyph.GlyphSupport.available(context) && power.glyph,
                        a = com.crimson.launcher.ui.charge.ChargeActions(
                            update = { t -> vm.updateSettings { it.copy(charge = t(it.charge)) } },
                            openScreenSaverSettings = { if (!SystemActions.open(context, android.content.Intent(android.provider.Settings.ACTION_DREAM_SETTINGS))) vm.toast("SCREEN SAVER SETTINGS NOT AVAILABLE") },
                            close = { if (parentPanel != null) { panel = parentPanel!!; parentPanel = null } else goHome() },
                        ),
                    )
                }
                if (!ultra) AnimatedVisibility(panel == Panel.EDGE, enter = enter(if (settings.edge.side == com.crimson.launcher.domain.EdgeSide.RIGHT) SwipeDirection.LEFT else SwipeDirection.RIGHT), exit = exit(if (settings.edge.side == com.crimson.launcher.domain.EdgeSide.RIGHT) SwipeDirection.LEFT else SwipeDirection.RIGHT)) {
                    val contacts by androidx.compose.runtime.produceState(emptyList<com.crimson.launcher.ui.edge.EdgeContact>(), settings.edge.showContacts) {
                        value = if (settings.edge.showContacts) vm.starredContacts() else emptyList()
                    }
                    val edgeApps = remember(settings.favorites, settings.dock, allByKey) { (settings.dock.orEmpty() + settings.favorites).mapNotNull { allByKey[it] }.distinct() }
                    val hasContacts = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    com.crimson.launcher.ui.edge.EdgeScreen(settings, edgeApps, contacts, torchOn, com.crimson.launcher.ui.edge.EdgeActions(
                        launch = { launch(it) },
                        call = { p -> SystemActions.open(context, android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + p.number))) },
                        allowContacts = if (hasContacts || com.crimson.launcher.launcher.Edition.lite) null else ({ parentPanel = null; panel = Panel.SEARCH_SETTINGS }),
                        torch = { vm.toggleTorch() },
                        calculator = { if (!SystemActions.calculator(context)) vm.toast("NO CALCULATOR FOUND") },
                        camera = { if (!SystemActions.camera(context)) vm.toast("NO CAMERA APP FOUND") },
                        search = { panel = Panel.COMMAND },
                        controlCentre = { panel = Panel.CONTROL },
                        command = { q -> vm.suggest(q).firstOrNull()?.let { execute(it.action) } ?: vm.toast("NO COMMAND MATCHED") },
                        power = { m -> vm.setPowerMode(m) },
                        close = { goHome() },
                    ))
                }
                AnimatedVisibility(panel == Panel.FAVOURITES, enter = enter(SwipeDirection.RIGHT), exit = exit(SwipeDirection.RIGHT)) {
                    val favs = remember(settings.favorites, allByKey) { settings.favorites.mapNotNull { allByKey[it] } }
                    FavouritesScreen(
                        favourites = favs, iconStyle = settings.iconStyle,
                        onLaunch = { launch(it) }, onMove = { a, d -> vm.movePin(a.key, d) }, onUnpin = { vm.togglePin(it.key) },
                        onClose = { goHome() },
                    )
                }
                extraPanels.widgets?.let { w -> AnimatedVisibility(panel == Panel.WIDGETS, enter = enter(SwipeDirection.LEFT), exit = exit(SwipeDirection.LEFT)) { w { goHome() } } }
                extraPanels.lab?.let { w -> AnimatedVisibility(panel == Panel.LAB, enter = enter(SwipeDirection.UP), exit = exit(SwipeDirection.UP)) { w { if (parentPanel != null) { panel = parentPanel!!; parentPanel = null } else goHome() } } }
                extraPanels.theme?.let { w -> AnimatedVisibility(panel == Panel.THEME, enter = enter(SwipeDirection.UP), exit = exit(SwipeDirection.UP)) { w { parentPanel = null; panel = Panel.SETTINGS } } }
                extraPanels.searchSettings?.let { w -> AnimatedVisibility(panel == Panel.SEARCH_SETTINGS, enter = enter(SwipeDirection.UP), exit = exit(SwipeDirection.UP)) { w { parentPanel = null; panel = Panel.SETTINGS } } }
                extraPanels.backup?.let { w -> AnimatedVisibility(panel == Panel.BACKUP, enter = enter(SwipeDirection.UP), exit = exit(SwipeDirection.UP)) { w { parentPanel = null; panel = Panel.SETTINGS } } }
                extraPanels.glyph?.let { w -> AnimatedVisibility(panel == Panel.GLYPH, enter = enter(SwipeDirection.UP), exit = exit(SwipeDirection.UP)) { w { parentPanel = null; panel = Panel.SETTINGS } } }
                extraPanels.profiles?.let { w -> AnimatedVisibility(panel == Panel.PROFILES, enter = enter(SwipeDirection.UP), exit = exit(SwipeDirection.UP)) { w { parentPanel = null; panel = Panel.SETTINGS } } }

                AnimatedVisibility(panel == Panel.SETTINGS, enter = enter(SwipeDirection.UP), exit = exit(SwipeDirection.UP)) {
                    fun sub(p: Panel, available: Boolean) { if (available) { parentPanel = Panel.SETTINGS; panel = p } else vm.toast("NOT AVAILABLE IN THIS BUILD") }
                    val data = SettingsData(
                        dockApps = settings.dock.orEmpty().mapNotNull { allByKey[it] },
                        suggestedDock = vm.dockSuggestions(settings).mapNotNull { allByKey[it] },
                        allApps = allApps,
                        essentialApps = settings.power.essentialApps.orEmpty().mapNotNull { allByKey[it] },
                        hiddenApps = allApps.filter { settings.appOverrides[it.key]?.hidden == true },
                        visibility = vm.visibility.collectAsStateWithLifecycle().value,
                        iconPacks = remember { vm.iconPacks.installed() },
                        assistants = remember(resumed) { Assistants.installed(context) },
                        notificationAccess = notifGranted,
                        power = power,
                    )
                    SettingsScreen(
                        settings = settings, data = data, powerSave = powerSave,
                        actions = SettingsActions(
                            update = vm::updateSettings,
                            moveDock = vm::moveDock,
                            removeDock = vm::toggleDock,
                            resetDock = { vm.resetDock() },
                            addDock = vm::toggleDock,
                            openHomeSettings = { SystemActions.homeSettings(context) },
                            setPowerMode = vm::setPowerMode,
                            toggleEssential = vm::toggleEssential,
                            resetEssentials = { vm.resetEssentials() },
                            openBatterySaver = { SystemActions.batterySaverSettings(context) },
                            openNotificationAccess = { if (com.crimson.launcher.launcher.Edition.lite) vm.toast("NOTIFICATION FEATURES ARE PART OF CRIMSON AI FULL") else SystemActions.notificationAccessSettings(context) },
                            unhide = { k -> vm.setOverride(k) { it.copy(hidden = false) } },
                            openPerformanceLab = { sub(Panel.LAB, extraPanels.lab != null) },
                            openThemeStudio = { sub(Panel.THEME, extraPanels.theme != null) },
                            openPanel = { name -> parentPanel = Panel.SETTINGS; panel = Panel.valueOf(name) },
                            openCustomize = { parentPanel = Panel.SETTINGS; panel = Panel.CUSTOMIZE },
                            openSearchSettings = { sub(Panel.SEARCH_SETTINGS, extraPanels.searchSettings != null) },
                            openBackup = { sub(Panel.BACKUP, extraPanels.backup != null) },
                            openGlyph = { sub(Panel.GLYPH, extraPanels.glyph != null) },
                            openProfiles = { sub(Panel.PROFILES, extraPanels.profiles != null) },
                        ),
                        onClose = { goHome() },
                    )
                }

                // Subtle CRT scanline texture over everything (own cached layer, no input).
                if (settings.scanlines && power.decorative && !ultra) Spacer(Modifier.fillMaxSize().scanlines(c.accent, alpha = 0.03f))

                AnimatedVisibility(customizeOpen, enter = fadeIn(), exit = fadeOut()) {
                    CustomizeSheet(settings, vm::updateSettings, onAllSettings = { customizeOpen = false; panel = Panel.SETTINGS }, onDismiss = { customizeOpen = false },
                        onCustomize = { customizeOpen = false; panel = Panel.CUSTOMIZE })
                }
                val folder = folderId?.let { id -> settings.folders.firstOrNull { it.id == id } }
                if (folder != null && menuApp == null) {
                    FolderSheet(
                        folder = folder, apps = folder.apps.mapNotNull { allByKey[it] }, style = settings.iconStyle,
                        onLaunch = { folderId = null; launch(it) },
                        onLongPress = { buzz(); menuKey = it.key },
                        onRename = { vm.renameFolder(folder.id, it) },
                        onDissolve = { vm.dissolveFolder(folder.id); folderId = null },
                        onDismiss = { folderId = null },
                    )
                }
                if (menuApp != null) {
                    val pinIndex = settings.favorites.indexOf(menuApp.key)
                    val inFolder = settings.folders.firstOrNull { menuApp.key in it.apps }
                    AppActionSheet(
                        app = menuApp, style = settings.iconStyle,
                        state = AppMenuState(
                            pinned = pinIndex >= 0, inDock = menuApp.key in settings.dock.orEmpty(), pinIndex = pinIndex, pinCount = settings.favorites.size,
                            folders = settings.folders, inFolder = inFolder, alias = settings.appOverrides[menuApp.key]?.alias, iconPack = settings.icons.iconPack,
                        ),
                        a = AppMenuActions(
                            open = { menuKey = null; folderId = null; launch(menuApp) },
                            togglePin = { vm.togglePin(menuApp.key); menuKey = null },
                            movePin = { d -> vm.movePin(menuApp.key, d) },
                            toggleDock = { vm.toggleDock(menuApp.key); menuKey = null },
                            appInfo = { menuKey = null; vm.openAppInfo(menuApp) },
                            loadShortcuts = { vm.shortcutsFor(menuApp) },
                            startShortcut = { sc -> menuKey = null; vm.startShortcut(sc) },
                            shortcutsAvailable = vm.canReadShortcuts(),
                            rename = { alias -> vm.setOverride(menuApp.key) { it.copy(alias = alias) } },
                            hide = { vm.setOverride(menuApp.key) { it.copy(hidden = true) }; menuKey = null; vm.toast("HIDDEN · RESTORE IN CFG › ICONS") },
                            addToFolder = { id, name -> vm.addToFolder(menuApp.key, id, name); menuKey = null },
                            removeFromFolder = { inFolder?.let { vm.removeFromFolder(menuApp.key, it.id) }; menuKey = null },
                            packIcons = { settings.icons.iconPack?.let { vm.iconPacks.drawableNames(it) }.orEmpty() },
                            setPackIcon = { n -> vm.setOverride(menuApp.key) { it.copy(packIcon = n) }; menuKey = null },
                            categories = com.crimson.launcher.domain.DrawerModel.order(settings.drawer).sortedBy { if (it.startsWith(com.crimson.launcher.domain.DrawerModel.CUSTOM_PREFIX)) 0 else 1 }.map { it to com.crimson.launcher.domain.DrawerModel.title(it, settings.drawer) },
                            currentCategory = com.crimson.launcher.domain.DrawerModel.categoryOf(menuApp, settings.drawer),
                            categoryOverridden = menuApp.key in settings.drawer.overrides,
                            assignCategory = { id -> vm.assignCategory(menuApp.key, id); menuKey = null },
                            isPrivate = menuApp.key in settings.drawer.privateApps,
                            togglePrivate = { vm.togglePrivate(menuApp.key); menuKey = null; vm.toast(if (menuApp.key in settings.drawer.privateApps) "REMOVED FROM PRIVATE FOLDER" else "MOVED TO PRIVATE FOLDER") },
                            dismiss = { menuKey = null },
                        ),
                    )
                }

                pendingConfirm?.let { pc ->
                    com.crimson.launcher.ui.components.ConfirmSheet(pc.title, pc.detail,
                        onConfirm = { vm.confirm.value = null; pc.run() },
                        onCancel = { vm.confirm.value = null; vm.toast("CANCELLED") })
                }

                toast?.let { msg ->
                    Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(top = 60.dp, start = 24.dp, end = 24.dp), contentAlignment = Alignment.TopCenter) {
                        CText(
                            msg,
                            Modifier.neonPlate(c.accent, c.surface, remember { ChamferShape(8.dp) }, glow = 1f).padding(horizontal = 16.dp, vertical = 10.dp),
                            size = 13.sp, family = CrimsonFonts.orbitron, weight = FontWeight.SemiBold, spacing = 1.5.sp, maxLines = 3,
                        )
                    }
                }
            }
        }
    }
    }
}

/** Panels contributed by later modules (search, widgets, lab…). Null = not built in. */
class ExtraPanels(
    val command: (@Composable (voice: Boolean, execute: (CommandAction) -> Unit, close: () -> Unit) -> Unit)? = null,
    val widgets: (@Composable (close: () -> Unit) -> Unit)? = null,
    val lab: (@Composable (close: () -> Unit) -> Unit)? = null,
    val theme: (@Composable (close: () -> Unit) -> Unit)? = null,
    val searchSettings: (@Composable (close: () -> Unit) -> Unit)? = null,
    val backup: (@Composable (close: () -> Unit) -> Unit)? = null,
    val glyph: (@Composable (close: () -> Unit) -> Unit)? = null,
    val profiles: (@Composable (close: () -> Unit) -> Unit)? = null,
)
