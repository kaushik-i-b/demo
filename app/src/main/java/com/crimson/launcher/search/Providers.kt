package com.crimson.launcher.search

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.crimson.launcher.commands.CommandEngine
import com.crimson.launcher.commands.CommandContext
import com.crimson.launcher.data.AppRepository
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.ShortcutEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

fun Context.granted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

object SearchPermissions {
    fun contacts(c: Context) = c.granted(Manifest.permission.READ_CONTACTS)
    fun calendar(c: Context) = c.granted(Manifest.permission.READ_CALENDAR)
    fun mediaPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    fun media(c: Context) = when {
        Build.VERSION.SDK_INT >= 34 -> c.granted(Manifest.permission.READ_MEDIA_IMAGES) || c.granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> c.granted(Manifest.permission.READ_MEDIA_IMAGES)
        else -> c.granted(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

private fun score(q: String, vararg texts: String?): Float =
    Ranking.expand(q).maxOf { qq -> texts.filterNotNull().maxOfOrNull { Ranking.score(qq, it) } ?: 0f }

class AppsProvider(private val apps: () -> List<AppEntry>) : SearchProvider {
    override val kind = ResultKind.APP
    override suspend fun search(query: String, limit: Int) = apps().mapNotNull { a ->
        val s = maxOf(score(query, a.label), if (a.packageName.contains(Ranking.normalize(query).replace(" ", ""))) 0.3f else 0f)
        if (s > 0f) SearchResult("app:${a.key}", kind, a.label, a.category.title, s, Payload.App(a)) else null
    }.sortedByDescending { it.score }.take(limit)
}

/** App shortcuts (incl. WhatsApp's own conversation shortcuts) — only when Crimson is the default launcher. */
class ShortcutsProvider(private val repo: AppRepository, private val apps: () -> List<AppEntry>) : SearchProvider {
    override val kind = ResultKind.SHORTCUT
    @Volatile private var cache: List<ShortcutEntry>? = null
    @Volatile private var cachedAt = 0L
    fun invalidate() { cache = null }
    override suspend fun search(query: String, limit: Int): List<SearchResult> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val list = cache?.takeIf { now - cachedAt < 120_000 } ?: repo.allShortcuts(apps()).also { cache = it; cachedAt = now }
        val labels = apps().associate { it.packageName to it.label }
        list.mapNotNull { sc ->
            val s = score(query, sc.label)
            if (s > 0f) SearchResult("sc:${sc.id}", kind, sc.label, labels[sc.packageName] ?: sc.packageName, s, Payload.Shortcut(sc)) else null
        }.sortedByDescending { it.score }.take(limit)
    }
}

class ContactsProvider(private val context: Context, private val whatsappInstalled: () -> Boolean) : SearchProvider {
    override val kind = ResultKind.CONTACT
    override suspend fun search(query: String, limit: Int): List<SearchResult> = withContext(Dispatchers.IO) {
        if (!SearchPermissions.contacts(context) || query.isBlank()) return@withContext emptyList()
        val uri = Uri.withAppendedPath(ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, Uri.encode(query.trim()))
        val proj = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
        )
        val out = LinkedHashMap<Long, SearchResult>()
        val wa = whatsappInstalled()
        runCatching {
            context.contentResolver.query(uri, proj, null, null, null)?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    val id = c.getLong(0)
                    if (out.containsKey(id)) continue
                    val name = c.getString(1) ?: continue
                    val number = c.getString(2)
                    val lookup = c.getString(3)?.let { ContactsContract.Contacts.getLookupUri(id, it) }
                    out[id] = SearchResult("ct:$id", kind, name, number ?: "", score(query, name).coerceAtLeast(0.5f), Payload.Contact(name, number, lookup, wa && number != null))
                }
            }
        }
        out.values.toList()
    }
}

