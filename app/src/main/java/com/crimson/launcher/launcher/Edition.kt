package com.crimson.launcher.launcher

import com.crimson.launcher.BuildConfig

/**
 * Lite vs Full. Lite's merged manifest has no notification listener and none of the sensitive
 * permissions, so these features are hidden in Lite instead of failing at runtime.
 */
object Edition {
    val lite: Boolean get() = BuildConfig.LITE
    val name: String get() = if (lite) "LITE" else "FULL"

    enum class Feature(val title: String) {
        NOTIFICATIONS("NOTIFICATION DASHBOARD & BADGES"), CONTACTS("CONTACT SEARCH & EDGE PEOPLE"),
        CALENDAR("CALENDAR SEARCH"), MEDIA("GALLERY SEARCH"), VOICE("VOICE INPUT"), USAGE("USAGE-BASED FREQUENT APPS"),
    }

    fun has(f: Feature): Boolean = !lite

    fun liteNote(f: Feature) = "${f.title} IS PART OF CRIMSON AI FULL. LITE LEAVES OUT THIS PERMISSION ON PURPOSE."
}
