package com.crimson.launcher.launcher

import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crimson.launcher.commands.CommandAction
import com.crimson.launcher.domain.WidgetSlot
import com.crimson.launcher.glyph.GlyphSupport
import com.crimson.launcher.graphics.rememberMinuteClock
import com.crimson.launcher.notifications.NotificationState
import com.crimson.launcher.search.Payload
import com.crimson.launcher.search.SearchPermissions
import com.crimson.launcher.search.SearchResult
import com.crimson.launcher.ui.ExtraPanels
import com.crimson.launcher.ui.search.SearchActions
import com.crimson.launcher.ui.search.SearchSettingsActions
import com.crimson.launcher.ui.search.SearchSettingsScreen
import com.crimson.launcher.ui.search.UniversalSearchScreen
import com.crimson.launcher.ui.theme_studio.ThemeStudioScreen
import com.crimson.launcher.ui.widgets.WidgetCallbacks
import com.crimson.launcher.ui.widgets.WidgetData
import com.crimson.launcher.ui.widgets.WidgetEditActions
import com.crimson.launcher.ui.widgets.WidgetsScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

/** Wires optional modules into the UI. Each panel is composed only while it is open. */
object Modules {

    fun panels(activity: Activity, vm: LauncherViewModel): ExtraPanels = ExtraPanels(
        command = { voice, execute, close -> SearchPanel(activity, vm, voice, execute, close) },
        widgets = { close -> WidgetsPanel(activity, vm, close) },
        theme = { close -> ThemePanel(vm, close) },
        searchSettings = { close -> SearchSettingsPanel(vm, close) },
        lab = { close -> LabPanel(activity, vm, close) },
        profiles = { close -> ProfilesPanel(vm, close) },
        glyph = { close -> GlyphPanel(vm, close) },
        backup = { close -> BackupPanel(vm, close) },
    )

    @Composable
    private fun BackupPanel(vm: LauncherViewModel, close: () -> Unit) {
        val settings by vm.settings.collectAsStateWithLifecycle()
        com.crimson.launcher.ui.backup.BackupScreen(settings, restore = { r -> vm.updateSettings { r } }, toast = vm::toast, onClose = close)
    }

    // ------------------------------------------------------------------ performance lab

