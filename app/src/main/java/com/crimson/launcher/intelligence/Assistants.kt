package com.crimson.launcher.intelligence

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.crimson.launcher.MainActivity
import com.crimson.launcher.domain.AssistantProvider

/**
 * Launches external AI assistants using only public mechanisms: the app's launcher intent,
 * or Android's own ACTION_VOICE_COMMAND / ACTION_ASSIST. No private activities, no fake
 * voice deep links. Installation is checked at runtime.
 */
object Assistants {
    const val ACTION_CRIMSON_ASSIST = "com.crimson.launcher.action.ASSIST"

    enum class Result { OK, NOT_INSTALLED, FAILED }

    fun isAvailable(context: Context, p: AssistantProvider): Boolean = when (p) {
        AssistantProvider.CRIMSON_LOCAL -> true
        AssistantProvider.ANDROID_DEFAULT -> androidAssistIntent(context) != null
        else -> p.packageName?.let { pkg -> context.packageManager.getLaunchIntentForPackage(pkg) != null } == true
    }

    fun installed(context: Context): List<AssistantProvider> = AssistantProvider.entries.filter { isAvailable(context, it) }

    private fun androidAssistIntent(context: Context): Intent? {
        val pm = context.packageManager
        return listOf(Intent(Intent.ACTION_VOICE_COMMAND), Intent(Intent.ACTION_ASSIST))
            .firstOrNull { i ->
                val r = runCatching { pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY) }.getOrNull()
                r != null && r.activityInfo?.packageName != context.packageName
            }
    }

    fun intentFor(context: Context, p: AssistantProvider): Intent? = when (p) {
        AssistantProvider.CRIMSON_LOCAL -> Intent(context, MainActivity::class.java).setAction(ACTION_CRIMSON_ASSIST)
        AssistantProvider.ANDROID_DEFAULT -> androidAssistIntent(context)
        else -> p.packageName?.let { context.packageManager.getLaunchIntentForPackage(it) }
    }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun launch(context: Context, p: AssistantProvider): Result {
        val i = intentFor(context, p) ?: return Result.NOT_INSTALLED
        return try { context.startActivity(i); Result.OK } catch (e: ActivityNotFoundException) { Result.FAILED } catch (e: SecurityException) { Result.FAILED }
    }

    /** ChatGPT exposes no public "start in voice" intent; this hint is shown instead of a fake link. */
    const val CHATGPT_VOICE_HINT = "TIP: FOR HANDS-FREE USE, CHECK CHATGPT'S SETTINGS FOR A VOICE / START-IN-VOICE OPTION (IF YOUR VERSION HAS ONE)"
}
