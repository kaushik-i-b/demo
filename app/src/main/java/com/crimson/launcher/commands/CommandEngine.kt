package com.crimson.launcher.commands

import com.crimson.launcher.domain.AppCategory
import com.crimson.launcher.domain.AppEntry

/** What a command resolves to. The UI layer turns these into intents. */
sealed interface CommandAction {
    data class LaunchApp(val app: AppEntry) : CommandAction
    data class SearchApps(val query: String, val category: AppCategory? = null) : CommandAction
    data object OpenCamera : CommandAction
    data object OpenSystemSettings : CommandAction
    data object OpenLauncherSettings : CommandAction
    data object OpenCalculator : CommandAction
    data object ShowBattery : CommandAction
    data object OpenDashboard : CommandAction
    data object OpenDrawer : CommandAction
    /** Navigate to a Crimson panel by name (SETTINGS, LAB, THEME, WIDGETS, …). */
    data class OpenPanel(val panel: String) : CommandAction
}

data class CommandSuggestion(
    val title: String,
    val subtitle: String,
    val action: CommandAction,
    val score: Float,
)

data class CommandContext(val apps: List<AppEntry>)

/**
 * Extension point: a future on-device LLM engine implements this same interface
 * and can be chained in front of / behind [LocalCommandEngine].
 */
interface CommandEngine {
    fun suggest(input: String, context: CommandContext, limit: Int = 8): List<CommandSuggestion>
}

/** Chains engines, merging and de-duplicating results by score. */
class CompositeCommandEngine(private val engines: List<CommandEngine>) : CommandEngine {
    override fun suggest(input: String, context: CommandContext, limit: Int): List<CommandSuggestion> =
        engines.flatMap { it.suggest(input, context, limit) }
            .sortedByDescending { it.score }
            .distinctBy { it.action }
            .take(limit)
}

/** Deterministic, offline, rule-based parser. No network, no API keys. */
class LocalCommandEngine : CommandEngine {

    private val filler = setOf(
        "please", "pls", "plz", "can", "could", "would", "you", "the", "my", "me", "a", "an",
        "for", "to", "up", "app", "apps", "application", "applications", "now", "i", "want", "need",
        "some", "all", "of", "on", "in", "hey", "crimson", "kindly",
    )
    private val openVerbs = listOf("open", "launch", "start", "run", "go", "fire", "load", "switch", "execute")
    private val searchVerbs = listOf("where is", "look", "find", "search", "show", "list", "locate", "display")
    private val aliases = mapOf(
        "wa" to "whatsapp", "whats app" to "whatsapp", "yt" to "youtube", "insta" to "instagram", "ig" to "instagram",
        "fb" to "facebook", "gmaps" to "maps", "gpay" to "google pay", "tg" to "telegram", "calc" to "calculator",
        "cam" to "camera", "chat gpt" to "chatgpt",
    )
    private val financeWords = setOf("bank", "banks", "banking", "finance", "financial", "payment", "payments", "pay", "upi", "money", "wallet", "wallets")