/** Photos/videos matched by file name, album (bucket) or folder path. No face or content analysis. */
class MediaProvider(private val context: Context) : SearchProvider {
    override val kind = ResultKind.MEDIA
    override suspend fun search(query: String, limit: Int): List<SearchResult> = withContext(Dispatchers.IO) {
        if (!SearchPermissions.media(context) || query.isBlank()) return@withContext emptyList()
        val term = Ranking.normalize(query).removePrefix("photos ").removePrefix("photo ").removePrefix("from ").removePrefix("videos ").trim()
        if (term.length < 2) return@withContext emptyList()
        val like = "%${term.replace("%", "").replace("_", "")}%"
        listOf(MediaStore.Images.Media.EXTERNAL_CONTENT_URI to false, MediaStore.Video.Media.EXTERNAL_CONTENT_URI to true).flatMap { (base, video) ->
            val proj = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.BUCKET_DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.DATE_ADDED)
            val args = Bundle().apply {
                putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? OR ${MediaStore.MediaColumns.BUCKET_DISPLAY_NAME} LIKE ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?")
                putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(like, like, like))
                putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${MediaStore.MediaColumns.DATE_ADDED} DESC")
                putInt(android.content.ContentResolver.QUERY_ARG_LIMIT, limit)
            }
            runCatching {
                context.contentResolver.query(base, proj, args, null)?.use { c ->
                    buildList {
                        while (c.moveToNext()) {
                            val id = c.getLong(0)
                            val name = c.getString(1) ?: "item"
                            val bucket = c.getString(2)
                            val u = ContentUris.withAppendedId(base, id)
                            add(SearchResult("md:$u", kind, bucket ?: name, (if (video) "VIDEO · " else "PHOTO · ") + name, score(term, bucket, name).coerceAtLeast(0.45f), Payload.Media(u, c.getString(3), video)))
                        }
                    }
                }
            }.getOrNull().orEmpty()
        }.sortedByDescending { it.score }.take(limit)
    }
}

class DocumentsProvider(private val db: SearchDb) : SearchProvider {
    override val kind = ResultKind.DOCUMENT
    override suspend fun search(query: String, limit: Int): List<SearchResult> = withContext(Dispatchers.IO) {
        Ranking.expand(query).flatMap { q -> db.searchDocs(q, limit) }.distinctBy { it.uri }.map { d ->
            val display = d.name
            SearchResult("doc:${d.uri}", kind, display, d.folder.uppercase(), score(query, display).coerceAtLeast(0.5f), Payload.Document(Uri.parse(d.uri), d.mime?.ifBlank { null }))
        }.take(limit)
    }
}

class CalendarProvider(private val context: Context) : SearchProvider {
    override val kind = ResultKind.CALENDAR
    override suspend fun search(query: String, limit: Int): List<SearchResult> = withContext(Dispatchers.IO) {
        if (!SearchPermissions.calendar(context) || query.isBlank()) return@withContext emptyList()
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val b = CalendarContract.Instances.CONTENT_SEARCH_URI.buildUpon()
        ContentUris.appendId(b, now - 30 * day); ContentUris.appendId(b, now + 365 * day)
        b.appendPath(query.trim())
        val proj = arrayOf(CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.EVENT_LOCATION)
        val df = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        runCatching {
            context.contentResolver.query(b.build(), proj, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                buildList {
                    while (c.moveToNext() && size < limit) {
                        val title = c.getString(1) ?: continue
                        val begin = c.getLong(2)
                        val where = c.getString(3)?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
                        val upcoming = if (begin >= now) 0.08f else 0f
                        add(SearchResult("cal:${c.getLong(0)}:$begin", kind, title, df.format(Date(begin)) + where, score(query, title, where).coerceAtLeast(0.45f) + upcoming, Payload.Calendar(c.getLong(0), begin)))
                    }
                }
            }
        }.getOrNull().orEmpty()
    }

    /** Next events for the calendar widget. */
    fun upcoming(limit: Int = 3): List<Pair<String, Long>> {
        if (!SearchPermissions.calendar(context)) return emptyList()
        val now = System.currentTimeMillis()
        val b = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(b, now); ContentUris.appendId(b, now + 7 * 86_400_000L)
        return runCatching {
            context.contentResolver.query(b.build(), arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN), null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                buildList { while (c.moveToNext() && size < limit) add((c.getString(0) ?: "EVENT") to c.getLong(1)) }
            }
        }.getOrNull().orEmpty()
    }
}

