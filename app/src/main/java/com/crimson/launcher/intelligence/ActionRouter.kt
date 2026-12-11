package com.crimson.launcher.intelligence

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import com.crimson.launcher.commands.CommandAction
import com.crimson.launcher.commands.SettingsPage
import com.crimson.launcher.domain.AssistantProvider
import com.crimson.launcher.search.Ranking
import com.crimson.launcher.search.SearchPermissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the UI should do after an action ran. */
sealed interface UiDirective {
    data object Home : UiDirective
    data object Stay : UiDirective
    data class Search(val query: String) : UiDirective
    data class Panel(val name: String) : UiDirective
}

data class Contact(val name: String, val number: String)

/** A sensitive action waiting for the user's explicit confirmation. */
data class PendingConfirm(val title: String, val detail: String, val run: () -> Unit)

/**
 * Pipeline: request → IntentParser (deterministic) → entity resolution (here) → permission check →
 * confirmation for sensitive actions → execution → spoken/visible result.
 */
object ActionRouter {

    suspend fun resolveContact(context: Context, name: String): Contact? = withContext(Dispatchers.IO) {
        if (!SearchPermissions.contacts(context)) return@withContext null
        val uri = Uri.withAppendedPath(ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, Uri.encode(name))
        val proj = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY, ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.IS_PRIMARY)
        runCatching {
            context.contentResolver.query(uri, proj, null, null, null)?.use { c ->
                val all = buildList { while (c.moveToNext()) { val n = c.getString(0) ?: continue; val num = c.getString(1) ?: continue; add(Triple(n, num, c.getInt(2) == 1)) } }
                all.maxByOrNull { (n, _, primary) -> Ranking.score(name, n) + if (primary) 0.05f else 0f }?.let { Contact(it.first, it.second) }
            }
        }.getOrNull()
    }

    fun settingsAction(p: SettingsPage): String = when (p) {
        SettingsPage.WIFI -> Settings.ACTION_WIFI_SETTINGS
        SettingsPage.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
        SettingsPage.DISPLAY -> Settings.ACTION_DISPLAY_SETTINGS
        SettingsPage.SOUND -> Settings.ACTION_SOUND_SETTINGS
        SettingsPage.BATTERY -> Intent.ACTION_POWER_USAGE_SUMMARY
        SettingsPage.LOCATION -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
        SettingsPage.NOTIFICATIONS -> "android.settings.NOTIFICATION_SETTINGS"
        SettingsPage.APPS -> Settings.ACTION_APPLICATION_SETTINGS
        SettingsPage.STORAGE -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
        SettingsPage.DATA -> Settings.ACTION_DATA_USAGE_SETTINGS
        SettingsPage.HOTSPOT -> Settings.ACTION_WIRELESS_SETTINGS
        SettingsPage.DND -> "android.settings.ZEN_MODE_SETTINGS"
    }

    fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (e: ActivityNotFoundException) { false } catch (e: SecurityException) { false }

    fun timer(context: Context, seconds: Int?): Boolean =
        if (seconds == null) start(context, Intent(AlarmClock.ACTION_SHOW_TIMERS))
        else start(context, Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, seconds).putExtra(AlarmClock.EXTRA_SKIP_UI, false).putExtra(AlarmClock.EXTRA_MESSAGE, "Crimson"))

    /**
     * Sends a prompt to an assistant app through Android's standard share (ACTION_SEND) mechanism.
     * Falls back to simply opening the app when it doesn't accept shared text.
     */
    fun askAssistant(context: Context, p: AssistantProvider, prompt: String?): Boolean {
        val pkg = p.packageName
        if (prompt != null && pkg != null) {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, prompt).setPackage(pkg)
            if (send.resolveActivity(context.packageManager) != null && start(context, send)) return true
        }
        return Assistants.launch(context, p) == Assistants.Result.OK
    }

    fun dial(context: Context, number: String) = start(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))))
    fun sms(context: Context, number: String) = start(context, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))))

}