    override fun suggest(input: String, context: CommandContext, limit: Int): List<CommandSuggestion> {
        val raw = normalize(input)
        if (raw.isBlank()) return emptyList()
        val out = mutableListOf<CommandSuggestion>()

        var verb: String? = null
        var rest = raw.split(' ').filter { it.isNotBlank() && it !in filler }.joinToString(" ")
        for (v in openVerbs) if (rest.startsWith("$v ") || rest == v) { verb = "open"; rest = rest.removePrefix(v).trim(); break }
        if (verb == null) for (v in searchVerbs) if (rest.startsWith("$v ") || rest == v) { verb = "search"; rest = rest.removePrefix(v).trim(); break }
        val words = rest.split(' ').filter { it.isNotBlank() }
        val target = aliases[words.joinToString(" ")] ?: words.joinToString(" ") { aliases[it] ?: it }
        val all = raw.split(' ').toSet()

        fun add(title: String, sub: String, action: CommandAction, score: Float) {
            out += CommandSuggestion(title, sub, action, score)
        }

        // --- System intents ---
        if ("battery" in all || "charge" in all || "charging" in all || target == "power") {
            add("BATTERY STATUS", "Live battery telemetry", CommandAction.ShowBattery, 0.97f)
        }
        if (all.any { it in setOf("ram", "memory", "storage", "telemetry", "dashboard", "system", "status", "diagnostics") }) {
            add("SYSTEM DASHBOARD", "RAM, storage, network, battery", CommandAction.OpenDashboard, 0.9f)
        }
        if (target == "camera" || all.any { it in setOf("camera", "photo", "picture", "selfie") }) {
            add("LAUNCH CAMERA", "Default camera", CommandAction.OpenCamera, if (target == "camera") 0.999f else 0.96f)
        }
        if (target == "calculator" || "calculator" in all || "calculate" in all) {
            add("OPEN CALCULATOR", "Default calculator", CommandAction.OpenCalculator, if (target == "calculator") 0.999f else 0.96f)
        }
        val launcherCfg = all.any { it in setOf("theme", "customize", "customise", "wallpaper", "background", "launcher") }
        if (launcherCfg) add("LAUNCHER SETTINGS", "Theme, icons, motion, dock", CommandAction.OpenLauncherSettings, 0.9f)
        if (("settings" in all || "setting" in all || "preferences" in all) && !launcherCfg) {
            add("OPEN SETTINGS", "Android system settings", CommandAction.OpenSystemSettings, if (target == "settings") 0.999f else 0.95f)
        }
        if (all.any { it in financeWords }) {
            add("FINANCE APPS", "Banking & payment apps on this device", CommandAction.SearchApps("", AppCategory.FINANCE), 0.97f)
        }
        if (target == "apps" || target == "drawer" || raw == "all apps" || raw == "apps") {
            add("APP DRAWER", "All installed apps", CommandAction.OpenDrawer, 0.8f)
        }

        // --- App matching ---
        if (target.isNotBlank()) {
            val scored = context.apps.mapNotNull { app ->
                val s = matchScore(target, app.label.lowercase())
                if (s > 0f) app to s else null
            }.sortedWith(compareByDescending<Pair<AppEntry, Float>> { it.second }.thenBy { it.first.label.lowercase() })
            val bias = if (verb == "open") 0.05f else 0f
            scored.take(limit).forEach { (app, s) ->
                add(app.label.uppercase(), "Launch ${app.label}", CommandAction.LaunchApp(app), (s * 0.95f + bias).coerceAtMost(0.995f))
            }
            if (verb == "search" || scored.size > 1) {
                add("SEARCH \"${target.uppercase()}\"", "${scored.size} matching apps", CommandAction.SearchApps(target), 0.5f + if (verb == "search") 0.4f else 0f)
            }
        }

        return out.sortedByDescending { it.score }.distinctBy { it.action }.take(limit)
    }

    companion object {
        fun normalize(s: String): String =
            s.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

        /** 0 = no match, 1 = exact. */
        fun matchScore(query: String, label: String): Float {
            val q = query.trim()
            val l = normalize(label)
            if (q.isEmpty() || l.isEmpty()) return 0f
            if (l == q) return 1f
            if (l.startsWith(q)) return 0.92f
            val words = l.split(' ')
            if (words.any { it.startsWith(q) }) return 0.85f
            if (l.replace(" ", "").startsWith(q.replace(" ", ""))) return 0.82f
            if (l.contains(q)) return 0.75f
            val initials = words.joinToString("") { it.take(1) }
            if (q.length >= 2 && initials.startsWith(q)) return 0.65f
            if (q.length >= 3 && isSubsequence(q.replace(" ", ""), l.replace(" ", ""))) return 0.4f
            return 0f
        }

        private fun isSubsequence(q: String, s: String): Boolean {
            var i = 0
            for (c in s) if (i < q.length && q[i] == c) i++
            return i == q.length
        }
    }
}
