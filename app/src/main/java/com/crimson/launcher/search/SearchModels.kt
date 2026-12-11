package com.crimson.launcher.search

import android.net.Uri
import com.crimson.launcher.commands.CommandAction
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.ShortcutEntry

enum class ResultKind(val title: String, val weight: Float) {
    COMMAND("COMMANDS", 1.05f),
    APP("APPS", 1.0f),
    CONTACT("CONTACTS", 0.97f),
    SHORTCUT("APP SHORTCUTS", 0.85f),
    SETTING("SETTINGS", 0.82f),
    CALENDAR("CALENDAR", 0.78f),
    DOCUMENT("DOCUMENTS", 0.75f),
    MEDIA("PHOTOS & VIDEOS", 0.72f),
    HISTORY("RECENT SEARCHES", 0.5f),
}

sealed interface Payload {
    data class App(val app: AppEntry) : Payload
    data class Shortcut(val entry: ShortcutEntry) : Payload
    data class Contact(val name: String, val phone: String?, val lookupUri: Uri?, val whatsapp: Boolean) : Payload
    data class Media(val uri: Uri, val mime: String?, val video: Boolean) : Payload
    data class Document(val uri: Uri, val mime: String?) : Payload
    data class Setting(val action: String, val internal: String? = null) : Payload
    data class Calendar(val eventId: Long, val begin: Long) : Payload
    data class Command(val action: CommandAction) : Payload
    data class History(val query: String) : Payload
}

data class SearchResult(
    val id: String,
    val kind: ResultKind,
    val title: String,
    val subtitle: String,
    val score: Float,
    val payload: Payload,
)

data class SearchSection(val kind: ResultKind, val results: List<SearchResult>)

data class SearchState(
    val query: String = "",
    val sections: List<SearchSection> = emptyList(),
    val loading: Boolean = false,
    val latencyMs: Long? = null,
    val fromCache: Boolean = false,
    /** Sources the user enabled but Android permission is missing. */
    val missingPermissions: List<ResultKind> = emptyList(),
)

interface SearchProvider {
    val kind: ResultKind
    /** Must be cancellable and must not touch the network. */
    suspend fun search(query: String, limit: Int): List<SearchResult>
}

/** Pure ranking helpers (unit-tested). */
object Ranking {
    private val nonWord = Regex("[^\\p{L}\\p{N} ]")
    private val spaces = Regex("\\s+")
    private val cache = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Precompiled patterns + a small memo: called for every candidate on every keystroke. */
    fun normalize(s: String): String = cache[s] ?: s.lowercase().replace(nonWord, " ").replace(spaces, " ").trim().also { if (cache.size < 4096) cache[s] = it }

    /** 0 = no match, 1 = exact. Fuzzy: prefix, word-prefix, contains, initials, subsequence. */
    fun score(query: String, text: String): Float {
        val q = normalize(query)
        val t = normalize(text)
        if (q.isEmpty() || t.isEmpty()) return 0f
        if (t == q) return 1f
        if (t.startsWith(q)) return 0.92f
        val words = t.split(' ')
        if (words.any { it.startsWith(q) }) return 0.85f
        if (t.replace(" ", "").startsWith(q.replace(" ", ""))) return 0.82f
        if (t.contains(q)) return 0.72f
        val qWords = q.split(' ')
        if (qWords.size > 1 && qWords.all { qw -> words.any { it.startsWith(qw) } }) return 0.8f
        val initials = words.joinToString("") { it.take(1) }
        if (q.length >= 2 && initials.startsWith(q)) return 0.62f
        if (q.length >= 3 && subsequence(q.replace(" ", ""), t.replace(" ", ""))) return 0.38f
        return 0f
    }

    private fun subsequence(q: String, s: String): Boolean {
        var i = 0
        for (c in s) if (i < q.length && q[i] == c) i++
        return i == q.length
    }

    /** Groups into sections ordered by each section's best weighted score. */
    fun sections(results: List<SearchResult>, perSection: Int = 6): List<SearchSection> =
        results.filter { it.score > 0f }
            .groupBy { it.kind }
            .map { (k, list) -> SearchSection(k, list.sortedByDescending { it.score }.distinctBy { it.id }.take(perSection)) }
            .sortedByDescending { s -> (s.results.firstOrNull()?.score ?: 0f) * s.kind.weight }

    /** Simple synonyms so "cv" finds "resume" and similar everyday aliases. */
    val aliases = mapOf(
        "cv" to "resume", "résumé" to "resume", "wifi" to "wi fi", "bt" to "bluetooth", "pics" to "photos",
        "wa" to "whatsapp", "insta" to "instagram", "yt" to "youtube", "pdf" to "pdf",
    )

    fun expand(query: String): List<String> {
        val q = normalize(query)
        val a = aliases[q]
        return if (a != null && a != q) listOf(q, a) else listOf(q)
    }
}