    @Composable
    private fun LabPanel(activity: Activity, vm: LauncherViewModel, close: () -> Unit) {
        val ctx = LocalContext.current
        var tick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
        val perf by com.crimson.launcher.perf.PerfStats.state.collectAsStateWithLifecycle()
        val frames by com.crimson.launcher.perf.FrameMonitor.stats.collectAsStateWithLifecycle()
        val power by vm.power.collectAsStateWithLifecycle()
        val battery by vm.battery.collectAsStateWithLifecycle()
        val memory by vm.memory.collectAsStateWithLifecycle()
        val thermal by vm.thermal.collectAsStateWithLifecycle()
        val history by vm.batteryHistory.collectAsStateWithLifecycle()
        val animating by vm.animating.collectAsStateWithLifecycle()
        val indexStatus by vm.documentIndexer.status.collectAsStateWithLifecycle()
        val notif by NotificationState.connected.collectAsStateWithLifecycle()
        val M = com.crimson.launcher.ui.lab.Metric.Kind.MEASURED
        val R = com.crimson.launcher.ui.lab.Metric.Kind.REPORTED
        val E = com.crimson.launcher.ui.lab.Metric.Kind.ESTIMATE
        fun m(l: String, v: String, k: com.crimson.launcher.ui.lab.Metric.Kind = M) = com.crimson.launcher.ui.lab.Metric(l, v, k)
        val pss = androidx.compose.runtime.remember(tick) {
            val mi = android.os.Debug.MemoryInfo(); android.os.Debug.getMemoryInfo(mi); mi.totalPss
        }
        val rt = Runtime.getRuntime()
        val sorted = perf.searchSamples.sorted()
        fun pct(p: Float) = sorted.getOrNull(((sorted.size - 1) * p).toInt())
        val js = ctx.getSystemService(android.app.job.JobScheduler::class.java)
        val thermalNames = listOf("NONE", "LIGHT", "MODERATE", "SEVERE", "CRITICAL", "EMERGENCY", "SHUTDOWN")
        val data = com.crimson.launcher.ui.lab.LabData(
            power = listOf(m("MODE", power.mode.title, R), m("DECORATIVE ANIMATION", if (animating) "RUNNING" else "STOPPED"), m("HEAVY INDEXING ALLOWED", if (power.indexing) "YES" else "NO"), m("TELEMETRY SAMPLING", if (power.sampleMs == 0L) "OFF" else "${power.sampleMs / 1000} S")) +
                power.reasons.map { m("POLICY", it, R) },
            startup = listOf(
                m("COLD START (PROCESS → FIRST FRAME)", perf.coldStartMs?.let { "$it MS" } ?: "N/A THIS SESSION"),
                m("ACTIVITY → FIRST FRAME", perf.activityToFirstFrameMs?.let { "$it MS" } ?: "—"),
                m("LAST WARM START", perf.lastWarmStartMs?.let { "$it MS" } ?: "—"),
            ),
            search = listOf(m("QUERIES MEASURED", "${sorted.size}"), m("MEDIAN", pct(0.5f)?.let { "$it MS" } ?: "—"), m("P95", pct(0.95f)?.let { "$it MS" } ?: "—")),
            frames = if (frames.frames == 0) listOf(m("FRAMES", if (frames.running) "COLLECTING…" else "MONITOR OFF")) else listOf(
                m("FRAMES SAMPLED", "${frames.frames}"), m("P50 / P90 / P99", String.format(Locale.US, "%.1f / %.1f / %.1f MS", frames.p50Ms, frames.p90Ms, frames.p99Ms)),
                m("OVER 16.7 MS (60 HZ BUDGET)", "${frames.over16}"), m("OVER 8.4 MS (120 HZ BUDGET)", "${frames.over8}"),
            ),
            frameMonitorOn = frames.running,
            memory = listOf(
                m("CRIMSON PROCESS PSS", "${pss / 1024} MB"),
                m("JAVA HEAP USED / MAX", "${(rt.totalMemory() - rt.freeMemory()) / 1_048_576} / ${rt.maxMemory() / 1_048_576} MB"),
                m("ICON CACHE", vm.iconCache.stats),
                m("SYSTEM AVAILABLE RAM", memory?.let { com.crimson.launcher.ui.home.gb(it.availBytes) + " / " + com.crimson.launcher.ui.home.gb(it.totalBytes) } ?: "SAMPLING OFF", R),
            ),
            battery = listOfNotNull(
                battery?.let { m("LEVEL", "${it.percent}%", R) },
                battery?.temperatureC?.let { m("TEMPERATURE", String.format(Locale.US, "%.1f °C", it), R) },
                battery?.voltageMv?.let { m("VOLTAGE", String.format(Locale.US, "%.2f V", it / 1000f), R) },
                battery?.let { m("STATE", if (it.charging) "CHARGING · ${it.source ?: "?"}" else if (it.full) "FULL" else "DISCHARGING", R) },
                battery?.chargeTimeRemainingMs?.let { m("TIME TO FULL", "${it / 60_000} MIN", E) },
            ),
            batteryHistory = history,
            thermal = listOfNotNull(
                m("THERMAL STATUS", thermalNames.getOrElse(thermal) { "$thermal" }, R),
                vm.thermalHeadroom()?.let { m("HEADROOM IN 10 S (1.0 = THROTTLE)", String.format(Locale.US, "%.2f", it), E) },
            ),
            jobs = listOf(
                m("PERSISTENT / FOREGROUND SERVICES", "NONE"),
                m("WAKE LOCKS HELD BY CRIMSON", "NONE"),
                m("DOCUMENT INDEXER", indexStatus),
                m("CHARGING-ONLY INDEX JOB", if (js?.getPendingJob(0x0C121) != null) "SCHEDULED" else "NOT SCHEDULED"),
                m("WIDGET HOST LISTENING", if (vm.widgetHost.isListening) "YES (VISIBLE)" else "NO"),
                m("NOTIFICATION LISTENER", if (notif) "CONNECTED (OPT-IN)" else "OFF"),
                m("AI MODEL LOADED", "NONE (NO MODEL IN THIS BUILD)"),
                m("PENDING JOBSCHEDULER JOBS", "${js?.allPendingJobs?.size ?: 0}"),
            ),
            v21 = run {
                val ps = vm.photoStore
                val notifMs = com.crimson.launcher.notifications.NotificationState.lastProcessMs
                val cc = vm.ccOpenLatencyMs.value
                listOf(
                    m("CONTROL CENTRE OPEN → STATE READ", if (cc > 0) "$cc MS" else "OPEN IT ONCE"),
                    m("NOTIFICATION PROCESSING (LAST REBUILD)", if (notifMs >= 0) "$notifMs MS" else "DASHBOARD OFF"),
                    m("NOTIFICATIONS HELD IN MEMORY", "${com.crimson.launcher.notifications.NotificationState.items.value.size}"),
                    m("PHOTO IMPORT + DOWNSAMPLE (LAST)", if (ps.lastImportMs >= 0) "${ps.lastImportMs} MS" else "—"),
                    m("STATIC BLUR (LAST, CACHED AFTER)", if (ps.lastBlurMs >= 0) "${ps.lastBlurMs} MS" else "—"),
                    m("PHOTO CACHE ON DISK", "${ps.cacheBytes() / 1024} KB · ${ps.ids().size} PHOTOS"),
                    m("PHOTO BITMAP CACHE HIT / MISS", "${ps.cacheHits} / ${ps.cacheMisses}"),
                )
            },
        )
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { } }
        com.crimson.launcher.ui.lab.PerformanceLabScreen(
            data,
            com.crimson.launcher.ui.lab.LabActions(
                toggleFrameMonitor = { if (frames.running) com.crimson.launcher.perf.FrameMonitor.stop() else com.crimson.launcher.perf.FrameMonitor.start(activity.window) },
                clearIconCache = { vm.iconCache.trim(80); vm.toast("ICON CACHE CLEARED"); tick++ },
                refresh = { tick++ },
                openBatteryStats = { SystemActions.open(ctx, Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) },
            ),
            close,
        )
    }

    // ------------------------------------------------------------------ profiles / glyph

    @Composable
    private fun ProfilesPanel(vm: LauncherViewModel, close: () -> Unit) {
        val settings by vm.settings.collectAsStateWithLifecycle()
        val ctx = LocalContext.current
        com.crimson.launcher.ui.profiles.ProfilesScreen(
            settings,
            com.crimson.launcher.ui.profiles.ProfileActions(
                apply = vm::applyProfile, clear = { vm.clearProfile() }, update = vm::updateSettings,
                openDnd = { SystemActions.settingsPage(ctx, "android.settings.ZEN_MODE_SETTINGS") },
            ),
            close,
        )
    }

    @Composable
    private fun GlyphPanel(vm: LauncherViewModel, close: () -> Unit) {
        val settings by vm.settings.collectAsStateWithLifecycle()
        val battery by vm.battery.collectAsStateWithLifecycle()
        val ctx = LocalContext.current
        com.crimson.launcher.ui.glyph.GlyphScreen(
            settings = settings, sdkPresent = GlyphSupport.sdkPresent, available = GlyphSupport.available(ctx), nothingDevice = GlyphSupport.isNothingDevice(),
            battery = battery?.percent,
            a = com.crimson.launcher.ui.glyph.GlyphActions(
                update = vm::updateSettings,
                openToys = { if (!GlyphSupport.openToysManager(ctx)) vm.toast("GLYPH TOYS MANAGER NOT AVAILABLE") },
                test = { if (!settings.glyph.enabled) vm.toast("GLYPH IS OFF") else GlyphSupport.flashLogo(ctx) { msg -> vm.toast(msg) } },
            ),
            onClose = close,
        )
    }

    @Suppress("UNUSED_PARAMETER")
    fun onActivityResult(activity: Activity, vm: LauncherViewModel, requestCode: Int, resultCode: Int, data: Intent?) {
        vm.widgetHost.onActivityResult(activity, requestCode, resultCode)
    }

    /** Widget host listens only while Crimson is visible and widgets are allowed. */
    fun onStart(vm: LauncherViewModel) {
        val s = vm.settings.value
        val hasNative = s.widgetPages.any { p -> p.slots.any { it.appWidgetId != null } }
        if (hasNative && s.power.mode != com.crimson.launcher.domain.PowerMode.ULTRA) vm.widgetHost.startListening()
    }

    fun onStop(vm: LauncherViewModel) = vm.widgetHost.stopListening()

    // ------------------------------------------------------------------ search

    private fun start(ctx: Context, i: Intent, vm: LauncherViewModel): Boolean =
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrElse { vm.toast("NO APP CAN OPEN THIS"); false }

    fun e164(ctx: Context, number: String): String? {
        val iso = runCatching { ctx.getSystemService(TelephonyManager::class.java)?.let { it.networkCountryIso.ifBlank { it.simCountryIso } } }.getOrNull()
            ?.ifBlank { null } ?: Locale.getDefault().country
        return PhoneNumberUtils.formatNumberToE164(number, iso.uppercase())
            ?: number.filter { it.isDigit() || it == '+' }.takeIf { it.startsWith("+") }
    }

    fun openResult(ctx: Context, vm: LauncherViewModel, r: SearchResult, execute: (CommandAction) -> Unit): Boolean {
        when (val p = r.payload) {
            is Payload.App -> vm.launch(p.app)
            is Payload.Shortcut -> vm.startShortcut(p.entry)
            is Payload.Contact -> p.lookupUri?.let { start(ctx, Intent(Intent.ACTION_VIEW, it), vm) }
            is Payload.Media -> start(ctx, Intent(Intent.ACTION_VIEW).setDataAndType(p.uri, p.mime ?: if (p.video) "video/*" else "image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), vm)
            is Payload.Document -> start(ctx, Intent(Intent.ACTION_VIEW).setDataAndType(p.uri, p.mime ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), vm)
            is Payload.Setting -> if (p.internal != null) { execute(CommandAction.OpenPanel(p.internal)); return false } else start(ctx, Intent(p.action), vm)
            is Payload.Calendar -> start(ctx, Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, p.eventId)).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, p.begin), vm)
            is Payload.Command -> { execute(p.action); return false }
            is Payload.History -> { vm.searchQuery.value = p.query; return false }
        }
        return true
    }

    fun call(ctx: Context, vm: LauncherViewModel, number: String) = start(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))), vm)
    fun sms(ctx: Context, vm: LauncherViewModel, number: String) = start(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))), vm)

    /** Opens a WhatsApp chat by number via the public wa.me link. Crimson never reads WhatsApp data. */
    fun whatsapp(ctx: Context, vm: LauncherViewModel, number: String) {
        val e = e164(ctx, number)?.removePrefix("+")
        if (e == null) { vm.toast("NUMBER NEEDS A COUNTRY CODE FOR WHATSAPP"); return }
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$e"))
        val pkg = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { ctx.packageManager.getLaunchIntentForPackage(it) != null }
        if (pkg != null) i.setPackage(pkg)
        start(ctx, i, vm)
    }

    @Composable
    private fun SearchPanel(activity: Activity, vm: LauncherViewModel, voice: Boolean, execute: (CommandAction) -> Unit, close: () -> Unit) {
        val query by vm.searchQuery.collectAsStateWithLifecycle()
        val state by vm.searchState.collectAsStateWithLifecycle()
        val settings by vm.settings.collectAsStateWithLifecycle()
        val ctx = LocalContext.current
        fun finish(r: SearchResult) {
            vm.searchEngine.remember(query)
            if (openResult(ctx, vm, r, execute)) { vm.searchQuery.value = ""; close() }
        }
        androidx.compose.runtime.LaunchedEffect(Unit) { withContext(Dispatchers.IO) { vm.searchEngine.warmUp() } }
        val voiceCtl = VoiceHooks.controller(activity, vm, execute)
        UniversalSearchScreen(
            query = query, state = state, iconStyle = settings.iconStyle,
            voiceListening = voiceCtl?.listening ?: false, voiceText = voiceCtl?.status,
            a = SearchActions(
                onQuery = { vm.searchQuery.value = it },
                open = ::finish,
                call = { c -> c.phone?.let { vm.searchEngine.remember(query); call(ctx, vm, it) } },
                sms = { c -> c.phone?.let { vm.searchEngine.remember(query); sms(ctx, vm, it) } },
                whatsapp = { c -> c.phone?.let { vm.searchEngine.remember(query); whatsapp(ctx, vm, it) } },
                submit = { state.sections.firstOrNull()?.results?.firstOrNull()?.let(::finish) ?: vm.toast("NO RESULT") },
                fixPermissions = { execute(CommandAction.OpenPanel("SEARCH_SETTINGS")) },
                voice = voiceCtl?.toggle,
                close = { vm.searchQuery.value = ""; close() },
            ),
        )
        voiceCtl?.AutoStart(voice)
    }

    // ------------------------------------------------------------------ widgets

    @android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
    @Composable
    private fun WidgetsPanel(activity: Activity, vm: LauncherViewModel, close: () -> Unit) {
        val ctx = LocalContext.current
        val settings by vm.settings.collectAsStateWithLifecycle()
        val power by vm.power.collectAsStateWithLifecycle()
        val battery by vm.battery.collectAsStateWithLifecycle()
        val memory by vm.memory.collectAsStateWithLifecycle()
        val storage by vm.storage.collectAsStateWithLifecycle()
        val network by vm.network.collectAsStateWithLifecycle()
        val media by vm.media.collectAsStateWithLifecycle()
        val allApps by vm.allApps.collectAsStateWithLifecycle()
        val now by rememberMinuteClock(Unit)
        val calendarAccess = SearchPermissions.calendar(ctx)
        val events by produceState(emptyList<Pair<String, Long>>(), calendarAccess) {
            while (true) {
                value = if (calendarAccess) withContext(Dispatchers.IO) { vm.searchEngine.calendarP.upcoming() } else emptyList()
                delay(15 * 60_000L)
            }
        }
        val byKey = remember(allApps) { allApps.associateBy { it.key } }
        val top = remember(settings.launchCounts, byKey) { settings.launchCounts.entries.sortedByDescending { it.value }.mapNotNull { byKey[it.key] }.take(5) }
        // The host must listen while this panel shows native widgets.
        androidx.compose.runtime.DisposableEffect(power.widgetsLive) {
            if (power.widgetsLive) vm.widgetHost.startListening()
            onDispose { }
        }
        val calPerm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
        WidgetsScreen(
            pages = settings.widgetPages,
            host = vm.widgetHost,
            data = WidgetData(
                now = now, battery = battery, memory = memory, storage = storage, network = network, media = media,
                mediaAccess = NotificationState.isGranted(ctx), events = events, calendarAccess = calendarAccess,
                topApps = top, iconStyle = settings.iconStyle, glyphAvailable = GlyphSupport.available(ctx) && power.glyph,
                profileName = settings.profiles.active?.title, profiles = ProfileHooks.names(),
            ),
            callbacks = WidgetCallbacks(
                openSearch = { vm.requestSearch() },
                openDashboard = { vm.requestPanel("DASHBOARD") },
                launch = { vm.launch(it) },
                mediaPlay = { NotificationState.play() }, mediaPause = { NotificationState.pause() },
                mediaNext = { NotificationState.next() }, mediaPrev = { NotificationState.previous() },
                grantCalendar = { calPerm.launch(android.Manifest.permission.READ_CALENDAR) },
                grantMedia = { SystemActions.notificationAccessSettings(ctx) },
                openGlyph = { GlyphSupport.openToysManager(ctx) },
                applyProfile = { ProfileHooks.apply(vm, it) },
            ),
            edit = WidgetEditActions(
                addCrimson = vm::addCrimsonWidget,
                addNative = { page, info -> vm.widgetHost.begin(activity, info, page) },
                remove = vm::removeWidget,
                resize = vm::resizeWidget,
                move = vm::moveWidget,
                addPage = { vm.addWidgetPage() },
                removePage = vm::removeWidgetPage,
            ),
            live = power.widgetsLive,
            onClose = close,
        )
    }

    // ------------------------------------------------------------------ theme / search settings

    @Composable
    private fun ThemePanel(vm: LauncherViewModel, close: () -> Unit) {
        val settings by vm.settings.collectAsStateWithLifecycle()
        val apps by vm.allApps.collectAsStateWithLifecycle()
        val sample = remember(apps, settings.dock) { (settings.dock.orEmpty().mapNotNull { k -> apps.firstOrNull { it.key == k } } + apps).distinct().take(5) }
        ThemeStudioScreen(settings, sample, com.crimson.launcher.ui.theme_studio.ThemeActions(
            update = vm::updateSettings, saveCustom = vm::saveCustomTheme, duplicateCustom = vm::duplicateCustomTheme,
            deleteCustom = vm::deleteCustomTheme, toast = vm::toast,
        ), close)
    }

    @android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
    @Composable
    private fun SearchSettingsPanel(vm: LauncherViewModel, close: () -> Unit) {
        val settings by vm.settings.collectAsStateWithLifecycle()
        val status by vm.documentIndexer.status.collectAsStateWithLifecycle()
        val count by produceState(0, status) { value = withContext(Dispatchers.IO) { vm.searchEngine.db.docCount() } }
        SearchSettingsScreen(
            settings = settings, indexStatus = status, docCount = count,
            a = SearchSettingsActions(
                update = vm::updateSettings,
                indexNow = { vm.indexDocumentsNow() },
                clearIndex = { vm.searchEngine.db.clearIndex(); vm.searchEngine.invalidate(); vm.toast("INDEXED DATA DELETED") },
                clearHistory = { vm.searchEngine.db.clearHistory(); vm.toast("SEARCH HISTORY CLEARED") },
                forgetTree = { t -> vm.searchEngine.db.forgetTree(t); runCatching { vm.getApplication<android.app.Application>().contentResolver.releasePersistableUriPermission(Uri.parse(t), Intent.FLAG_GRANT_READ_URI_PERMISSION) } },
                shortcutsHost = vm.canReadShortcuts(),
            ),
            onClose = close,
        )
    }
}

