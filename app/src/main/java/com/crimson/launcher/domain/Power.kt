package com.crimson.launcher.domain

/**
 * Effective power policy that every Crimson module reads. It only governs what *Crimson*
 * does (rendering, indexing, AI, widgets it owns, Glyph effects). A launcher cannot change
 * CPU frequencies, kill other apps or silently toggle restricted system power features.
 */
data class PowerState(
    val mode: PowerMode,
    val ultra: Boolean,
    /** Continuous decorative animation (HUD rotation, animated backgrounds). */
    val animations: Boolean,
    /** Static decoration such as glow and scanlines. */
    val decorative: Boolean,
    /** Heavy indexing (documents, media) may run right now. */
    val indexing: Boolean,
    val ai: Boolean,
    val widgetsLive: Boolean,
    val glyph: Boolean,
    /** RAM/storage sampling period while visible; 0 = do not sample. */
    val sampleMs: Long,
    val reasons: List<String>,
) {
    companion object {
        val Default = PowerRules.effective(LauncherSettings(), systemSaver = false, thermalStatus = 0, charging = false)
    }
}

object PowerRules {
    /** Android PowerManager.THERMAL_STATUS_SEVERE. */
    const val THERMAL_SEVERE = 3

    fun effective(s: LauncherSettings, systemSaver: Boolean, thermalStatus: Int, charging: Boolean): PowerState {
        val reasons = mutableListOf<String>()
        var mode = s.power.mode
        if (systemSaver && s.power.followSystemSaver && (mode == PowerMode.PERFORMANCE || mode == PowerMode.BALANCED)) {
            mode = PowerMode.SAVER; reasons += "ANDROID BATTERY SAVER ON"
        }
        val hot = thermalStatus >= THERMAL_SEVERE
        if (hot) reasons += "THERMAL THROTTLING"
        val lively = mode == PowerMode.PERFORMANCE || mode == PowerMode.BALANCED
        val animations = lively && !hot && !s.reducedMotion && s.animationIntensity > 0.01f
        val indexing = when (mode) {
            PowerMode.PERFORMANCE -> !hot
            PowerMode.BALANCED -> !hot && (charging || !s.search.indexOnlyWhileCharging)
            PowerMode.SAVER, PowerMode.ULTRA -> false
        }
        if (mode == PowerMode.ULTRA) reasons += "ULTRA: AI, INDEXING, WIDGETS AND GLYPH EFFECTS OFF"
        return PowerState(
            mode = mode,
            ultra = mode == PowerMode.ULTRA,
            animations = animations,
            decorative = lively && !hot,
            indexing = indexing,
            ai = s.ai.enabled && mode != PowerMode.ULTRA,
            widgetsLive = mode != PowerMode.ULTRA,
            glyph = s.glyph.enabled && mode != PowerMode.ULTRA,
            sampleMs = when (mode) { PowerMode.PERFORMANCE -> 10_000; PowerMode.BALANCED -> 15_000; PowerMode.SAVER -> 60_000; PowerMode.ULTRA -> 0 },
            reasons = reasons,
        )
    }

    /** Automatic Ultra entry / exit. Returns the new settings, or null when nothing changes. */
    fun autoTransition(s: LauncherSettings, percent: Int, charging: Boolean): LauncherSettings? {
        val p = s.power
        if (charging) {
            if (p.mode == PowerMode.ULTRA && p.restoreOnCharge && p.modeBeforeAuto != null) {
                return s.copy(power = p.copy(mode = p.modeBeforeAuto, modeBeforeAuto = null, autoSuppressed = false))
            }
            if (p.autoSuppressed) return s.copy(power = p.copy(autoSuppressed = false))
            return null
        }
        if (p.autoUltraAt > 0 && percent in 0..p.autoUltraAt && p.mode != PowerMode.ULTRA && !p.autoSuppressed) {
            return s.copy(power = p.copy(mode = PowerMode.ULTRA, modeBeforeAuto = p.mode, lastMode = p.mode))
        }
        return null
    }

    /** Manual mode change. Leaving an automatic Ultra below the threshold suppresses re-entry until charging. */
    fun setMode(s: LauncherSettings, mode: PowerMode, percent: Int?): LauncherSettings {
        val p = s.power
        val leavingAuto = p.mode == PowerMode.ULTRA && mode != PowerMode.ULTRA
        val stillLow = percent != null && p.autoUltraAt > 0 && percent <= p.autoUltraAt
        val last = if (mode == PowerMode.ULTRA && p.mode != PowerMode.ULTRA) p.mode else p.lastMode
        return s.copy(power = p.copy(mode = mode, modeBeforeAuto = null, autoSuppressed = leavingAuto && stillLow, lastMode = last))
    }

    /** Toggle Ultra on/off, returning to the previous mode on exit. */
    fun toggleUltra(s: LauncherSettings, percent: Int?): LauncherSettings =
        if (s.power.mode == PowerMode.ULTRA) setMode(s, s.power.modeBeforeAuto ?: s.power.lastMode, percent)
        else setMode(s, PowerMode.ULTRA, percent)
}
