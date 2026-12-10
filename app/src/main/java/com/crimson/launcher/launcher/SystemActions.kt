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
