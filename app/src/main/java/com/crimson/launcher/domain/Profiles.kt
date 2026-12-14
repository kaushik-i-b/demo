package com.crimson.launcher.domain

/** Activity profiles: named bundles of settings, applied manually or by simple local rules. */
object Profiles {
    val defaults: Map<ProfileId, ProfileSpec> = mapOf(
        ProfileId.GAMING to ProfileSpec(power = PowerMode.PERFORMANCE, animatedHud = false, background = BackgroundMode.STATIC, aiEnabled = false, hiddenCategories = emptyList(), haptics = true),
        ProfileId.PRODUCTIVITY to ProfileSpec(power = PowerMode.BALANCED, hiddenCategories = listOf(AppCategory.GAMES), searchContacts = true, aiEnabled = true),
        ProfileId.SLEEP to ProfileSpec(power = PowerMode.SAVER, background = BackgroundMode.STATIC, animatedHud = false, aiEnabled = false, glyph = false,
            hiddenCategories = listOf(AppCategory.GAMES, AppCategory.SOCIAL, AppCategory.ENTERTAINMENT), haptics = false),
        ProfileId.TRAVEL to ProfileSpec(power = PowerMode.BALANCED, searchMedia = true, aiEnabled = true, hiddenCategories = emptyList()),
        ProfileId.PRIVACY to ProfileSpec(searchContacts = false, searchMedia = false, aiEnabled = false, searchHistory = false, hiddenCategories = listOf(AppCategory.FINANCE, AppCategory.SOCIAL)),
        ProfileId.ENDURANCE to ProfileSpec(power = PowerMode.ULTRA),
        ProfileId.PERFORMANCE to ProfileSpec(power = PowerMode.PERFORMANCE, animatedHud = true, background = BackgroundMode.FULL, hiddenCategories = emptyList()),
        ProfileId.MINIMALIST to ProfileSpec(power = PowerMode.BALANCED, iconStyle = IconStyle.STEALTH, background = BackgroundMode.STATIC, animatedHud = false, hiddenCategories = listOf(AppCategory.GAMES)),
        ProfileId.CUSTOM to ProfileSpec(),
    )

    fun spec(s: LauncherSettings, id: ProfileId): ProfileSpec = s.profiles.overrides[id] ?: defaults[id] ?: ProfileSpec()

    fun apply(s: LauncherSettings, id: ProfileId): LauncherSettings {
        val p = spec(s, id)
        var n = s
        p.power?.let { n = PowerRules.setMode(n, it, null) }
        p.background?.let { n = n.copy(background = it) }
        p.iconStyle?.let { n = n.copy(iconStyle = it) }
        p.animatedHud?.let { n = n.copy(animatedHud = it) }
        p.haptics?.let { n = n.copy(haptics = it) }
        p.aiEnabled?.let { n = n.copy(ai = n.ai.copy(enabled = it)) }
        p.glyph?.let { n = n.copy(glyph = n.glyph.copy(enabled = it)) }
        p.searchContacts?.let { n = n.copy(search = n.search.copy(contacts = it && n.search.contacts || it && s.search.contacts)) }
        p.searchMedia?.let { n = n.copy(search = n.search.copy(media = it && s.search.media)) }
        p.searchHistory?.let { n = n.copy(search = n.search.copy(history = it)) }
        // A profile without its own hidden list hides nothing (v2.1.1 fix: it used to inherit the previous profile's list).
        return n.copy(profiles = n.profiles.copy(active = id, hiddenCategories = p.hiddenCategories ?: emptyList()))
    }

    /** Leaves the profile; restores visibility of hidden categories, keeps other settings. */
    fun clear(s: LauncherSettings) = s.copy(profiles = s.profiles.copy(active = null, hiddenCategories = emptyList()))

    /** Rule-based activation (night window, charging). Returns the profile that should be active, or null. */
    fun desired(s: LauncherSettings, hour: Int, charging: Boolean): ProfileId? {
        val pr = s.profiles
        val night = pr.nightProfile?.takeIf {
            if (pr.nightStartHour <= pr.nightEndHour) hour in pr.nightStartHour until pr.nightEndHour
            else hour >= pr.nightStartHour || hour < pr.nightEndHour
        }
        return night ?: pr.chargingProfile?.takeIf { charging }
    }
}