/** Push-to-talk voice: permission on first use, recognizer destroyed after every session. */
object VoiceHooks {
    class Controller(val listening: Boolean, val status: String?, val toggle: (() -> Unit)?, private val autoStart: () -> Unit) {
        @Composable fun AutoStart(requested: Boolean) {
            androidx.compose.runtime.LaunchedEffect(requested) { if (requested) autoStart() }
        }
    }

    @Composable
    fun controller(activity: Activity, vm: LauncherViewModel, execute: (CommandAction) -> Unit): Controller? {
        val settings by vm.settings.collectAsStateWithLifecycle()
        val power by vm.power.collectAsStateWithLifecycle()
        if (!settings.ai.enabled || !settings.ai.voiceEnabled || !power.ai) return null
        val session = remember { com.crimson.launcher.intelligence.VoiceSession(activity.applicationContext) }
        if (!remember { session.available() }) return Controller(false, "VOICE RECOGNITION NOT INSTALLED", null) { }
        val state by session.state.collectAsStateWithLifecycle()
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { session.stop() } }
        fun onText(text: String) {
            vm.searchQuery.value = text
            // Confident deterministic command → run it (sensitive ones still ask for confirmation).
            vm.suggest(text).firstOrNull()?.takeIf { it.score >= 0.9f && it.action !is CommandAction.SearchApps }?.let { execute(it.action) }
        }
        fun begin() = session.start(settings.ai.preferOfflineRecognition, ::onText)
        val perm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) begin() else vm.toast("MICROPHONE PERMISSION DENIED · VOICE OFF")
        }
        fun startOrAsk() {
            if (com.crimson.launcher.launcher.Edition.lite) { vm.toast("VOICE INPUT IS PART OF CRIMSON AI FULL"); return }
            if (androidx.core.content.ContextCompat.checkSelfPermission(activity, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) begin()
            else perm.launch(android.Manifest.permission.RECORD_AUDIO)
        }
        val status = when {
            state.listening -> "LISTENING" + if (state.offline) " (ON-DEVICE)" else ""
            state.error != null -> state.error
            state.partial != null -> "HEARD: ${state.partial!!.uppercase()}"
            else -> null
        }
        // Opening the local assistant starts listening only if the mic was already granted;
        // the permission itself is only ever requested from an explicit MIC tap.
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(activity, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        return Controller(state.listening, status, { if (state.listening) session.stop() else startOrAsk() }) { if (granted) begin() }
    }
}

/** Profile names for the profile-switcher widget. */
object ProfileHooks {
    fun names(): List<String> = listOf("GAMING", "PRODUCTIVITY", "SLEEP", "ENDURANCE")
    fun apply(vm: LauncherViewModel, name: String) {
        com.crimson.launcher.domain.ProfileId.entries.firstOrNull { it.title == name }?.let { vm.applyProfile(it) }
    }
}
