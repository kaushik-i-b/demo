package com.crimson.launcher.launcher

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.crimson.launcher.commands.CommandAction
import com.crimson.launcher.commands.CommandContext
import com.crimson.launcher.commands.CommandEngine
import com.crimson.launcher.commands.CommandSuggestion
import com.crimson.launcher.commands.CompositeCommandEngine
import com.crimson.launcher.commands.LocalCommandEngine
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.AppOverride
import com.crimson.launcher.domain.BatteryInfo
import com.crimson.launcher.domain.FOLDER_PREFIX
import com.crimson.launcher.domain.Folder
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.MAX_DOCK
import com.crimson.launcher.domain.MAX_RECENTS
import com.crimson.launcher.domain.MemoryInfo
import com.crimson.launcher.domain.NetworkInfo
import com.crimson.launcher.domain.PowerMode
import com.crimson.launcher.domain.PowerRules
import com.crimson.launcher.domain.PowerState
import com.crimson.launcher.domain.ShortcutEntry
import com.crimson.launcher.domain.StorageInfo
import com.crimson.launcher.domain.move
import com.crimson.launcher.intelligence.Assistants
import com.crimson.launcher.intelligence.UiDirective
import com.crimson.launcher.notifications.NotificationState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val container = application as CrimsonApp
    private val appRepo = container.appRepository
    private val settingsRepo = container.settingsRepository
    private val telemetry = container.telemetryRepository
    val iconCache = container.iconCache
    val iconPacks = container.iconPacks
    val flashlight = container.flashlight

    val settings: StateFlow<LauncherSettings> =
        settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, LauncherSettings())

    /** Every launchable app with user aliases applied (hidden apps included). */
    val allApps: StateFlow<List<AppEntry>> = combine(appRepo.apps, settings.map { it.appOverrides }.distinctUntilChanged()) { apps, ov ->
        if (ov.isEmpty()) apps else apps.map { a -> ov[a.key]?.alias?.takeIf { it.isNotBlank() }?.let { a.copy(label = it) } ?: a }.sortedBy { it.label.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** What the drawer/search show: minus hidden apps and profile-hidden categories. */
    /** Crimson private folder: unlocked for the current visit only (re-locks when Crimson stops). */
    val privateUnlocked = MutableStateFlow(false)
    fun lockPrivate() { privateUnlocked.value = false }

    val apps: StateFlow<List<AppEntry>> = combine(allApps, settings, privateUnlocked) { apps, s, unlocked ->
        apps.filter { a -> com.crimson.launcher.domain.Visibility.reasonOf(a, s) == null }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Which installed apps are not shown, and why (drawer banner, search hints, CFG › System). */
    val visibility: StateFlow<com.crimson.launcher.domain.Visibility.Report?> = combine(allApps, settings) { apps, s ->
        com.crimson.launcher.domain.Visibility.report(apps, s)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun showHidden(app: AppEntry) {
        when (com.crimson.launcher.domain.Visibility.reasonOf(app, settings.value)) {
            com.crimson.launcher.domain.Visibility.Reason.HIDDEN_BY_YOU -> setOverride(app.key) { it.copy(hidden = false) }
            com.crimson.launcher.domain.Visibility.Reason.PROFILE -> updateSettings { s -> s.copy(profiles = s.profiles.copy(hiddenCategories = s.profiles.hiddenCategories.filter { it.canonical != app.category.canonical })) }
            com.crimson.launcher.domain.Visibility.Reason.PRIVATE -> togglePrivate(app.key)
            null -> Unit
        }
        toast("${app.label.uppercase()} IS VISIBLE AGAIN")
    }

    fun showAllProfileHidden() = updateSettings { s -> s.copy(profiles = s.profiles.copy(hiddenCategories = emptyList())) }

    /** Apps in the private folder; only exposed to the UI while unlocked. */
    val privateApps: StateFlow<List<AppEntry>> = combine(allApps, settings, privateUnlocked) { apps, s, unlocked ->
        if (!unlocked) emptyList() else s.drawer.privateApps.mapNotNull { k -> apps.firstOrNull { it.key == k } }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // ---------- Drawer categories ----------
    private fun ud(t: (com.crimson.launcher.domain.DrawerSettings) -> com.crimson.launcher.domain.DrawerSettings) = updateSettings { it.copy(drawer = t(it.drawer)) }
    fun assignCategory(appKey: String, id: String?) = ud { com.crimson.launcher.domain.DrawerModel.assign(it, appKey, id) }
    fun renameCategory(id: String, name: String) = ud { com.crimson.launcher.domain.DrawerModel.rename(it, id, name) }
    fun createCategory(name: String) = ud { com.crimson.launcher.domain.DrawerModel.create(it, name, UUID.randomUUID().toString().take(6)) }
    fun deleteCategory(id: String) = ud { com.crimson.launcher.domain.DrawerModel.delete(it, id) }
    fun moveCategory(id: String, delta: Int) = ud { com.crimson.launcher.domain.DrawerModel.move(it, id, delta) }
    fun restoreCategories() = ud { com.crimson.launcher.domain.DrawerModel.restoreBuiltIns(it) }
    fun togglePrivate(key: String) = ud { d -> d.copy(privateApps = if (key in d.privateApps) d.privateApps - key else d.privateApps + key) }

    /** Android usage stats (only when the user granted Usage access and enabled it). */
    private val usageRanks = MutableStateFlow<Map<String, Long>>(emptyMap())
    fun refreshUsage() {
        if (!settings.value.drawer.useUsageAccess) return
        viewModelScope.launch(Dispatchers.IO) { usageRanks.value = UsageAccess.foregroundTimes(getApplication(), days = 14) }
    }

    val frequentApps: StateFlow<List<AppEntry>> = combine(apps, settings, usageRanks) { list, s, usage ->
        val byKey = list.associateBy { it.key }
        if (s.drawer.useUsageAccess && usage.isNotEmpty()) {
            list.filter { (usage[it.packageName] ?: 0L) > 60_000L && !it.isWork }.sortedByDescending { usage[it.packageName] }.take(8)
        } else s.launchCounts.entries.sortedByDescending { it.value }.mapNotNull { byKey[it.key] }.take(8)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val visible = SharingStarted.WhileSubscribed(5_000)

    private val _batteryHistory = MutableStateFlow(FloatArray(0))
    val batteryHistory = _batteryHistory.asStateFlow()
    private val _memoryHistory = MutableStateFlow(FloatArray(0))
    val memoryHistory = _memoryHistory.asStateFlow()

    // Telemetry is collected only while the UI is visible (WhileSubscribed) — nothing runs in standby.
    val battery: StateFlow<BatteryInfo?> = telemetry.battery()
        .onEach { b ->
            _batteryHistory.value = (_batteryHistory.value + b.percent / 100f).takeLast(48).toFloatArray()
            evaluateAutoPower(b)
            evaluateProfileRules(b)
        }
        .stateIn(viewModelScope, visible, null)
    val network: StateFlow<NetworkInfo> = telemetry.network().stateIn(viewModelScope, visible, NetworkInfo.Offline)
    val powerSave: StateFlow<Boolean> = telemetry.powerSaveMode().stateIn(viewModelScope, visible, false)
    val thermal: StateFlow<Int> = telemetry.thermalStatus().stateIn(viewModelScope, visible, 0)

    /** The single power policy every module respects. */
    val power: StateFlow<PowerState> = combine(settings, powerSave, thermal, battery) { s, saver, th, b ->
        PowerRules.effective(s, saver, th, b?.charging == true)
    }.distinctUntilChanged().stateIn(viewModelScope, visible, PowerState.Default)

    val memory: StateFlow<MemoryInfo?> = power.map { it.sampleMs }.distinctUntilChanged()
        .flatMapLatest { period -> if (period <= 0L) flowOf(null) else telemetry.memory(period) }
        .onEach { m -> if (m != null) _memoryHistory.value = (_memoryHistory.value + m.usedFraction).takeLast(48).toFloatArray() }
        .stateIn(viewModelScope, visible, null)
    val storage: StateFlow<StorageInfo?> = power.map { it.ultra }.distinctUntilChanged()
        .flatMapLatest { ultra -> if (ultra) flowOf(null) else telemetry.storage() }
        .stateIn(viewModelScope, visible, null)
    val device = telemetry.device()
    fun thermalHeadroom(): Float? = telemetry.thermalHeadroom(10)

    val notificationCounts = NotificationState.counts
    val media = NotificationState.media
    val torchOn = flashlight.on

    private val engine: CommandEngine = CompositeCommandEngine(listOf(LocalCommandEngine()))

    // ---------- Universal search ----------
    private val searchEngineLazy = lazy { com.crimson.launcher.search.SearchEngine(application, appRepo, container.searchDb, engine, apps, settings) }
    val searchEngine by searchEngineLazy
    val searchQuery = MutableStateFlow("")
    val searchState: StateFlow<com.crimson.launcher.search.SearchState> by lazy {
        searchEngine.results(searchQuery).stateIn(viewModelScope, visible, com.crimson.launcher.search.SearchState())
    }
    val documentIndexer get() = container.documentIndexer
    fun indexDocumentsNow() {
        val s = settings.value
        if (power.value.ultra) { toast("INDEXING IS OFF IN ULTRA"); return }
        if (s.search.documentTrees.isEmpty()) { toast("ADD A FOLDER FIRST"); return }
        container.documentIndexer.indexNow(s.search.documentTrees) { searchEngine.invalidate() }
    }

    // ---------- Widgets ----------
    val widgetHost get() = container.widgetHost

    private val _homeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val homeEvents: SharedFlow<Unit> = _homeEvents.asSharedFlow()
    private val _assistEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val assistEvents: SharedFlow<Unit> = _assistEvents.asSharedFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    // ---------- v2.1 Control Centre & notification dashboard ----------
    val controls = com.crimson.launcher.control.SystemControls(application)
    val controlStates = MutableStateFlow<com.crimson.launcher.control.ControlStates?>(null)
    /** Wall-clock ms from "open" request to the first state read, for the Performance Lab. */
    val ccOpenLatencyMs = MutableStateFlow(-1L)
    val notifications = NotificationState.items
    /** Category requested by a command ("show work notifications"); consumed by the dashboard. */
    val notifFilter = MutableStateFlow<com.crimson.launcher.domain.NotifCategory?>(null)

    fun refreshControls() {
        controlStates.value = controls.read(torchOn.value, settings.value.power.mode == PowerMode.ULTRA)
    }

    /** Re-reads after an action at two points: Android applies some settings asynchronously. */
    private fun rereadSoon() = viewModelScope.launch {
        refreshControls(); kotlinx.coroutines.delay(350); refreshControls(); kotlinx.coroutines.delay(900); refreshControls()
    }

    fun controlTap(id: com.crimson.launcher.domain.ControlId): Boolean {
        val st = controlStates.value
        val handled = when (id) {
            com.crimson.launcher.domain.ControlId.FLASHLIGHT -> { toggleTorch(); true }
            com.crimson.launcher.domain.ControlId.ULTRA -> { toggleUltra(); true }
            com.crimson.launcher.domain.ControlId.DND ->
                if (st?.dndAccess == true) controls.setDnd(st.on[id] != true) else { toast("ALLOW DO NOT DISTURB ACCESS FOR CRIMSON"); controls.open(controls.intentFor(id)); true }
            com.crimson.launcher.domain.ControlId.ROTATION ->
                if (st?.canWriteSettings == true) controls.setRotation(st.on[id] != true) else { toast("ALLOW 'MODIFY SYSTEM SETTINGS' FOR CRIMSON"); controls.open(controls.writeSettingsIntent()); true }
            else -> controls.open(controls.intentFor(id))
        }
        if (!handled) toast("ANDROID DID NOT ALLOW THAT CHANGE")
        rereadSoon()
        return handled
    }

    fun setBrightness(v: Int) { if (!controls.setBrightness(v)) { toast("ALLOW 'MODIFY SYSTEM SETTINGS' TO CONTROL BRIGHTNESS") }; rereadSoon() }
    fun setVolume(v: Int) { controls.setVolume(v); rereadSoon() }

    init {
        viewModelScope.launch {
            settings.collect { s -> NotificationState.configure(s.notifications.dashboard, s.notifications.rules) }
        }
        viewModelScope.launch {
            val s = settingsRepo.settings.first()
            if (s.dock == null || s.power.essentialApps == null) {
                val list = appRepo.apps.first { it.isNotEmpty() }
                val dock = SystemActions.suggestDock(getApplication(), list)
                val essentials = SystemActions.suggestEssentials(getApplication(), list)
                settingsRepo.update { cur ->
                    cur.copy(
                        dock = cur.dock ?: dock,
                        power = if (cur.power.essentialApps == null) cur.power.copy(essentialApps = essentials) else cur.power,
                    )
                }
            }
        }
        // Native widget placed after bind/configure.
        viewModelScope.launch {
            container.widgetHost.placed.collect { p ->
                if (p != null) {
                    container.widgetHost.placed.value = null
                    updateSettings { s -> addSlot(s, p.page, com.crimson.launcher.domain.WidgetSlot(id = "n-${p.appWidgetId}", appWidgetId = p.appWidgetId, provider = p.provider.flattenToString(), spanX = 4, spanY = 2)) }
                }
            }
        }
        // App changes invalidate search caches; document search keeps its charging-only job scheduled.
        viewModelScope.launch { appRepo.apps.collect { if (searchEngineLazy.isInitialized()) searchEngine.invalidate() } }
        viewModelScope.launch {
            settings.map { it.search.documents && it.search.documentTrees.isNotEmpty() }.distinctUntilChanged().collect { on ->
                com.crimson.launcher.search.DocumentIndexer.schedule(getApplication(), on)
            }
        }
        // Keep the icon cache in sync with the icon pack selection.
        viewModelScope.launch {
            settings.map { it.icons.iconPack to it.appOverrides.mapNotNull { (k, v) -> v.packIcon?.let { k to it } }.toMap() }
                .distinctUntilChanged()
                .collect { (pack, overrides) -> iconCache.iconPack = pack; iconCache.packOverrides = overrides }
        }
    }

    private fun addSlot(s: LauncherSettings, page: Int, slot: com.crimson.launcher.domain.WidgetSlot): LauncherSettings {
        val pages = s.widgetPages.toMutableList()
        while (pages.size <= page) pages += com.crimson.launcher.domain.WidgetPage()
        pages[page] = pages[page].copy(slots = pages[page].slots + slot)
        return s.copy(widgetPages = pages)
    }

    fun addCrimsonWidget(page: Int, type: com.crimson.launcher.domain.CrimsonWidget) {
        val (w, h) = com.crimson.launcher.ui.widgets.defaultSpan(type)
        updateSettings { addSlot(it, page, com.crimson.launcher.domain.WidgetSlot(id = "c-" + UUID.randomUUID().toString().take(6), crimson = type, spanX = w, spanY = h)) }
    }

    fun removeWidget(page: Int, slotId: String) = updateSettings { s ->
        val pages = s.widgetPages.toMutableList()
        val p = pages.getOrNull(page) ?: return@updateSettings s
        p.slots.firstOrNull { it.id == slotId }?.appWidgetId?.let { container.widgetHost.delete(it) }
        pages[page] = p.copy(slots = p.slots.filter { it.id != slotId })
        s.copy(widgetPages = pages)
    }

    fun resizeWidget(page: Int, slotId: String, dx: Int, dy: Int) = updateSettings { s ->
        s.copy(widgetPages = s.widgetPages.mapIndexed { i, p ->
            if (i != page) p else p.copy(slots = p.slots.map { if (it.id == slotId) it.copy(spanX = (it.spanX + dx).coerceIn(1, 4), spanY = (it.spanY + dy).coerceIn(1, 6)) else it })
        })
    }

    fun moveWidget(page: Int, slotId: String, toIndex: Int) = updateSettings { s ->
        s.copy(widgetPages = s.widgetPages.mapIndexed { i, p ->
            if (i != page) p else {
                val list = p.slots.toMutableList()
                val from = list.indexOfFirst { it.id == slotId }
                if (from < 0) p else { val item = list.removeAt(from); list.add(toIndex.coerceIn(0, list.size), item); p.copy(slots = list) }
            }
        })
    }

    val photoStore: com.crimson.launcher.photos.PhotoStore get() = container.photoStore.also { container.photoStoreReady = true }

    fun assignWidgetPhoto(slotId: String, photoId: String) = updateSettings { s ->
        s.copy(widgetPages = s.widgetPages.map { p -> p.copy(slots = p.slots.map { if (it.id == slotId) it.copy(photoId = photoId) else it }) })
    }

    fun setHomePhoto(id: String) = updateSettings { s ->
        s.copy(wallpaper = com.crimson.launcher.domain.WallpaperMode.PHOTO, photos = s.photos.copy(homePhoto = id, homeTransform = com.crimson.launcher.domain.PhotoTransform()))
    }

    fun applyBuiltInTheme(id: String) {
        val t = com.crimson.launcher.domain.BuiltInThemes.byId(id) ?: return
        updateSettings { t.apply(it) }
    }

    fun saveCustomTheme(name: String) = updateSettings { s ->
        val id = UUID.randomUUID().toString().take(8)
        val bundle = com.crimson.launcher.domain.ConfigCodec.bundleOf(s).copy(themeId = "custom:$id")
        s.copy(themeId = "custom:$id", customThemes = s.customThemes + com.crimson.launcher.domain.SavedTheme(id, name.trim().ifBlank { "MY THEME ${s.customThemes.size + 1}" }.uppercase().take(24), bundle))
    }

    fun duplicateCustomTheme(id: String) = updateSettings { s ->
        val t = s.customThemes.firstOrNull { it.id == id } ?: return@updateSettings s
        val nid = UUID.randomUUID().toString().take(8)
        s.copy(customThemes = s.customThemes + t.copy(id = nid, name = (t.name + " COPY").take(24), bundle = t.bundle.copy(themeId = "custom:$nid")))
    }

    fun deleteCustomTheme(id: String) = updateSettings { s -> s.copy(customThemes = s.customThemes.filter { it.id != id }) }
    fun applyCustomTheme(id: String) = updateSettings { s -> s.customThemes.firstOrNull { it.id == id }?.bundle?.applyTo(s) ?: s }

    /** Last wallpaper operation, shown in Lock Screen Studio / Wallpapers (not just a toast). */
    val wallpaperResult = MutableStateFlow<com.crimson.launcher.photos.WallpaperResult?>(null)

    fun applyWallpaper(id: String, t: com.crimson.launcher.domain.PhotoTransform, home: Boolean, lock: Boolean) = viewModelScope.launch {
        val target = if (home && lock) "BOTH" else if (lock) "LOCK" else "HOME"
        wallpaperResult.value = com.crimson.launcher.photos.WallpaperResult(false, "APPLYING…", target = target)
        val r = photoStore.applySystemWallpaper(id, t, home, lock).copy(target = target)
        wallpaperResult.value = r
        if (r.ok) updateSettings { s ->
            s.copy(photos = s.photos.copy(
                lockPhoto = if (lock) id else s.photos.lockPhoto, lockTransform = if (lock) t else s.photos.lockTransform,
                androidHomePhoto = if (home) id else s.photos.androidHomePhoto, androidHomeTransform = if (home) t else s.photos.androidHomeTransform,
            ))
        }
        toast(r.message)
    }

    fun setLockWallpaper(id: String) = applyWallpaper(id, settings.value.photos.lockTransform, home = false, lock = true)

    /** Starred contacts for Crimson Edge; read on demand, only with READ_CONTACTS already granted. */
    suspend fun starredContacts(): List<com.crimson.launcher.ui.edge.EdgeContact> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val ctx = getApplication<android.app.Application>()
        if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.READ_CONTACTS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return@withContext emptyList()
        runCatching {
            ctx.contentResolver.query(android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
                android.provider.ContactsContract.CommonDataKinds.Phone.STARRED + "=1", null,
                android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC")?.use { c ->
                val out = ArrayList<com.crimson.launcher.ui.edge.EdgeContact>()
                while (c.moveToNext() && out.size < 6) { val n = c.getString(0) ?: continue; val num = c.getString(1) ?: continue; if (out.none { it.name == n }) out += com.crimson.launcher.ui.edge.EdgeContact(n, num) }
                out
            } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun addWidgetPage() = updateSettings { it.copy(widgetPages = it.widgetPages + com.crimson.launcher.domain.WidgetPage()) }
    fun removeWidgetPage(i: Int) = updateSettings { s -> if (s.widgetPages.size <= 1 || s.widgetPages.getOrNull(i)?.slots?.isNotEmpty() == true) s else s.copy(widgetPages = s.widgetPages.filterIndexed { idx, _ -> idx != i }) }

    private fun evaluateAutoPower(b: BatteryInfo) {
        val s = settings.value
        PowerRules.autoTransition(s, b.percent, b.charging)?.let { next ->
            val entering = next.power.mode == PowerMode.ULTRA && s.power.mode != PowerMode.ULTRA
            updateSettings { cur -> PowerRules.autoTransition(cur, b.percent, b.charging) ?: cur }
            if (entering) toast("ULTRA SAVER ON · BATTERY ${b.percent}%")
            else if (s.power.mode == PowerMode.ULTRA && next.power.mode != PowerMode.ULTRA) toast("CHARGING · ${next.power.mode.title} RESTORED")
        }
    }

    /** Whether decorative animation is currently running (reported by the Activity). */
    val animating = MutableStateFlow(false)

    // ---------- Profiles ----------
    fun applyProfile(id: com.crimson.launcher.domain.ProfileId) {
        updateSettings { com.crimson.launcher.domain.Profiles.apply(it, id) }
        toast("PROFILE · ${id.title}")
    }
    fun clearProfile() = updateSettings { com.crimson.launcher.domain.Profiles.clear(it) }

    /** Local rules (night window / charging), evaluated only while Crimson is visible. */
    private fun evaluateProfileRules(b: BatteryInfo) {
        val s = settings.value
        val want = com.crimson.launcher.domain.Profiles.desired(s, java.time.LocalTime.now().hour, b.charging) ?: return
        if (want != s.profiles.active) applyProfile(want)
    }

    fun goHome() { _homeEvents.tryEmit(Unit) }
    fun requestAssist() { _assistEvents.tryEmit(Unit) }

    /** Navigation requests from modules (widgets, search) into the root panel state. */
    private val _panelEvents = MutableSharedFlow<String>(extraBufferCapacity = 2, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val panelEvents: SharedFlow<String> = _panelEvents.asSharedFlow()
    fun requestPanel(name: String) { _panelEvents.tryEmit(name) }
    fun requestSearch() = requestPanel("COMMAND")
    fun toast(msg: String) { _messages.tryEmit(msg) }

    fun suggest(input: String): List<CommandSuggestion> = engine.suggest(input, CommandContext(apps.value))

    fun launch(app: AppEntry) {
        if (appRepo.launch(app)) {
            updateSettings { s ->
                val counts = s.launchCounts.toMutableMap()
                counts[app.key] = (counts[app.key] ?: 0) + 1
                // Keep the table small: decay when anything grows large.
                val trimmed = if ((counts.values.maxOrNull() ?: 0) > 500) counts.mapValues { it.value / 2 }.filterValues { it > 0 } else counts
                s.copy(
                    recents = (listOf(app.key) + s.recents.filter { it != app.key }).take(MAX_RECENTS),
                    launchCounts = if (trimmed.size > 200) trimmed.entries.sortedByDescending { it.value }.take(200).associate { it.key to it.value } else trimmed,
                )
            }
        } else {
            toast("UNABLE TO OPEN ${app.label.uppercase()}")
            appRepo.refresh()
        }
    }

    fun openAppInfo(app: AppEntry) { if (!appRepo.openAppInfo(app)) toast("APP INFO UNAVAILABLE") }

    suspend fun shortcutsFor(app: AppEntry): List<ShortcutEntry> = withContext(Dispatchers.IO) { appRepo.shortcuts(app.packageName) }
    fun canReadShortcuts(): Boolean = appRepo.canReadShortcuts()
    fun startShortcut(s: ShortcutEntry) { if (!appRepo.startShortcut(s)) toast("SHORTCUT UNAVAILABLE") }

    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        viewModelScope.launch { settingsRepo.update(transform) }
    }

    // ---------- Power ----------
    fun setPowerMode(mode: PowerMode) = updateSettings { PowerRules.setMode(it, mode, battery.value?.percent) }
    fun toggleUltra() = updateSettings { PowerRules.toggleUltra(it, battery.value?.percent) }
    fun toggleTorch() { if (!flashlight.toggle()) toast("NO FLASHLIGHT AVAILABLE") }
    fun resetEssentials() = viewModelScope.launch {
        val e = SystemActions.suggestEssentials(getApplication(), allApps.value)
        settingsRepo.update { it.copy(power = it.power.copy(essentialApps = e)) }
    }
    fun toggleEssential(key: String) = updateSettings { s ->
        val cur = s.power.essentialApps.orEmpty()
        s.copy(power = s.power.copy(essentialApps = if (key in cur) cur - key else cur + key))
    }

    // ---------- Home layout ----------
    fun togglePin(key: String) = updateSettings { s ->
        s.copy(favorites = if (key in s.favorites) s.favorites - key else s.favorites + key)
    }
    fun movePin(key: String, delta: Int) = updateSettings { s -> s.copy(favorites = s.favorites.move(key, delta)) }

    fun toggleDock(key: String) = updateSettings { s ->
        val dock = s.dock.orEmpty()
        when {
            key in dock -> s.copy(dock = dock - key)
            dock.size >= MAX_DOCK -> { toast("DOCK FULL // MAX $MAX_DOCK"); s }
            else -> s.copy(dock = dock + key)
        }
    }
    fun moveDock(key: String, delta: Int) = updateSettings { s -> s.copy(dock = s.dock.orEmpty().move(key, delta)) }
    fun resetDock() = viewModelScope.launch {
        val suggested = SystemActions.suggestDock(getApplication(), apps.value)
        settingsRepo.update { it.copy(dock = suggested) }
    }

    /** Locally ranked: most-launched apps not already in the dock. */
    fun dockSuggestions(s: LauncherSettings): List<String> =
        s.launchCounts.entries.sortedByDescending { it.value }.map { it.key }.filter { it !in s.dock.orEmpty() && appRepo.info(it) != null }.take(MAX_DOCK)

    // ---------- Folders ----------
    fun addToFolder(appKey: String, folderId: String?, newName: String = "FOLDER") = updateSettings { s ->
        val folders = s.folders.map { f -> f.copy(apps = f.apps - appKey) }.toMutableList()
        val id = folderId ?: UUID.randomUUID().toString().take(8)
        val idx = folders.indexOfFirst { it.id == id }
        if (idx >= 0) folders[idx] = folders[idx].copy(apps = folders[idx].apps + appKey) else folders += Folder(id, newName, listOf(appKey))
        val favs = s.favorites.filter { it != appKey }.let { f -> if ("$FOLDER_PREFIX$id" in f) f else f + "$FOLDER_PREFIX$id" }
        s.copy(folders = folders.filter { it.apps.isNotEmpty() }, favorites = favs.filter { !it.startsWith(FOLDER_PREFIX) || folders.any { f -> "$FOLDER_PREFIX${f.id}" == it && f.apps.isNotEmpty() } })
    }
    fun removeFromFolder(appKey: String, folderId: String) = updateSettings { s ->
        val folders = s.folders.map { f -> if (f.id == folderId) f.copy(apps = f.apps - appKey) else f }
        val empty = folders.filter { it.apps.isEmpty() }.map { "$FOLDER_PREFIX${it.id}" }.toSet()
        s.copy(folders = folders.filter { it.apps.isNotEmpty() }, favorites = s.favorites.filter { it !in empty } + if (appKey !in s.favorites) listOf(appKey) else emptyList())
    }
    fun renameFolder(folderId: String, name: String) = updateSettings { s ->
        s.copy(folders = s.folders.map { if (it.id == folderId) it.copy(name = name.take(24)) else it })
    }
    fun dissolveFolder(folderId: String) = updateSettings { s ->
        val f = s.folders.firstOrNull { it.id == folderId } ?: return@updateSettings s
        val i = s.favorites.indexOf("$FOLDER_PREFIX$folderId")
        val favs = s.favorites.toMutableList().apply { if (i >= 0) { removeAt(i); addAll(i, f.apps.filter { it !in s.favorites }) } }
        s.copy(folders = s.folders - f, favorites = favs)
    }

    // ---------- Per-app overrides ----------
    fun setOverride(key: String, transform: (AppOverride) -> AppOverride) = updateSettings { s ->
        val cur = s.appOverrides[key] ?: AppOverride()
        val next = transform(cur)
        val map = s.appOverrides.toMutableMap()
        if (next == AppOverride()) map.remove(key) else map[key] = next
        s.copy(appOverrides = map)
    }

    // ---------- Assistants ----------
    fun launchAssistant(): Boolean {
        val s = settings.value
        if (!s.ai.enabled) { toast("AI IS DISABLED IN SETTINGS"); return false }
        val p = s.ai.assistant
        if (p == com.crimson.launcher.domain.AssistantProvider.CRIMSON_LOCAL) { requestAssist(); return true }
        return when (Assistants.launch(getApplication(), p)) {
            Assistants.Result.OK -> { if (p == com.crimson.launcher.domain.AssistantProvider.CHATGPT) maybeChatGptHint(); true }
            Assistants.Result.NOT_INSTALLED -> { toast("${p.title} IS NOT INSTALLED · USING CRIMSON LOCAL"); requestAssist(); false }
            Assistants.Result.FAILED -> { toast("COULD NOT OPEN ${p.title}"); false }
        }
    }

    private var chatGptHintShown = false
    private fun maybeChatGptHint() { if (!chatGptHintShown) { chatGptHintShown = true; toast(Assistants.CHATGPT_VOICE_HINT) } }

    // ---------- Crimson Intelligence: resolve → check → confirm → execute ----------
    val confirm = MutableStateFlow<com.crimson.launcher.intelligence.PendingConfirm?>(null)
    val speaker by lazy { com.crimson.launcher.intelligence.Speaker(application) }

    private fun reply(msg: String) {
        toast(msg)
        if (settings.value.ai.speakReplies && settings.value.ai.enabled) speaker.say(msg.lowercase())
    }

    private fun confirmOrRun(title: String, detail: String, run: () -> Unit) {
        if (settings.value.ai.confirmSensitive) confirm.value = com.crimson.launcher.intelligence.PendingConfirm(title, detail, run) else run()
    }

    fun executeIntelligence(action: CommandAction, ui: (com.crimson.launcher.intelligence.UiDirective) -> Unit) {
        val ctx = getApplication<Application>()
        val R = com.crimson.launcher.intelligence.ActionRouter
        viewModelScope.launch {
            when (action) {
                is CommandAction.CallContact, is CommandAction.MessageContact -> {
                    if (!com.crimson.launcher.search.SearchPermissions.contacts(ctx)) {
                        reply("ALLOW CONTACTS IN SEARCH SOURCES FIRST"); ui(UiDirective.Panel("SEARCH_SETTINGS")); return@launch
                    }
                    val name = if (action is CommandAction.CallContact) action.name else (action as CommandAction.MessageContact).name
                    val c = R.resolveContact(ctx, name)
                    if (c == null) { reply("NO CONTACT NAMED ${name.uppercase()}"); ui(UiDirective.Stay); return@launch }
                    when (action) {
                        is CommandAction.CallContact -> confirmOrRun("CALL ${c.name.uppercase()}?", c.number) { R.dial(ctx, c.number); reply("CALLING ${c.name.uppercase()}") }
                        is CommandAction.MessageContact -> if (action.whatsapp) confirmOrRun("WHATSAPP ${c.name.uppercase()}?", c.number + " · OPENS A CHAT IN WHATSAPP") { Modules.whatsapp(ctx, this@LauncherViewModel, c.number) }
                            else confirmOrRun("TEXT ${c.name.uppercase()}?", c.number) { R.sms(ctx, c.number) }
                        else -> Unit
                    }
                    ui(UiDirective.Home)
                }
                is CommandAction.FindDocuments -> {
                    if (!settings.value.search.documents || settings.value.search.documentTrees.isEmpty()) { reply("PICK A FOLDER FOR DOCUMENT SEARCH FIRST"); ui(UiDirective.Panel("SEARCH_SETTINGS")) }
                    else ui(UiDirective.Search(action.query))
                }
                is CommandAction.FindPhotos -> {
                    if (!settings.value.search.media || !com.crimson.launcher.search.SearchPermissions.media(ctx)) { reply("ALLOW PHOTO SEARCH IN SEARCH SOURCES FIRST"); ui(UiDirective.Panel("SEARCH_SETTINGS")) }
                    else ui(UiDirective.Search(action.query.ifBlank { "photos" }))
                }
                is CommandAction.SetPowerMode -> if (action.mode == PowerMode.ULTRA) confirmOrRun("ACTIVATE ULTRA MODE?", "AI, INDEXING, WIDGETS AND EFFECTS OFF. CALLS AND ALARMS ARE UNAFFECTED.") { setPowerMode(PowerMode.ULTRA); ui(UiDirective.Home) }
                    else { setPowerMode(action.mode); reply("${action.mode.title} MODE"); ui(UiDirective.Home) }
                CommandAction.ExitUltra -> { val s = settings.value; setPowerMode(s.power.modeBeforeAuto ?: s.power.lastMode.takeIf { it != PowerMode.ULTRA } ?: PowerMode.BALANCED); reply("ULTRA OFF"); ui(UiDirective.Home) }
                is CommandAction.ApplyProfile -> confirmOrRun("SWITCH TO ${action.profile.title} PROFILE?", "CHANGES CRIMSON SETTINGS ONLY") { applyProfile(action.profile); ui(UiDirective.Home) }
                is CommandAction.SetTheme -> { updateSettings { it.copy(theme = action.preset, visualStyle = com.crimson.launcher.domain.VisualStyle.CUSTOM) }; reply("THEME · ${action.preset.title}"); ui(UiDirective.Home) }
                is CommandAction.ApplyTheme -> {
                    val t = com.crimson.launcher.domain.BuiltInThemes.byId(action.themeId)
                    if (t?.needsPhoto == true && settings.value.photos.homePhoto == null) { reply("CHOOSE A PHOTO IN THEME STUDIO FIRST"); ui(UiDirective.Panel("THEME")) }
                    else { applyBuiltInTheme(action.themeId); reply("THEME · ${action.title}"); ui(UiDirective.Home) }
                }
                is CommandAction.ShowNotifications -> { notifFilter.value = action.category; ui(UiDirective.Panel("NOTIFICATIONS")) }
                is CommandAction.AdjustBrightness -> {
                    refreshControls()
                    val st = controlStates.value
                    if (st?.canWriteSettings == true && st.brightness != null) {
                        val next = (st.brightness + action.direction * 38).coerceIn(5, 255)
                        setBrightness(next); reply("BRIGHTNESS ${next * 100 / 255}%"); ui(UiDirective.Stay)
                    } else { controls.open(controls.writeSettingsIntent()); reply("ALLOW 'MODIFY SYSTEM SETTINGS' TO CHANGE BRIGHTNESS"); ui(UiDirective.Stay) }
                }
                is CommandAction.Flashlight -> {
                    val ok = when (action.on) { null -> flashlight.toggle(); else -> flashlight.set(action.on) }
                    reply(if (!ok) "NO FLASHLIGHT AVAILABLE" else if (flashlight.on.value) "FLASHLIGHT ON" else "FLASHLIGHT OFF"); ui(UiDirective.Home)
                }
                is CommandAction.OpenSettingsPage -> { if (!R.start(ctx, android.content.Intent(R.settingsAction(action.page)))) reply("SETTINGS PAGE UNAVAILABLE"); ui(UiDirective.Home) }
                is CommandAction.TalkToAssistant -> {
                    if (!settings.value.ai.enabled) { reply("AI IS DISABLED"); ui(UiDirective.Stay); return@launch }
                    if (action.provider == com.crimson.launcher.domain.AssistantProvider.CRIMSON_LOCAL) { requestAssist(); return@launch }
                    if (!Assistants.isAvailable(ctx, action.provider)) { reply("${action.provider.title} IS NOT INSTALLED"); ui(UiDirective.Stay); return@launch }
                    R.askAssistant(ctx, action.provider, action.prompt)
                    if (action.provider == com.crimson.launcher.domain.AssistantProvider.CHATGPT && action.prompt == null) maybeChatGptHint()
                    ui(UiDirective.Home)
                }
                is CommandAction.StartTimer -> { if (!R.timer(ctx, action.seconds)) reply("NO CLOCK APP FOR TIMERS") else reply(action.seconds?.let { "TIMER SET" } ?: "OPENING TIMERS"); ui(UiDirective.Home) }
                else -> { reply("NOT AVAILABLE"); ui(UiDirective.Stay) }
            }
        }
    }

    /** Returns false when the action is UI-level and must be handled by the caller. */
    fun runSystemAction(action: CommandAction): Boolean {
        val ctx = getApplication<Application>()
        when (action) {
            is CommandAction.LaunchApp -> launch(action.app)
            CommandAction.OpenCamera -> SystemActions.camera(ctx).also { if (!it) toast("NO CAMERA APP FOUND") }
            CommandAction.OpenSystemSettings -> SystemActions.systemSettings(ctx)
            CommandAction.OpenCalculator -> SystemActions.calculator(ctx).also { if (!it) toast("NO CALCULATOR FOUND") }
            else -> return false
        }
        return true
    }
}
