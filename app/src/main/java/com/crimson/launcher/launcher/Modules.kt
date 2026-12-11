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
    )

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
        ThemeStudioScreen(settings, sample, vm::updateSettings, vm::toast, close)
    }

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

/** Filled in by the voice module (phase 4). */
object VoiceHooks {
    class Controller(val listening: Boolean, val status: String?, val toggle: (() -> Unit)?) {
        @Composable fun AutoStart(@Suppress("UNUSED_PARAMETER") requested: Boolean) = Unit
    }
    @Composable fun controller(@Suppress("UNUSED_PARAMETER") activity: Activity, @Suppress("UNUSED_PARAMETER") vm: LauncherViewModel, @Suppress("UNUSED_PARAMETER") execute: (CommandAction) -> Unit): Controller? = null
}

/** Filled in by the profiles module (phase 3). */
object ProfileHooks {
    fun names(): List<String> = emptyList()
    fun apply(@Suppress("UNUSED_PARAMETER") vm: LauncherViewModel, @Suppress("UNUSED_PARAMETER") name: String) = Unit
}
