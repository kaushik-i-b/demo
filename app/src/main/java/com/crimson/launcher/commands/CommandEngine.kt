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

    // ---- Intelligence actions (entities resolved by the Android layer) ----
    data class CallContact(val name: String) : CommandAction
    data class MessageContact(val name: String, val whatsapp: Boolean) : CommandAction
    data class FindDocuments(val query: String) : CommandAction
    data class FindPhotos(val query: String) : CommandAction
    data class SetPowerMode(val mode: com.crimson.launcher.domain.PowerMode) : CommandAction
    data object ExitUltra : CommandAction
    data class ApplyProfile(val profile: com.crimson.launcher.domain.ProfileId) : CommandAction
    data class SetTheme(val preset: com.crimson.launcher.domain.ThemePreset) : CommandAction
    /** null = toggle. */
    data class Flashlight(val on: Boolean?) : CommandAction
    data class OpenSettingsPage(val page: SettingsPage) : CommandAction
    data class TalkToAssistant(val provider: com.crimson.launcher.domain.AssistantProvider, val prompt: String? = null) : CommandAction
    /** null seconds = open the timer UI. */
    data class StartTimer(val seconds: Int?) : CommandAction
    // ---- v2.1 ----
    data class ApplyTheme(val themeId: String, val title: String) : CommandAction
    data class ShowNotifications(val category: com.crimson.launcher.domain.NotifCategory?) : CommandAction
    /** +1 brighter, -1 dimmer (a ~15% step of the real system brightness). */
    data class AdjustBrightness(val direction: Int) : CommandAction
}

enum class SettingsPage(val title: String) {
    WIFI("WI-FI"), BLUETOOTH("BLUETOOTH"), DISPLAY("DISPLAY"), SOUND("SOUND"), BATTERY("BATTERY"), LOCATION("LOCATION"),
    NOTIFICATIONS("NOTIFICATIONS"), APPS("APPS"), STORAGE("STORAGE"), DATA("MOBILE DATA"), HOTSPOT("HOTSPOT"), DND("DO NOT DISTURB"),
}

/** Actions that change something outside Crimson or switch modes: confirmed before running. */
fun CommandAction.isSensitive(): Boolean = this is CommandAction.CallContact || this is CommandAction.MessageContact ||
    (this is CommandAction.SetPowerMode && mode == com.crimson.launcher.domain.PowerMode.ULTRA) || this is CommandAction.ApplyProfile

/**
 * Intent router, step 1: deterministic parsing of everyday phone commands into typed actions.
 * Entity resolution (which "Nick"), permission checks and execution happen in the Android layer.
 */
object IntentParser {
    private val fillers = setOf("please", "pls", "can", "could", "you", "the", "my", "a", "an", "hey", "crimson", "now", "for", "me", "i", "want", "to")

    private fun clean(s: String) = LocalCommandEngine.normalize(s).split(' ').filter { it.isNotBlank() && it !in fillers }.joinToString(" ")

