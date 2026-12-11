package com.crimson.launcher.search

import android.content.Context
import android.os.SystemClock
import android.util.LruCache
import com.crimson.launcher.commands.CommandEngine
import com.crimson.launcher.data.AppRepository
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.SearchSettings
import com.crimson.launcher.perf.PerfStats
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Crimson Universal Search: keyword + fuzzy ranking over enabled local providers.
 * Never uses an LLM and never touches the network. Each keystroke cancels the previous query.
 */
class SearchEngine(
    private val context: Context,
    private val appRepo: AppRepository,
    val db: SearchDb,
    commandEngine: CommandEngine,
    private val apps: StateFlow<List<AppEntry>>,
    private val settings: StateFlow<LauncherSettings>,
) {
    private val appsP = AppsProvider { apps.value }
    val shortcutsP = ShortcutsProvider(appRepo) { apps.value }
    private val contactsP = ContactsProvider(context) { apps.value.any { it.packageName == "com.whatsapp" || it.packageName == "com.whatsapp.w4b" } }
    private val mediaP = MediaProvider(context)
    private val docsP = DocumentsProvider(db)
    val calendarP = CalendarProvider(context)
    private val settingsP = SettingsProvider()
    private val commandsP = CommandsProvider(commandEngine) { apps.value }
    private val historyP = HistoryProvider(db)

    private val cache = LruCache<String, List<SearchSection>>(24)
    fun invalidate() { cache.evictAll(); shortcutsP.invalidate() }

    private fun enabled(s: SearchSettings): List<SearchProvider> = buildList {
        if (s.commands) add(commandsP)
        if (s.apps) add(appsP)
        if (s.contacts) add(contactsP)
        if (s.shortcuts) add(shortcutsP)
        if (s.settings) add(settingsP)
        if (s.calendar) add(calendarP)
        if (s.documents) add(docsP)
        if (s.media) add(mediaP)
        if (s.history) add(historyP)
    }

    private fun missing(s: SearchSettings) = buildList {
        if (s.contacts && !SearchPermissions.contacts(context)) add(ResultKind.CONTACT)
        if (s.calendar && !SearchPermissions.calendar(context)) add(ResultKind.CALENDAR)
        if (s.media && !SearchPermissions.media(context)) add(ResultKind.MEDIA)
        if (s.documents && s.documentTrees.isEmpty()) add(ResultKind.DOCUMENT)
    }

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    fun results(queries: Flow<String>): Flow<SearchState> = queries
        .debounce { if (it.isBlank()) 0L else 90L }
        .distinctUntilChanged()
        .mapLatest { q -> withContext(Dispatchers.Default) { run(q) } }

    suspend fun run(query: String): SearchState {
        val s = settings.value.search
        val q = query.trim()
        if (q.isEmpty()) {
            val hist = if (s.history) db.history().map { SearchResult("h:$it", ResultKind.HISTORY, it, "RECENT", 1f, Payload.History(it)) } else emptyList()
            return SearchState("", if (hist.isEmpty()) emptyList() else listOf(SearchSection(ResultKind.HISTORY, hist)), missingPermissions = missing(s))
        }
        val providers = enabled(s)
        val key = q.lowercase() + "|" + providers.joinToString(",") { it.kind.name } + "|" + apps.value.size
        val t0 = SystemClock.elapsedRealtimeNanos()
        cache.get(key)?.let { hit ->
            val ms = (SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000
            return SearchState(q, hit, latencyMs = ms, fromCache = true, missingPermissions = missing(s))
        }
        val all = coroutineScope {
            providers.map { p -> async(Dispatchers.Default) { withTimeoutOrNull(900) { runCatching { p.search(q, 8) }.getOrDefault(emptyList()) } ?: emptyList() } }.awaitAll().flatten()
        }
        val sections = Ranking.sections(all)
        val ms = (SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000
        PerfStats.recordSearch(ms)
        cache.put(key, sections)
        return SearchState(q, sections, latencyMs = ms, missingPermissions = missing(s))
    }

    /** Pre-loads the app-shortcut list off the main thread when the search panel opens. */
    suspend fun warmUp() { if (settings.value.search.shortcuts) runCatching { shortcutsP.search("zz", 1) } }

    fun remember(query: String) { if (settings.value.search.history) runCatching { db.addHistory(query) } }
}
