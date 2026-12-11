package com.crimson.launcher.domain

/** A drawer section: built-in or custom category with its apps. */
data class DrawerSection(val id: String, val title: String, val apps: List<AppEntry>, val custom: Boolean)

/** Pure drawer logic (unit-tested): category resolution, ordering, renames, private apps. */
object DrawerModel {
    const val CUSTOM_PREFIX = "c:"

    fun validIds(d: DrawerSettings): Set<String> =
        AppCategory.visible.map { it.name }.filter { it !in d.deleted }.toSet() + d.custom.map { CUSTOM_PREFIX + it.id }

    /** User override → automatic category (canonicalised) → UNCATEGORIZED if that category was deleted. */
    fun categoryOf(app: AppEntry, d: DrawerSettings): String {
        val ids = validIds(d)
        d.overrides[app.key]?.let { if (it in ids) return it }
        val auto = app.category.canonical.name
        return if (auto in ids) auto else AppCategory.UNCATEGORIZED.name
    }

    fun title(id: String, d: DrawerSettings): String =
        d.renames[id] ?: d.custom.firstOrNull { CUSTOM_PREFIX + it.id == id }?.name
        ?: runCatching { AppCategory.valueOf(id).title }.getOrDefault(id)

    /** Display order: user order first, then remaining built-ins, then remaining custom categories. */
    fun order(d: DrawerSettings): List<String> {
        val ids = validIds(d)
        val builtIns = AppCategory.visible.map { it.name }.filter { it in ids }
        val customs = d.custom.map { CUSTOM_PREFIX + it.id }
        return (d.categoryOrder.filter { it in ids } + builtIns + customs).distinct()
    }

    fun sections(apps: List<AppEntry>, d: DrawerSettings, includeEmptyCustom: Boolean = false): List<DrawerSection> {
        val grouped = apps.groupBy { categoryOf(it, d) }
        return order(d).mapNotNull { id ->
            val list = grouped[id].orEmpty().sortedBy { it.label.lowercase() }
            val custom = id.startsWith(CUSTOM_PREFIX)
            if (list.isEmpty() && !(custom && includeEmptyCustom)) null else DrawerSection(id, title(id, d), list, custom)
        }
    }

    fun move(d: DrawerSettings, id: String, delta: Int): DrawerSettings = d.copy(categoryOrder = order(d).move(id, delta))

    fun assign(d: DrawerSettings, appKey: String, categoryId: String?): DrawerSettings =
        d.copy(overrides = if (categoryId == null) d.overrides - appKey else d.overrides + (appKey to categoryId))

    fun rename(d: DrawerSettings, id: String, name: String): DrawerSettings {
        val n = name.trim().take(24).uppercase()
        return if (id.startsWith(CUSTOM_PREFIX)) d.copy(custom = d.custom.map { if (CUSTOM_PREFIX + it.id == id) it.copy(name = n) else it })
        else d.copy(renames = if (n.isBlank()) d.renames - id else d.renames + (id to n))
    }

    fun create(d: DrawerSettings, name: String, newId: String): DrawerSettings =
        d.copy(custom = d.custom + CustomCategory(newId, name.trim().ifBlank { "NEW" }.take(24).uppercase()))

    /** Deleting returns its apps to automatic classification (custom) or to UNCATEGORIZED (built-in). */
    fun delete(d: DrawerSettings, id: String): DrawerSettings = when {
        id == AppCategory.UNCATEGORIZED.name -> d
        id.startsWith(CUSTOM_PREFIX) -> d.copy(custom = d.custom.filter { CUSTOM_PREFIX + it.id != id }, overrides = d.overrides.filterValues { it != id }, categoryOrder = d.categoryOrder - id)
        else -> d.copy(deleted = (d.deleted + id).distinct(), overrides = d.overrides.filterValues { it != id }, renames = d.renames - id)
    }

    fun restoreBuiltIns(d: DrawerSettings): DrawerSettings = d.copy(deleted = emptyList(), renames = emptyMap())

    fun recentlyInstalled(apps: List<AppEntry>, now: Long, days: Int = 14, limit: Int = 8): List<AppEntry> =
        apps.filter { it.installTime > 0 && now - it.installTime < days * 86_400_000L }.sortedByDescending { it.installTime }.take(limit)

    /** First-letter index for fast scrolling ("#" for digits/symbols). */
    fun letterOf(label: String): Char = label.trim().firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' } ?: '#'
}