    private val colors = mapOf(
        "red" to com.crimson.launcher.domain.ThemePreset.CRIMSON, "crimson" to com.crimson.launcher.domain.ThemePreset.CRIMSON,
        "blue" to com.crimson.launcher.domain.ThemePreset.BLUE, "cyan" to com.crimson.launcher.domain.ThemePreset.CYAN,
        "green" to com.crimson.launcher.domain.ThemePreset.MATRIX, "matrix" to com.crimson.launcher.domain.ThemePreset.MATRIX,
        "purple" to com.crimson.launcher.domain.ThemePreset.VIOLET, "violet" to com.crimson.launcher.domain.ThemePreset.VIOLET,
        "orange" to com.crimson.launcher.domain.ThemePreset.AMBER, "amber" to com.crimson.launcher.domain.ThemePreset.AMBER, "yellow" to com.crimson.launcher.domain.ThemePreset.AMBER,
        "white" to com.crimson.launcher.domain.ThemePreset.MONO, "mono" to com.crimson.launcher.domain.ThemePreset.MONO, "monochrome" to com.crimson.launcher.domain.ThemePreset.MONO,
    )
    private val pages = mapOf(
        "wifi" to SettingsPage.WIFI, "wi fi" to SettingsPage.WIFI, "bluetooth" to SettingsPage.BLUETOOTH, "display" to SettingsPage.DISPLAY,
        "brightness" to SettingsPage.DISPLAY, "sound" to SettingsPage.SOUND, "volume" to SettingsPage.SOUND, "battery" to SettingsPage.BATTERY,
        "location" to SettingsPage.LOCATION, "gps" to SettingsPage.LOCATION, "notification" to SettingsPage.NOTIFICATIONS, "notifications" to SettingsPage.NOTIFICATIONS,
        "apps" to SettingsPage.APPS, "storage" to SettingsPage.STORAGE, "data" to SettingsPage.DATA, "mobile data" to SettingsPage.DATA,
        "hotspot" to SettingsPage.HOTSPOT, "do not disturb" to SettingsPage.DND, "dnd" to SettingsPage.DND,
    )
    private val assistants = mapOf(
        "chatgpt" to com.crimson.launcher.domain.AssistantProvider.CHATGPT, "chat gpt" to com.crimson.launcher.domain.AssistantProvider.CHATGPT, "gpt" to com.crimson.launcher.domain.AssistantProvider.CHATGPT,
        "gemini" to com.crimson.launcher.domain.AssistantProvider.GEMINI, "claude" to com.crimson.launcher.domain.AssistantProvider.CLAUDE,
        "perplexity" to com.crimson.launcher.domain.AssistantProvider.PERPLEXITY, "assistant" to com.crimson.launcher.domain.AssistantProvider.ANDROID_DEFAULT,
        "google assistant" to com.crimson.launcher.domain.AssistantProvider.ANDROID_DEFAULT,
    )
    private val docWords = setOf("resume", "cv", "document", "documents", "doc", "docs", "pdf", "file", "files", "invoice", "report", "presentation", "spreadsheet")

