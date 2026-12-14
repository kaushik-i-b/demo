package com.crimson.launcher.domain

/**
 * Why an installed app is (not) shown. Every app Android reports as launchable is either shown or has
 * exactly one visible reason here — nothing disappears silently.
 */
object Visibility {
    enum class Reason(val title: String) { HIDDEN_BY_YOU("HIDDEN BY YOU"), PROFILE("HIDDEN BY PROFILE"), PRIVATE("IN PRIVATE FOLDER") }

    data class Report(
        val total: Int,
        val shown: Int,
        val hidden: Map<Reason, List<AppEntry>>,
        val profile: ProfileId?,
        val profileCategories: List<AppCategory>,
    ) {
        val hiddenCount get() = hidden.values.sumOf { it.size }
    }

    fun reasonOf(a: AppEntry, s: LauncherSettings): Reason? = when {
        s.appOverrides[a.key]?.hidden == true -> Reason.HIDDEN_BY_YOU
        a.key in s.drawer.privateApps -> Reason.PRIVATE
        a.category.canonical in s.profiles.hiddenCategories.map { it.canonical } -> Reason.PROFILE
        else -> null
    }

    fun report(all: List<AppEntry>, s: LauncherSettings): Report {
        val byReason = all.mapNotNull { a -> reasonOf(a, s)?.let { it to a } }.groupBy({ it.first }, { it.second })
        return Report(all.size, all.size - byReason.values.sumOf { it.size }, byReason, s.profiles.active,
            s.profiles.hiddenCategories.map { it.canonical }.distinct())
    }
}
