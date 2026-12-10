package com.crimson.launcher.domain

/** A launchable activity. Pure Kotlin so the command engine can be unit tested. */
data class AppEntry(
    /** "package/fully.qualified.Class" — same format v0.1 used for favourites. */
    val key: String,
    val label: String,
    val packageName: String,
    val className: String,
    val category: AppCategory,
)

enum class AppCategory(val title: String) {
    SOCIAL("SOCIAL"),
    MEDIA("MEDIA"),
    GAMES("GAMES"),
    FINANCE("FINANCE"),
    PRODUCTIVITY("WORK"),
    TOOLS("TOOLS"),
    OTHER("OTHER"),
}

/** Coarse hint taken from ApplicationInfo.category, mapped in the data layer. */
enum class CategoryHint { GAME, MEDIA, SOCIAL, PRODUCTIVITY, TOOLS, NONE }

object Categorizer {
    private val financeWords = listOf(
        "bank", "banking", "pay", "upi", "wallet", "finance", "money", "credit", "loan",
        "invest", "trading", "stock", "mutual", "broker", "card", "insurance", "tax",
        "hdfc", "icici", "sbi", "yono", "axis", "kotak", "paytm", "phonepe", "gpay", "bhim",
        "zerodha", "kite", "groww", "upstox", "cred", "emirates nbd", "enbd", "revolut", "wise",
        "paisa", "fi money", "jupiter", "slice", "amex", "citi", "hsbc", "barclays", "chase",
    )
    private val financePackages = listOf(
        "com.google.android.apps.nbu.paisa", "net.one97.paytm", "com.phonepe", "com.sbi",
        "com.snapwork.hdfc", "com.csam.icici", "com.axis", "com.msf.kbank", "com.zerodha",
        "com.nextbillion.groww", "com.dreamplug.androidapp", "in.org.npci.upiapp",
    )
    private val socialWords = listOf("whatsapp", "telegram", "signal", "instagram", "facebook", "messenger", "snapchat", "twitter", "threads", "linkedin", "discord", "reddit")
    private val mediaWords = listOf("music", "spotify", "youtube", "netflix", "prime video", "photos", "gallery", "camera", "podcast", "video", "player", "hotstar", "jiocinema")
    private val workWords = listOf("mail", "gmail", "outlook", "calendar", "docs", "sheets", "slides", "drive", "notion", "slack", "teams", "zoom", "meet", "office", "word", "excel", "keep", "notes", "todo", "tasks", "github", "claude", "chatgpt", "gemini")
    private val toolWords = listOf("settings", "calculator", "clock", "files", "file manager", "contacts", "phone", "dialer", "messages", "browser", "chrome", "firefox", "maps", "weather", "recorder", "compass", "torch", "flashlight", "play store", "store")

    fun categorize(label: String, packageName: String, hint: CategoryHint, isSystem: Boolean): AppCategory {
        val l = " ${label.lowercase()} "
        val p = packageName.lowercase()
        if (financePackages.any { p.startsWith(it) } || financeWords.any { l.contains(" $it") || p.contains(it.replace(" ", "")) && it.length >= 4 }) {
            return AppCategory.FINANCE
        }
        when (hint) {
            CategoryHint.GAME -> return AppCategory.GAMES
            CategoryHint.SOCIAL -> return AppCategory.SOCIAL
            CategoryHint.MEDIA -> return AppCategory.MEDIA
            CategoryHint.PRODUCTIVITY -> return AppCategory.PRODUCTIVITY
            CategoryHint.TOOLS -> return AppCategory.TOOLS
            CategoryHint.NONE -> Unit
        }
        return when {
            socialWords.any { l.contains(it) } -> AppCategory.SOCIAL
            mediaWords.any { l.contains(it) } -> AppCategory.MEDIA
            workWords.any { l.contains(it) } -> AppCategory.PRODUCTIVITY
            toolWords.any { l.contains(it) } -> AppCategory.TOOLS
            isSystem -> AppCategory.TOOLS
            else -> AppCategory.OTHER
        }
    }
}

// ---------- Telemetry (only real values; null = unsupported / unknown) ----------

data class BatteryInfo(
    val percent: Int,
    val charging: Boolean,
    val full: Boolean,
    val source: String?,
    val temperatureC: Float?,
    val voltageMv: Int?,
    val health: String?,
    val chargeTimeRemainingMs: Long?,
)

data class MemoryInfo(val availBytes: Long, val totalBytes: Long, val lowMemory: Boolean) {
    val usedFraction: Float get() = if (totalBytes > 0) 1f - availBytes.toFloat() / totalBytes else 0f
}

data class StorageInfo(val freeBytes: Long, val totalBytes: Long) {
    val usedFraction: Float get() = if (totalBytes > 0) 1f - freeBytes.toFloat() / totalBytes else 0f
}

data class NetworkInfo(
    val connected: Boolean,
    val transport: String,
    val validated: Boolean,
    val metered: Boolean,
    val signalStrength: Int?,
) {
    companion object {
        val Offline = NetworkInfo(false, "OFFLINE", false, false, null)
    }
}

data class DeviceInfo(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdk: Int,
    val maxRefreshHz: Float?,
    val resolution: String?,
)

// ---------- Settings ----------

enum class ThemePreset(val title: String, val argb: Long) {
    CRIMSON("CRIMSON RED", 0xFFFF003C),
    CYAN("NEURAL CYAN", 0xFF00E5FF),
    MATRIX("MATRIX GREEN", 0xFF19FF6A),
    VIOLET("QUANTUM VIOLET", 0xFFA855FF),
    MONO("NOTHING MONO", 0xFFF2F2F2),
    CUSTOM("CUSTOM", 0xFFFF003C),
}

enum class IconStyle(val title: String) { TINTED("NEON MONO"), ORIGINAL("ORIGINAL") }

enum class BackgroundMode(val title: String) { STATIC("AMOLED"), HUD("MINIMAL HUD"), FULL("FULL CYBER") }

enum class GestureAction(val title: String) {
    NONE("NONE"), COMMAND("COMMAND"), DRAWER("APP DRAWER"), DASHBOARD("DASHBOARD"),
    FAVOURITES("FAVOURITES"), SETTINGS("SETTINGS"), CAMERA("CAMERA"),
}

data class LauncherSettings(
    val theme: ThemePreset = ThemePreset.CRIMSON,
    val customHue: Float = 345f,
    val iconStyle: IconStyle = IconStyle.TINTED,
    val iconScale: Float = 1f,
    val gridColumns: Int = 4,
    val animationIntensity: Float = 0.7f,
    val background: BackgroundMode = BackgroundMode.FULL,
    val reducedMotion: Boolean = false,
    val haptics: Boolean = true,
    val doubleTap: GestureAction = GestureAction.COMMAND,
    val favorites: List<String> = emptyList(),
    /** null = never configured; filled with suggestions on first run. */
    val dock: List<String>? = null,
    val recents: List<String> = emptyList(),
)

const val MAX_DOCK = 5
const val MAX_RECENTS = 8

fun <T> List<T>.move(item: T, delta: Int): List<T> {
    val i = indexOf(item)
    if (i < 0) return this
    val j = (i + delta).coerceIn(0, size - 1)
    if (i == j) return this
    val m = toMutableList()
    m.removeAt(i)
    m.add(j, item)
    return m
}