    fun parse(input: String): CommandAction? {
        val q = clean(input)
        if (q.isBlank()) return null
        val w = q.split(' ')
        val first = w.first()
        val rest = w.drop(1).joinToString(" ")

        // Calls / messages
        if (first in setOf("call", "phone", "dial", "ring") && rest.isNotBlank()) return CommandAction.CallContact(rest.removeSuffix(" mobile").trim())
        Regex("^(?:message|text|msg|send message|send whatsapp|whatsapp|wa)\\s+(.+?)(?:\\s+(?:on|via|using|in)\\s+(whatsapp|sms|text|messages))?$").find(q)?.let { m ->
            val name = m.groupValues[1].removePrefix("to ").trim()
            val via = m.groupValues[2]
            val wa = first == "whatsapp" || first == "wa" || via == "whatsapp"
            if (name.isNotBlank()) return CommandAction.MessageContact(name, wa)
        }
        // Flashlight
        if (w.any { it == "flashlight" || it == "torch" || it == "flash" }) {
            return CommandAction.Flashlight(when { "off" in w || "disable" in w -> false; "on" in w || "enable" in w || "turn" in w && "off" !in w -> true; else -> null })
        }
        // Timers: "start timer 5 minutes", "set a timer for 90 seconds"
        if ("timer" in w) {
            val n = Regex("(\\d+)\\s*(hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s)?").find(q)
            val secs = n?.let {
                val v = it.groupValues[1].toInt()
                when (it.groupValues[2].firstOrNull()) { 'h' -> v * 3600; 's' -> v; else -> v * 60 }
            }
            return CommandAction.StartTimer(secs)
        }
        // Power modes and profiles
        if ("ultra" in w) return if ("exit" in w || "off" in w || "disable" in w || "leave" in w) CommandAction.ExitUltra else CommandAction.SetPowerMode(com.crimson.launcher.domain.PowerMode.ULTRA)
        if ("mode" in w || "profile" in w) {
            com.crimson.launcher.domain.ProfileId.entries.firstOrNull { it.title.lowercase() in w }?.let { p ->
                if ("profile" in w || p != com.crimson.launcher.domain.ProfileId.PERFORMANCE) return CommandAction.ApplyProfile(p)
            }
            when {
                "performance" in w -> return CommandAction.SetPowerMode(com.crimson.launcher.domain.PowerMode.PERFORMANCE)
                "balanced" in w -> return CommandAction.SetPowerMode(com.crimson.launcher.domain.PowerMode.BALANCED)
                "saver" in w || "saving" in w -> return CommandAction.SetPowerMode(com.crimson.launcher.domain.PowerMode.SAVER)
            }
        }
        // v2.1 panels
        if (("control" in w && (w.any { it.startsWith("cent") })) || q == "quick settings" || q == "controls") return CommandAction.OpenPanel("CONTROL")
        if ("lock" in w && ("studio" in w || "screen" in w) && first != "unlock") return CommandAction.OpenPanel("LOCK_STUDIO")
        if (q == "edge" || q == "open edge" || "sidebar" in w) return CommandAction.OpenPanel("EDGE")
        if (("charge" in w || "charging" in w) && ("dashboard" in w || "screen" in w)) return CommandAction.OpenPanel("CHARGE")
        if (w.any { it.startsWith("widget") } && (w.any { it.startsWith("photo") } || first in setOf("open", "show"))) return CommandAction.OpenPanel("WIDGETS")
        if (w.any { it.startsWith("notification") } && "settings" !in w && "setting" !in w) {
            val cat = com.crimson.launcher.domain.NotifCategory.entries.firstOrNull { it.name.lowercase() in w || (it == com.crimson.launcher.domain.NotifCategory.PROMOTIONS && "promo" in w) }
            return CommandAction.ShowNotifications(cat)
        }
        if ("brightness" in w || "brighter" in w || "dimmer" in w) {
            when {
                w.any { it in setOf("increase", "raise", "up", "brighter", "more", "higher") } -> return CommandAction.AdjustBrightness(1)
                w.any { it in setOf("decrease", "lower", "down", "dimmer", "less", "reduce", "dim") } -> return CommandAction.AdjustBrightness(-1)
            }
        }
        // "open finance apps", "show games", "social apps"
        if (first in setOf("open", "show", "list") || "apps" in w) {
            val catWord = w.firstNotNullOfOrNull { word -> com.crimson.launcher.domain.AppCategory.visible.firstOrNull { c -> c.name.lowercase() == word || c.name.lowercase() == word.removeSuffix("s") || (c == com.crimson.launcher.domain.AppCategory.GAMES && word == "games") } }
            if (catWord != null && ("apps" in w || "app" in w || catWord == com.crimson.launcher.domain.AppCategory.GAMES)) return CommandAction.SearchApps("", catWord)
        }
        // Built-in themes by name: "change theme to ocean", "minimal white theme"
        if ("theme" in w || "look" in w) {
            val named = com.crimson.launcher.domain.BuiltInThemes.all.sortedByDescending { it.title.length }.firstOrNull { t ->
                val words = t.title.lowercase().split(' ')
                words.all { it in w } || (t.id in w && t.id != "white") || (t.id == "crimson" && "cyberpunk" in w)
            }
            if (named != null) return CommandAction.ApplyTheme(named.id, named.title)
        }
        // Theme colour
        if ("theme" in w || "color" in w || "colour" in w || "accent" in w) {
            w.firstNotNullOfOrNull { colors[it] }?.let { return CommandAction.SetTheme(it) }
        }
        // Settings pages: "open bluetooth settings", "bluetooth settings"
        if ("settings" in w || "setting" in w) {
            val topic = q.replace("open", "").replace("settings", "").replace("setting", "").replace("show", "").trim()
            pages[topic]?.let { return CommandAction.OpenSettingsPage(it) }
        }
        // Assistants: "talk to chatgpt", "ask gemini what is…", "open claude"
        if (first in setOf("talk", "ask", "chat", "open", "launch") || "assistant" in w) {
            val tail = w.drop(1).joinToString(" ").removePrefix("with ").trim()
            assistants.entries.sortedByDescending { it.key.length }.firstOrNull { (k, _) -> tail == k || tail.startsWith("$k ") }?.let { (k, p) ->
                if (first == "open" || first == "launch") { if (tail == k && p != com.crimson.launcher.domain.AssistantProvider.ANDROID_DEFAULT) return CommandAction.TalkToAssistant(p) }
                else return CommandAction.TalkToAssistant(p, tail.removePrefix(k).trim().ifBlank { null })
            }
        }
        // Finding photos / documents
        Regex("^(?:find|show|search|open)?\\s*(?:photos?|pictures?|pics|images?|videos?)\\s*(?:from|of|in|at)?\\s*(.*)$").find(q)?.let { m ->
            if (w.any { it.startsWith("photo") || it.startsWith("picture") || it == "pics" || it.startsWith("image") || it.startsWith("video") }) return CommandAction.FindPhotos(m.groupValues[1].trim())
        }
        if ((first == "find" || first == "search" || first == "open") && w.drop(1).any { it in docWords }) {
            val term = w.drop(1).filter { it !in setOf("document", "documents", "file", "files", "doc", "docs") }.joinToString(" ")
            return CommandAction.FindDocuments(term.ifBlank { rest })
        }
        return null
    }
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

