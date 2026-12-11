package com.crimson.launcher.widgets

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Native widget hosting with the platform's own bind / configure flows.
 * The host listens for updates only while Crimson is in the foreground (startListening/stopListening),
 * so Crimson itself does no widget work when invisible. Third-party providers may still run their own
 * background updates — that is outside a launcher's control.
 */
class WidgetHostManager(private val context: Context) {
    val manager: AppWidgetManager = AppWidgetManager.getInstance(context)
    val host = AppWidgetHost(context, HOST_ID)
    private var listening = false
    val isListening: Boolean get() = listening

    /** Widget waiting for bind/configure result. */
    data class Pending(val appWidgetId: Int, val provider: ComponentName, val page: Int)
    val pending = MutableStateFlow<Pending?>(null)
    /** Completed placement consumed by the ViewModel. */
    val placed = MutableStateFlow<Pending?>(null)

    fun providers(): List<AppWidgetProviderInfo> = runCatching { manager.installedProviders }.getOrDefault(emptyList())
        .sortedBy { it.loadLabel(context.packageManager).lowercase() }

    fun label(info: AppWidgetProviderInfo): String = info.loadLabel(context.packageManager)
    fun appLabel(info: AppWidgetProviderInfo): String = runCatching {
        context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(info.provider.packageName, 0)).toString()
    }.getOrDefault(info.provider.packageName)

    fun info(id: Int): AppWidgetProviderInfo? = runCatching { manager.getAppWidgetInfo(id) }.getOrNull()

    fun startListening() { if (!listening) runCatching { host.startListening(); listening = true } }
    fun stopListening() { if (listening) runCatching { host.stopListening(); listening = false } }

    fun createView(ctx: Context, id: Int): AppWidgetHostView? = info(id)?.let { runCatching { host.createView(ctx, id, it) }.getOrNull() }

    fun delete(id: Int) { runCatching { host.deleteAppWidgetId(id) } }

    /** Size hint for the provider, in dp. */
    fun updateSize(id: Int, widthDp: Int, heightDp: Int) = runCatching {
        val o = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp)
        }
        manager.updateAppWidgetOptions(id, o)
    }

    /** Step 1: allocate + bind (asks the user if needed). */
    @Suppress("DEPRECATION")
    fun begin(activity: Activity, provider: AppWidgetProviderInfo, page: Int) {
        val id = runCatching { host.allocateAppWidgetId() }.getOrNull() ?: return
        val p = Pending(id, provider.provider, page)
        pending.value = p
        if (runCatching { manager.bindAppWidgetIdIfAllowed(id, provider.provider) }.getOrDefault(false)) {
            configureOrPlace(activity, p)
        } else {
            val i = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.provider)
            runCatching { activity.startActivityForResult(i, REQ_BIND) }.onFailure { cancelPending() }
        }
    }

    /** Step 2: run the provider's configuration activity when it has one. */
    private fun configureOrPlace(activity: Activity, p: Pending) {
        val info = info(p.appWidgetId)
        if (info?.configure != null) {
            runCatching { host.startAppWidgetConfigureActivityForResult(activity, p.appWidgetId, 0, REQ_CONFIGURE, null) }
                .onFailure { place(p) }
        } else place(p)
    }

    private fun place(p: Pending) { pending.value = null; placed.value = p }

    private fun cancelPending() { pending.value?.let { delete(it.appWidgetId) }; pending.value = null }

    fun onActivityResult(activity: Activity, requestCode: Int, resultCode: Int) {
        val p = pending.value ?: return
        when (requestCode) {
            REQ_BIND -> if (resultCode == Activity.RESULT_OK) configureOrPlace(activity, p) else cancelPending()
            REQ_CONFIGURE -> if (resultCode == Activity.RESULT_OK) place(p) else cancelPending()
        }
    }

    companion object {
        const val HOST_ID = 0x0C12
        const val REQ_BIND = 0x0C21
        const val REQ_CONFIGURE = 0x0C22
    }
}
