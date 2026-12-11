package com.crimson.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import com.crimson.launcher.domain.ShortcutEntry
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.Categorizer
import com.crimson.launcher.domain.CategoryHint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Installed launchable apps via LauncherApps. Updates are push-based through
 * LauncherApps.Callback — no polling and no background service.
 */
class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val infos = ConcurrentHashMap<String, LauncherActivityInfo>()
    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()
    private var loadJob: Job? = null
    var onPackagesChanged: ((Set<String>) -> Unit)? = null

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) = changed(packageName)
        override fun onPackageAdded(packageName: String?, user: UserHandle?) = changed(packageName)
        override fun onPackageChanged(packageName: String?, user: UserHandle?) = changed(packageName)
        override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) =
            changed(*(packageNames ?: emptyArray()))
        override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) =
            changed(*(packageNames ?: emptyArray()))
    }

    init {
        runCatching { launcherApps.registerCallback(callback, Handler(Looper.getMainLooper())) }
        refresh()
    }

    private fun changed(vararg packages: String?) {
        onPackagesChanged?.invoke(packages.filterNotNull().toSet())
        refresh()
    }

    fun refresh() {
        loadJob?.cancel()
        loadJob = scope.launch { load() }
    }

    private val userManager = context.getSystemService(android.os.UserManager::class.java)
    private val users = ConcurrentHashMap<Long, UserHandle>()

    /** Personal profile + any work/managed profile visible to the launcher. */
    private fun profiles(): List<UserHandle> =
        runCatching { launcherApps.profiles }.getOrNull()?.takeIf { it.isNotEmpty() } ?: listOf(Process.myUserHandle())

    private fun serial(u: UserHandle): Long =
        if (u == Process.myUserHandle()) 0L else runCatching { userManager?.getSerialNumberForUser(u) ?: -1L }.getOrDefault(-1L)

    private fun load() {
        val map = HashMap<String, LauncherActivityInfo>()
        val installTimes = HashMap<String, Long>()
        val pm = context.packageManager
        val entries = profiles().flatMap { user ->
            val ser = serial(user)
            users[ser] = user
            val list = runCatching { launcherApps.getActivityList(null, user) }.getOrDefault(emptyList())
            list.mapNotNull { info ->
                val cn = info.componentName
                if (cn.packageName == context.packageName && ser == 0L) return@mapNotNull null
                val key = cn.flattenToString() + if (ser != 0L) "#u$ser" else ""
                if (map.containsKey(key)) return@mapNotNull null
                map[key] = info
                val label = runCatching { info.label?.toString() }.getOrNull()?.takeIf { it.isNotBlank() } ?: cn.packageName
                val ai = info.applicationInfo
                val installed = installTimes.getOrPut(cn.packageName) {
                    runCatching { pm.getPackageInfo(cn.packageName, 0).firstInstallTime }.getOrDefault(info.firstInstallTime)
                }
                AppEntry(
                    key = key,
                    label = label,
                    packageName = cn.packageName,
                    className = cn.className,
                    category = Categorizer.categorize(label, cn.packageName, hint(ai), (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0),
                    installTime = installed,
                    userSerial = ser,
                )
            }
        }.sortedBy { it.label.lowercase() }
        infos.clear()
        infos.putAll(map)
        _apps.value = entries
    }

    private fun hint(ai: ApplicationInfo): CategoryHint = when (ai.category) {
        ApplicationInfo.CATEGORY_GAME -> CategoryHint.GAME
        ApplicationInfo.CATEGORY_AUDIO -> CategoryHint.AUDIO
        ApplicationInfo.CATEGORY_VIDEO -> CategoryHint.VIDEO
        ApplicationInfo.CATEGORY_IMAGE -> CategoryHint.IMAGE
        ApplicationInfo.CATEGORY_SOCIAL -> CategoryHint.SOCIAL
        ApplicationInfo.CATEGORY_NEWS -> CategoryHint.NEWS
        ApplicationInfo.CATEGORY_MAPS -> CategoryHint.MAPS
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> CategoryHint.PRODUCTIVITY
        ApplicationInfo.CATEGORY_ACCESSIBILITY -> CategoryHint.ACCESSIBILITY
        else -> CategoryHint.NONE
    }

    fun userFor(app: AppEntry): UserHandle = users[app.userSerial] ?: Process.myUserHandle()

    fun info(key: String): LauncherActivityInfo? = infos[key]

    fun launch(app: AppEntry, bounds: Rect? = null): Boolean = runCatching {
        launcherApps.startMainActivity(ComponentName(app.packageName, app.className), userFor(app), bounds, null)
        true
    }.getOrDefault(false)

    // ---------- App shortcuts (requires being the default launcher) ----------

    fun canReadShortcuts(): Boolean = runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)

    private val shortcutCache = ConcurrentHashMap<String, ShortcutInfo>()

    fun shortcuts(packageName: String): List<ShortcutEntry> {
        if (!canReadShortcuts()) return emptyList()
        val q = LauncherApps.ShortcutQuery()
            .setPackage(packageName)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        val list = runCatching { launcherApps.getShortcuts(q, Process.myUserHandle()) }.getOrNull().orEmpty()
        return list.filter { it.isEnabled }.sortedBy { it.rank }.take(8).map { si ->
            val id = "${si.`package`}/${si.id}"
            shortcutCache[id] = si
            ShortcutEntry(id, si.`package`, (si.shortLabel ?: si.longLabel ?: si.id).toString())
        }
    }

    /** All shortcuts across apps (for search). Cheap enough to call per query batch; cached. */
    fun allShortcuts(apps: List<AppEntry>): List<ShortcutEntry> {
        if (!canReadShortcuts()) return emptyList()
        return apps.map { it.packageName }.distinct().flatMap { shortcuts(it) }
    }

    fun startShortcut(entry: ShortcutEntry): Boolean = runCatching {
        val si = shortcutCache[entry.id] ?: return false
        launcherApps.startShortcut(si, null, null)
        true
    }.getOrDefault(false)

    fun openAppInfo(app: AppEntry): Boolean = runCatching {
        launcherApps.startAppDetailsActivity(ComponentName(app.packageName, app.className), userFor(app), null, null)
        true
    }.getOrDefault(false)
}
