package com.crimson.launcher.launcher

import android.app.Activity
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.Process
import android.provider.Settings

/** Optional Usage access (special permission granted by the user in Android Settings). */
object UsageAccess {
    fun granted(context: Context): Boolean = runCatching {
        val ops = context.getSystemService(AppOpsManager::class.java)
        ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun request(context: Context) = runCatching {
        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** package -> total foreground ms over the last [days]. Read on demand only (drawer open). */
    fun foregroundTimes(context: Context, days: Int): Map<String, Long> {
        if (!granted(context)) return emptyMap()
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return emptyMap()
        val end = System.currentTimeMillis()
        return runCatching {
            usm.queryAndAggregateUsageStats(end - days * 86_400_000L, end).mapValues { it.value.totalTimeInForeground }
        }.getOrDefault(emptyMap())
    }
}

/**
 * Unlock for Crimson's private folder via the platform BiometricPrompt (biometric or screen lock).
 * This only hides apps inside Crimson; it is not a system-level app lock.
 */
object PrivateAuth {
    fun authenticate(activity: Activity, onResult: (Boolean, String?) -> Unit) {
        val km = activity.getSystemService(KeyguardManager::class.java)
        if (km?.isDeviceSecure != true) { onResult(false, "SET A SCREEN LOCK FIRST TO PROTECT THE PRIVATE FOLDER"); return }
        try {
            val b = BiometricPrompt.Builder(activity)
                .setTitle("Unlock private folder")
                .setSubtitle("Apps hidden inside Crimson")
            if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            else @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
            b.build().authenticate(CancellationSignal(), activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = onResult(true, null)
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) = onResult(false, errString?.toString()?.uppercase())
            })
        } catch (e: Exception) { onResult(false, "AUTHENTICATION UNAVAILABLE") }
    }
}
