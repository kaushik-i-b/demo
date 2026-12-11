package com.crimson.launcher.domain

/** A launchable activity. Pure Kotlin so the command engine can be unit tested. */
data class AppEntry(
    /** "package/fully.qualified.Class" (+ "#u<serial>" for work-profile apps) — v0.1-compatible for the main profile. */
    val key: String,
    val label: String,
    val packageName: String,
    val className: String,
    val category: AppCategory,
    /** First install time (ms) when known; 0 otherwise. */
    val installTime: Long = 0L,
    /** 0 = personal profile; otherwise the work/managed profile's serial number. */
    val userSerial: Long = 0L,
) {
    val isWork: Boolean get() = userSerial != 0L
}

data class ShortcutEntry(val id: String, val packageName: String, val label: String)

/**
 * Built-in categories. MEDIA / TOOLS / OTHER are v2.0 names kept only so older configs and backups
 * still decode; [canonical] maps them to their v2.1 replacements and they are never assigned.
 */
enum class AppCategory(val title: String, val legacy: Boolean = false) {
    COMMUNICATION("COMMUNICATION"),
    SOCIAL("SOCIAL"),
    FINANCE("FINANCE"),
    SHOPPING("SHOPPING"),
    PRODUCTIVITY("PRODUCTIVITY"),
    AI("AI"),
    DEVELOPMENT("DEVELOPMENT"),
    ENTERTAINMENT("ENTERTAINMENT"),
    PHOTOGRAPHY("PHOTOGRAPHY"),
    TRAVEL("TRAVEL"),
    HEALTH("HEALTH"),
    UTILITIES("UTILITIES"),
    GAMES("GAMES"),
    SYSTEM("SYSTEM"),
    UNCATEGORIZED("UNCATEGORIZED"),
    MEDIA("MEDIA", legacy = true),
    TOOLS("TOOLS", legacy = true),
    OTHER("OTHER", legacy = true);

    val canonical: AppCategory get() = when (this) { MEDIA -> ENTERTAINMENT; TOOLS -> UTILITIES; OTHER -> UNCATEGORIZED; else -> this }

    companion object {
        val visible: List<AppCategory> = entries.filter { !it.legacy }
    }
}

/** Coarse hint taken from ApplicationInfo.category, mapped in the data layer. */
enum class CategoryHint { GAME, AUDIO, VIDEO, IMAGE, SOCIAL, NEWS, MAPS, PRODUCTIVITY, ACCESSIBILITY, NONE }

/**
 * Deterministic categorisation, in order of trust:
 *  1. user override (applied by the caller), 2. bundled package database (exact, then prefix),
 *  3. Android's ApplicationInfo.category, 4. a few strict rules (banking packages, system apps).
 * Anything else is UNCATEGORIZED — Crimson does not guess from app names.
 */
object Categorizer {
    fun categorize(label: String, packageName: String, hint: CategoryHint, isSystem: Boolean): AppCategory {
        val p = packageName.lowercase()
        PackageCategories.exact[p]?.let { return it }
        PackageCategories.prefixes.firstOrNull { (prefix, _) -> p.startsWith(prefix) }?.let { return it.second }
        when (hint) {
            CategoryHint.GAME -> return AppCategory.GAMES
            CategoryHint.AUDIO, CategoryHint.VIDEO, CategoryHint.NEWS -> return AppCategory.ENTERTAINMENT
            CategoryHint.IMAGE -> return AppCategory.PHOTOGRAPHY
            CategoryHint.SOCIAL -> return AppCategory.SOCIAL
            CategoryHint.MAPS -> return AppCategory.TRAVEL
            CategoryHint.PRODUCTIVITY -> return AppCategory.PRODUCTIVITY
            CategoryHint.ACCESSIBILITY -> return AppCategory.UTILITIES
            CategoryHint.NONE -> Unit
        }
        // Strict finance rule: package names of banks / payment apps, never app labels.
        if (PackageCategories.financeTokens.any { t -> p.split('.').any { it == t || it.startsWith(t) } }) return AppCategory.FINANCE
        if (isSystem) return AppCategory.SYSTEM
        return AppCategory.UNCATEGORIZED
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

// Settings / configuration model lives in Config.kt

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
