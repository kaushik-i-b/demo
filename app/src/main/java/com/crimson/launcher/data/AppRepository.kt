package com.crimson.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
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

    private fun load() {
        val list = runCatching { launcherApps.getActivityList(null, Process.myUserHandle()) }.getOrDefault(emptyList())
        val map = HashMap<String, LauncherActivityInfo>()
        val entries = list.asSequence()
            .filter { it.componentName.packageName != context.packageName }
            .mapNotNull { info ->
                val cn = info.componentName
                val key = cn.flattenToString()
                if (map.containsKey(key)) return@mapNotNull null
                map[key] = info
                val label = runCatching { info.label?.toString() }.getOrNull()?.takeIf { it.isNotBlank() } ?: cn.packageName
                val ai = info.applicationInfo
                AppEntry(
                    key = key,
                    label = label,
                    packageName = cn.packageName,
                    className = cn.className,
                    category = Categorizer.categorize(label, cn.packageName, hint(ai), (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0),
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
        infos.clear()
        infos.putAll(map)
        _apps.value = entries
    }

    private fun hint(ai: ApplicationInfo): CategoryHint = when (ai.category) {
        ApplicationInfo.CATEGORY_GAME -> CategoryHint.GAME
        ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_IMAGE -> CategoryHint.MEDIA
        ApplicationInfo.CATEGORY_SOCIAL, ApplicationInfo.CATEGORY_NEWS -> CategoryHint.SOCIAL
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> CategoryHint.PRODUCTIVITY
        ApplicationInfo.CATEGORY_MAPS, ApplicationInfo.CATEGORY_ACCESSIBILITY -> CategoryHint.TOOLS
        else -> CategoryHint.NONE
    }

    fun info(key: String): LauncherActivityInfo? = infos[key]

    fun launch(app: AppEntry, bounds: Rect? = null): Boolean = runCatching {
        launcherApps.startMainActivity(ComponentName(app.packageName, app.className), Process.myUserHandle(), bounds, null)
        true
    }.getOrDefault(false)

    fun openAppInfo(app: AppEntry): Boolean = runCatching {
        launcherApps.startAppDetailsActivity(ComponentName(app.packageName, app.className), Process.myUserHandle(), null, null)
        true
    }.getOrDefault(false)
}
