package com.crimson.launcher.domain

import kotlinx.serialization.Serializable

/** Clock designs shared by Lock Screen Studio previews, Crimson Charge and the screen saver. */
@Serializable
enum class LockClock(val title: String) {
    MATRIX("MATRIX"), MONOLITH("MONOLITH"), REACTOR("REACTOR"), DIGITAL("DIGITAL"),
    ANALOG("ANALOG"), MINIMAL("MINIMAL"), VERTICAL("VERTICAL"), ELEGANT("ELEGANT"),
}

@Serializable enum class LockPlacement(val title: String) { TOP("TOP"), CENTER("CENTRE"), BOTTOM("BOTTOM") }
@Serializable enum class LockColor(val title: String) { ACCENT("ACCENT"), WHITE("WHITE"), PHOTO("FROM PHOTO") }

@Serializable
data class LockSettings(
    val clock: LockClock = LockClock.MONOLITH,
    val placement: LockPlacement = LockPlacement.TOP,
    val typography: Typography = Typography.TECH,
    val color: LockColor = LockColor.ACCENT,
    val showDate: Boolean = true,
    val showBattery: Boolean = true,
    val showMedia: Boolean = true,
    /** Counts only, never content: lock-screen privacy is Android's job and stays untouched. */
    val showNotificationCount: Boolean = true,
    /** Experimental companion clock shown over the keyguard only when the user opens it. Off by default. */
    val companion: Boolean = false,
    val companionBackground: CompanionBackground = CompanionBackground.LOCK_PHOTO,
)

@Serializable enum class CompanionBackground(val title: String) { LOCK_PHOTO("LOCK PHOTO"), HOME_PHOTO("HOME PHOTO"), PLAIN("PLAIN BLACK") }

@Serializable
data class ChargeSettings(
    val clock: LockClock = LockClock.MINIMAL,
    val amoled: Boolean = true,
    val usePhoto: Boolean = false,
    /** Off by default; only ever runs while charging and outside battery saver. */
    val animation: Boolean = false,
    val showHistory: Boolean = true,
    /** Open the Charge dashboard automatically when power connects while Crimson is in front. */
    val autoOpen: Boolean = false,
)

@Serializable enum class EdgeSide(val title: String) { RIGHT("RIGHT-HANDED"), LEFT("LEFT-HANDED") }

@Serializable
data class EdgeSettings(
    val enabled: Boolean = true,
    val side: EdgeSide = EdgeSide.RIGHT,
    val showHandle: Boolean = true,
    val showContacts: Boolean = true,
    val commands: List<String> = listOf("open control centre", "enable ultra", "open finance apps", "show work notifications", "change theme to ocean"),
)

/** Plain helpers for the charge screen (unit-tested). */
object ChargeMath {
    /** Minutes to full from Android's own estimate only; null when Android has none (never invented). */
    fun minutesToFull(androidEstimateMs: Long?): Long? = androidEstimateMs?.takeIf { it > 0 }?.let { (it + 59_999) / 60_000 }

    fun format(min: Long?): String = when {
        min == null -> "ANDROID HAS NO ESTIMATE YET"
        min < 60 -> "FULL IN ~$min MIN"
        else -> "FULL IN ~${min / 60} H ${min % 60} MIN"
    }
}