        // --- Typed intelligence actions first (deterministic) ---
        IntentParser.parse(input)?.let { a ->
            out += CommandSuggestion(describe(a), "CRIMSON INTELLIGENCE · OFFLINE", a, 0.985f)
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
        fun describe(a: CommandAction): String = when (a) {
            is CommandAction.CallContact -> "CALL ${a.name.uppercase()}"
            is CommandAction.MessageContact -> "MESSAGE ${a.name.uppercase()}" + if (a.whatsapp) " ON WHATSAPP" else ""
            is CommandAction.FindDocuments -> "FIND DOCUMENTS: ${a.query.uppercase()}"
            is CommandAction.FindPhotos -> "FIND PHOTOS: ${a.query.uppercase().ifBlank { "ALL" }}"
            is CommandAction.SetPowerMode -> "${a.mode.title} MODE"
            CommandAction.ExitUltra -> "EXIT ULTRA MODE"
            is CommandAction.ApplyProfile -> "${a.profile.title} PROFILE"
            is CommandAction.SetTheme -> "THEME: ${a.preset.title}"
            is CommandAction.Flashlight -> "FLASHLIGHT " + when (a.on) { true -> "ON"; false -> "OFF"; null -> "TOGGLE" }
            is CommandAction.OpenSettingsPage -> "OPEN ${a.page.title} SETTINGS"
            is CommandAction.TalkToAssistant -> "TALK TO ${a.provider.title}" + (a.prompt?.let { ": ${it.uppercase()}" } ?: "")
            is CommandAction.StartTimer -> a.seconds?.let { s -> "TIMER " + if (s >= 60 && s % 60 == 0) "${s / 60} MIN" else "$s SEC" } ?: "OPEN TIMER"
            is CommandAction.ApplyTheme -> "THEME: ${a.title}"
            is CommandAction.ShowNotifications -> "SHOW ${a.category?.title ?: "ALL"} NOTIFICATIONS"
            is CommandAction.AdjustBrightness -> if (a.direction > 0) "INCREASE BRIGHTNESS" else "DECREASE BRIGHTNESS"
            is CommandAction.OpenPanel -> "OPEN " + when (a.panel) { "CONTROL" -> "CONTROL CENTRE"; "LOCK_STUDIO" -> "LOCK SCREEN STUDIO"; "EDGE" -> "CRIMSON EDGE"; "CHARGE" -> "CRIMSON CHARGE"; "WIDGETS" -> "WIDGETS"; else -> a.panel }
            is CommandAction.SearchApps -> a.category?.let { "OPEN ${it.title} APPS" } ?: "SEARCH APPS: ${a.query.uppercase()}"
            else -> a.toString()
        }

        private val nonAlnum = Regex("[^a-z0-9 ]")
        private val spaces = Regex("\\s+")
        fun normalize(s: String): String = s.lowercase().replace(nonAlnum, " ").replace(spaces, " ").trim()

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
