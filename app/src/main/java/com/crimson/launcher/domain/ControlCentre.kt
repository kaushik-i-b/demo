package com.crimson.launcher.domain

import kotlinx.serialization.Serializable

/** Every control the Control Centre can show. Kind says how honest the tile can be about state. */
@Serializable
enum class ControlId(val title: String, val kind: ControlKind) {
    WIFI("WI-FI", ControlKind.PANEL), BLUETOOTH("BLUETOOTH", ControlKind.SETTINGS), MOBILE_DATA("MOBILE DATA", ControlKind.PANEL),
    AIRPLANE("AIRPLANE", ControlKind.SETTINGS), FLASHLIGHT("TORCH", ControlKind.DIRECT), DND("DO NOT DISTURB", ControlKind.DIRECT),
    BATTERY_SAVER("BATTERY SAVER", ControlKind.SETTINGS), ULTRA("ULTRA", ControlKind.DIRECT), ROTATION("AUTO-ROTATE", ControlKind.DIRECT),
    HOTSPOT("HOTSPOT", ControlKind.SETTINGS), NFC("NFC", ControlKind.PANEL), LOCATION("LOCATION", ControlKind.SETTINGS),
    CAMERA("CAMERA", ControlKind.LAUNCH), CALCULATOR("CALCULATOR", ControlKind.LAUNCH), ASSISTANT("AI ASSISTANT", ControlKind.LAUNCH),
    GLYPH("GLYPH", ControlKind.LAUNCH), SETTINGS("SETTINGS", ControlKind.LAUNCH), MEDIA_OUTPUT("MEDIA OUTPUT", ControlKind.PANEL),
}

/**
 * DIRECT: Crimson changes the setting itself (with the needed grant) and re-reads it.
 * PANEL: Android's inline settings panel opens (apps may not toggle it). SETTINGS: the settings page opens.
 * LAUNCH: opens something. Tiles only ever show the state read back from Android.
 */
enum class ControlKind { DIRECT, PANEL, SETTINGS, LAUNCH }

@Serializable enum class TileShape(val title: String) { CHAMFER("CHAMFER"), ROUNDED("ROUNDED"), CIRCLE("CIRCLE"), SQUARE("SQUARE") }
@Serializable enum class TileSize(val title: String, val dp: Int) { SMALL("SMALL", 62), MEDIUM("MEDIUM", 76), LARGE("LARGE", 92) }
@Serializable enum class CcBackground(val title: String) { THEME("THEME"), AMOLED("AMOLED"), GLASS("FROSTED"), PHOTO("MY PHOTO") }

@Serializable
data class ControlCentreSettings(
    val tiles: List<ControlId> = listOf(
        ControlId.WIFI, ControlId.BLUETOOTH, ControlId.MOBILE_DATA, ControlId.FLASHLIGHT,
        ControlId.DND, ControlId.ROTATION, ControlId.BATTERY_SAVER, ControlId.ULTRA,
        ControlId.LOCATION, ControlId.AIRPLANE, ControlId.NFC, ControlId.HOTSPOT,
        ControlId.CAMERA, ControlId.CALCULATOR, ControlId.ASSISTANT, ControlId.SETTINGS,
    ),
    val columns: Int = 4,
    val shape: TileShape = TileShape.CHAMFER,
    val size: TileSize = TileSize.MEDIUM,
    val background: CcBackground = CcBackground.THEME,
    val showClock: Boolean = true,
    val showBattery: Boolean = true,
    val showSliders: Boolean = true,
    val showMedia: Boolean = true,
    val showNotifications: Boolean = true,
    /** Content gathers at the bottom for one-handed reach. */
    val oneHanded: Boolean = false,
    val collapsed: List<String> = emptyList(),
)

// ---------------------------------------------------------------- notifications

@Serializable
enum class NotifCategory(val title: String) {
    CRITICAL("CRITICAL"), WORK("WORK"), PERSONAL("PERSONAL"), FINANCE("FINANCE"),
    SOCIAL("SOCIAL"), PROMOTIONS("PROMOTIONS"), SILENT("SILENT"),
}

