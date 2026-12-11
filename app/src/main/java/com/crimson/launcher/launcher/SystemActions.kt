package com.crimson.launcher.launcher

import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.MAX_DOCK

/** Intents for system actions. Every call is guarded: missing apps never crash the launcher. */
object SystemActions {

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }

    fun camera(context: Context) = start(context, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))

    fun systemSettings(context: Context) = start(context, Intent(Settings.ACTION_SETTINGS))

    fun calculator(context: Context) =
        start(context, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))

    /** Opens the "default home app" chooser — also how the user switches back to Nothing Launcher. */
    fun homeSettings(context: Context): Boolean = start(context, Intent(Settings.ACTION_HOME_SETTINGS)) ||
        start(context, Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) ||
        start(context, Intent(Settings.ACTION_SETTINGS))

    fun open(context: Context, intent: Intent): Boolean = start(context, intent)

    /** A system screen Crimson can open, with the name of the app that will actually handle it. */
    data class SystemScreen(val intent: Intent, val appLabel: String)

    private fun resolve(context: Context, intent: Intent): SystemScreen? = runCatching {
        val pm = context.packageManager
        val ri = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .filter { it.activityInfo.packageName != context.packageName }
            .sortedByDescending { (it.activityInfo.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 }
            .firstOrNull() ?: return null
        SystemScreen(Intent(intent).setClassName(ri.activityInfo.packageName, ri.activityInfo.name), ri.loadLabel(pm).toString())
    }.getOrNull()

    /** The system "Wallpaper & style" editor (where Android/Nothing OS customise lock-screen clocks, if supported). */
    fun wallpaperAndStyle(context: Context): SystemScreen? = resolve(context, Intent(Intent.ACTION_SET_WALLPAPER))

    /** Lock screen settings, falling back to security settings, then the main Settings page. */
    fun lockScreenSettings(context: Context): SystemScreen? =
        listOf("android.settings.LOCK_SCREEN_SETTINGS", Settings.ACTION_SECURITY_SETTINGS, Settings.ACTION_SETTINGS)
            .firstNotNullOfOrNull { resolve(context, Intent(it)) }

    fun settingsPage(context: Context, action: String): Boolean = start(context, Intent(action)) || systemSettings(context)

    /** Opens the dialer with the emergency number pre-filled; the user presses call. */
    fun emergencyDialer(context: Context): Boolean = start(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:112")))

    fun batterySaverSettings(context: Context): Boolean =
        start(context, Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) || settingsPage(context, Intent.ACTION_POWER_USAGE_SUMMARY)

    fun notificationAccessSettings(context: Context): Boolean {
        val cn = android.content.ComponentName(context, com.crimson.launcher.notifications.CrimsonNotificationListener::class.java)
        return (android.os.Build.VERSION.SDK_INT >= 30 && start(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, cn.flattenToString()))) ||
            start(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    fun appDetails(context: Context, pkg: String): Boolean =
        start(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))

    private fun resolveKey(context: Context, apps: List<AppEntry>, intent: Intent): String? {
        val pm = context.packageManager
        val byPackage = apps.groupBy { it.packageName }
        val default = runCatching { pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName }.getOrNull()
        val pkg = if (default != null && default != "android" && byPackage.containsKey(default)) default
        else runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList()).map { it.activityInfo.packageName }.firstOrNull { byPackage.containsKey(it) }
        return pkg?.let { byPackage[it]?.firstOrNull()?.key }
    }

    fun calendarPackage(context: Context, apps: List<AppEntry>): String? =
        resolveKey(context, apps, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR))?.substringBefore('/')

    /** Ultra defaults: phone, messages, contacts, WhatsApp, settings — whatever is actually installed. */
    fun suggestEssentials(context: Context, apps: List<AppEntry>): List<String> {
        val keys = LinkedHashSet<String>()
        resolveKey(context, apps, Intent(Intent.ACTION_DIAL))?.let { keys += it }
        (resolveKey(context, apps, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING))
            ?: resolveKey(context, apps, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))))?.let { keys += it }
        resolveKey(context, apps, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS))?.let { keys += it }
        apps.firstOrNull { it.packageName == "com.whatsapp" || it.packageName == "com.whatsapp.w4b" }?.let { keys += it.key }
        apps.firstOrNull { it.packageName == "com.android.settings" }?.let { keys += it.key }
            ?: resolveKey(context, apps, Intent(Settings.ACTION_SETTINGS))?.let { keys += it }
        return keys.toList()
    }

    fun isDefaultHome(context: Context): Boolean = runCatching {
        context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true
    }.getOrDefault(false)

    /**
     * First-run dock: resolves the user's actual default dialer, messaging, browser and camera
     * apps plus the first installed AI assistant. Nothing is assumed to be installed.
     */
    fun suggestDock(context: Context, apps: List<AppEntry>): List<String> {
        val pm = context.packageManager
        val byPackage = apps.groupBy { it.packageName }
        fun resolvePkg(intent: Intent): String? {
            val default = runCatching { pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName }.getOrNull()
            if (default != null && default != "android" && byPackage.containsKey(default)) return default
            return runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
                .map { it.activityInfo.packageName }.firstOrNull { byPackage.containsKey(it) }
        }
        val candidates = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        )
        val pkgs = LinkedHashSet<String>()
        for (intent in candidates) {
            if (intent.action == Intent.ACTION_SENDTO && pkgs.size >= 2) continue
            resolvePkg(intent)?.let { pkgs += it }
        }
        val ai = listOf(
            "com.anthropic.claude", "com.google.android.apps.bard", "com.openai.chatgpt",
            "ai.perplexity.app.android", "com.microsoft.copilot", "com.google.android.apps.googleassistant",
        ).firstOrNull { byPackage.containsKey(it) }
        ai?.let { pkgs += it }
        return pkgs.mapNotNull { byPackage[it]?.firstOrNull()?.key }.distinct().take(MAX_DOCK)
    }
}