/** Android settings pages + Crimson's own screens. Static list, no permissions. */
class SettingsProvider : SearchProvider {
    override val kind = ResultKind.SETTING
    private data class Entry(val title: String, val keywords: String, val action: String, val internal: String? = null)
    private val entries = listOf(
        Entry("Wi-Fi", "wifi wireless internet network", Settings.ACTION_WIFI_SETTINGS),
        Entry("Bluetooth", "bluetooth bt pair headphones", Settings.ACTION_BLUETOOTH_SETTINGS),
        Entry("Mobile network", "sim data cellular mobile 5g", Settings.ACTION_NETWORK_OPERATOR_SETTINGS),
        Entry("Data usage", "data usage limit", Settings.ACTION_DATA_USAGE_SETTINGS),
        Entry("Hotspot & tethering", "hotspot tethering share internet", Settings.ACTION_WIRELESS_SETTINGS),
        Entry("Airplane mode", "airplane flight mode", Settings.ACTION_AIRPLANE_MODE_SETTINGS),
        Entry("VPN", "vpn private network", Settings.ACTION_VPN_SETTINGS),
        Entry("NFC", "nfc tap pay contactless", Settings.ACTION_NFC_SETTINGS),
        Entry("Display", "display brightness screen resolution refresh", Settings.ACTION_DISPLAY_SETTINGS),
        Entry("Night light", "night light blue eye comfort", "android.settings.NIGHT_DISPLAY_SETTINGS"),
        Entry("Wallpaper", "wallpaper background", "android.intent.action.SET_WALLPAPER"),
        Entry("Sound & vibration", "sound volume ringtone vibration", Settings.ACTION_SOUND_SETTINGS),
        Entry("Do not disturb", "dnd do not disturb silence focus", "android.settings.ZEN_MODE_SETTINGS"),
        Entry("Notifications", "notifications alerts", "android.settings.NOTIFICATION_SETTINGS"),
        Entry("Battery", "battery usage power", "android.intent.action.POWER_USAGE_SUMMARY"),
        Entry("Battery saver", "battery saver power saving", Settings.ACTION_BATTERY_SAVER_SETTINGS),
        Entry("Apps", "apps applications manage", Settings.ACTION_APPLICATION_SETTINGS),
        Entry("Default apps", "default apps home launcher browser", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
        Entry("Home app (launcher)", "home launcher default nothing launcher switch back", Settings.ACTION_HOME_SETTINGS),
        Entry("Storage", "storage space memory files", Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
        Entry("Location", "location gps", Settings.ACTION_LOCATION_SOURCE_SETTINGS),
        Entry("Security", "security lock screen fingerprint face unlock", Settings.ACTION_SECURITY_SETTINGS),
        Entry("Privacy", "privacy permissions", Settings.ACTION_PRIVACY_SETTINGS),
        Entry("Accounts", "accounts sync google", Settings.ACTION_SYNC_SETTINGS),
        Entry("Accessibility", "accessibility talkback font size", Settings.ACTION_ACCESSIBILITY_SETTINGS),
        Entry("Language & input", "language keyboard input", Settings.ACTION_LOCALE_SETTINGS),
        Entry("Keyboard", "keyboard ime typing", Settings.ACTION_INPUT_METHOD_SETTINGS),
        Entry("Date & time", "date time timezone clock", Settings.ACTION_DATE_SETTINGS),
        Entry("Cast", "cast screen mirror", Settings.ACTION_CAST_SETTINGS),
        Entry("About phone", "about device info build android version", Settings.ACTION_DEVICE_INFO_SETTINGS),
        Entry("Developer options", "developer usb debugging", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
        Entry("Crimson settings", "crimson launcher settings theme customize", "", "SETTINGS"),
        Entry("Crimson Performance Lab", "performance lab diagnostics frame memory startup", "", "LAB"),
        Entry("Crimson Ultra mode", "ultra battery saver power", "", "ULTRA"),
        Entry("Crimson Theme Studio", "theme studio style icons export", "", "THEME"),
        Entry("Crimson widgets", "widgets add widget", "", "WIDGETS"),
    )

    override suspend fun search(query: String, limit: Int) = entries.mapNotNull { e ->
        val s = maxOf(score(query, e.title), score(query, e.keywords) * 0.9f)
        if (s > 0f) SearchResult("set:${e.title}", kind, e.title, if (e.internal != null) "CRIMSON" else "ANDROID SETTINGS", s, Payload.Setting(e.action, e.internal)) else null
    }.sortedByDescending { it.score }.take(limit)
}

class CommandsProvider(private val engine: CommandEngine, private val apps: () -> List<AppEntry>) : SearchProvider {
    override val kind = ResultKind.COMMAND
    private val verbs = listOf("open", "launch", "start", "call", "message", "text", "turn", "enable", "disable", "activate", "show", "find", "change", "set", "talk", "play", "take")
    override suspend fun search(query: String, limit: Int): List<SearchResult> {
        val q = Ranking.normalize(query)
        val looksLikeCommand = verbs.any { q.startsWith("$it ") } || q.split(' ').size >= 2
        return engine.suggest(query, CommandContext(apps()), 4)
            .filter { looksLikeCommand || it.action !is com.crimson.launcher.commands.CommandAction.LaunchApp }
            .filter { it.action !is com.crimson.launcher.commands.CommandAction.LaunchApp }
            .map { SearchResult("cmd:${it.title}", kind, it.title, it.subtitle, if (looksLikeCommand) it.score else it.score * 0.75f, Payload.Command(it.action)) }
            .take(limit)
    }
}

class HistoryProvider(private val db: SearchDb) : SearchProvider {
    override val kind = ResultKind.HISTORY
    override suspend fun search(query: String, limit: Int) = withContext(Dispatchers.IO) {
        db.history(30).mapNotNull { h -> val s = score(query, h); if (s > 0.6f && Ranking.normalize(h) != Ranking.normalize(query)) SearchResult("h:$h", kind, h, "RECENT", s, Payload.History(h)) else null }.take(limit)
    }
}