@Serializable
data class NotificationSettings(
    /** Off by default: the dashboard only reads notifications once the user turns it on. */
    val dashboard: Boolean = false,
    val visible: List<NotifCategory> = NotifCategory.entries.toList(),
    val searchEnabled: Boolean = false,
    /** User rules: package → category; they win over the built-in rules. */
    val rules: Map<String, NotifCategory> = emptyMap(),
)

/** Everything the classifier looks at. Pure data so the rules are unit-tested. */
data class NotifInput(
    val packageName: String,
    val title: String?,
    val text: String?,
    val androidCategory: String?,
    /** NotificationManager importance as reported by the ranking (0–5), or -1 if unknown. */
    val importance: Int,
    val isWorkProfile: Boolean,
    val appCategory: AppCategory?,
    val ongoing: Boolean,
)

object NotificationRules {
    private val otp = Regex("""(?i)(otp|one[- ]time|verification|passcode|security code|login code|auth(entication)? code|\bcode\b|\bpin\b)""")
    private val digits = Regex("""(?<![\d.,])\d{4,8}(?![\d.,])""")
    private val money = Regex("""(?i)(₹|\brs\.?\s?\d|\binr\b|\$\s?\d|€|£|\bdebited\b|\bcredited\b|\ba/c\b|\bacct\b|\baccount\b.*\bbalance\b|\bupi\b|\bcard ending\b|\bxx\d{2,4}\b)""")
    private val promo = Regex("""(?i)(\bsale\b|\d+\s?% off|\boffer\b|\bdeal(s)?\b|\bcoupon\b|\bcashback\b|\bdiscount\b|\blimited time\b|\bshop now\b)""")

    /** One-time codes: never shown in the dashboard text, never given to AI features. */
    fun isOtp(title: String?, text: String?): Boolean {
        val all = listOfNotNull(title, text).joinToString(" ")
        return otp.containsMatchIn(all) && digits.containsMatchIn(all)
    }

    fun isFinancialText(title: String?, text: String?): Boolean = money.containsMatchIn(listOfNotNull(title, text).joinToString(" "))

    fun classify(n: NotifInput, userRules: Map<String, NotifCategory> = emptyMap()): NotifCategory {
        userRules[n.packageName]?.let { return it }
        val cat = n.androidCategory
        if (cat == "call" || cat == "alarm" || cat == "reminder" && n.importance >= 4 || cat == "sys" && n.importance >= 4) return NotifCategory.CRITICAL
        if (isOtp(n.title, n.text)) return NotifCategory.CRITICAL
        if (n.appCategory == AppCategory.FINANCE || isFinancialText(n.title, n.text)) return NotifCategory.FINANCE
        if (n.isWorkProfile) return NotifCategory.WORK
        if (cat == "promo" || promo.containsMatchIn(listOfNotNull(n.title, n.text).joinToString(" "))) return NotifCategory.PROMOTIONS
        if (n.importance in 0..2) return NotifCategory.SILENT
        if (n.appCategory == AppCategory.SOCIAL || cat == "social") return NotifCategory.SOCIAL
        if (n.appCategory == AppCategory.PRODUCTIVITY || cat == "email" && n.appCategory != AppCategory.COMMUNICATION) return NotifCategory.WORK
        return NotifCategory.PERSONAL
    }

    /** Text the dashboard may display. Sensitive content is replaced, never stored. */
    fun displayText(n: NotifInput, category: NotifCategory): String? = when {
        isOtp(n.title, n.text) -> "Verification code hidden · open the app to view"
        category == NotifCategory.FINANCE -> "Financial notification · open the app to view"
        else -> n.text
    }

    /** Critical items are never removed by "clear all". */
    fun clearable(category: NotifCategory, systemClearable: Boolean) = systemClearable && category != NotifCategory.CRITICAL
}
