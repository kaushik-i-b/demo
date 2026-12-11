package com.crimson.launcher.notifications

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow

data class MediaInfo(val packageName: String, val title: String?, val artist: String?, val playing: Boolean)

class NotifAction(val title: String, val intent: android.app.PendingIntent, val remoteInput: android.app.RemoteInput?)

/** One dashboard entry. Lives only in memory; text is already masked for OTPs and finance. */
class NotifItem(
    val key: String,
    val packageName: String,
    val isWork: Boolean,
    val title: String?,
    val text: String?,
    val postTime: Long,
    val category: com.crimson.launcher.domain.NotifCategory,
    val actions: List<NotifAction>,
    val contentIntent: android.app.PendingIntent?,
    val clearable: Boolean,
    val masked: Boolean,
)

/** Shared, in-memory only. Nothing here is persisted, logged or exported. */
object NotificationState {
    val counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val connected = MutableStateFlow(false)
    val media = MutableStateFlow<MediaInfo?>(null)
    @Volatile var controller: MediaController? = null

    // ---- v2.1 notification dashboard (opt-in; in memory only; never logged, exported or backed up)
    val items = MutableStateFlow<List<NotifItem>>(emptyList())
    @Volatile var dashboardEnabled = false; private set
    @Volatile var rules: Map<String, com.crimson.launcher.domain.NotifCategory> = emptyMap(); private set
    @Volatile internal var service: CrimsonNotificationListener? = null
    /** Processing time of the last dashboard rebuild, for the Performance Lab. */
    @Volatile var lastProcessMs: Long = -1

    fun configure(enabled: Boolean, userRules: Map<String, com.crimson.launcher.domain.NotifCategory>) {
        val changed = enabled != dashboardEnabled || userRules != rules
        dashboardEnabled = enabled; rules = userRules
        if (!enabled) items.value = emptyList()
        if (changed) service?.rebuild()
    }

    fun dismiss(key: String) = runCatching { service?.cancelNotification(key) }.isSuccess

    /** Clears only items Android marks clearable and that are not CRITICAL. */
    fun clearAll(keys: List<String>) = service?.let { s -> runCatching { s.cancelNotifications(keys.toTypedArray()) }.isSuccess } ?: false

    fun open(item: NotifItem) = runCatching { item.contentIntent?.send() }.isSuccess

    fun runAction(context: Context, a: NotifAction, reply: String?): Boolean = runCatching {
        if (a.remoteInput != null && reply != null) {
            val fill = android.content.Intent()
            val b = android.os.Bundle().apply { putCharSequence(a.remoteInput.resultKey, reply) }
            android.app.RemoteInput.addResultsToIntent(arrayOf(a.remoteInput), fill, b)
            a.intent.send(context, 0, fill)
        } else a.intent.send()
    }.isSuccess

    fun isGranted(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun play() = runCatching { controller?.transportControls?.play() }
    fun pause() = runCatching { controller?.transportControls?.pause() }
    fun next() = runCatching { controller?.transportControls?.skipToNext() }
    fun previous() = runCatching { controller?.transportControls?.skipToPrevious() }
}

/**
 * Optional (user must grant Notification access). Used only for per-app unread counts and
 * media playback state. Notification text is never read, stored or transmitted.
 */
class CrimsonNotificationListener : NotificationListenerService() {
    private var sessions: MediaSessionManager? = null
    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publishMedia()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publishMedia()
    }
    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list -> bind(list?.firstOrNull()) }

    override fun onListenerConnected() {
        NotificationState.connected.value = true
        NotificationState.service = this
        publishCounts()
        rebuild()
        runCatching {
            val msm = getSystemService(MediaSessionManager::class.java)
            sessions = msm
            val me = ComponentName(this, CrimsonNotificationListener::class.java)
            msm.addOnActiveSessionsChangedListener(sessionsListener, me)
            bind(msm.getActiveSessions(me).firstOrNull())
        }
    }

    override fun onListenerDisconnected() {
        NotificationState.connected.value = false
        NotificationState.service = null
        NotificationState.items.value = emptyList()
        NotificationState.counts.value = emptyMap()
        runCatching { sessions?.removeOnActiveSessionsChangedListener(sessionsListener) }
        bind(null)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) { publishCounts(); rebuild() }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) { publishCounts(); rebuild() }

    /** Rebuilds the dashboard list from Android's active notifications (only while enabled). */
    internal fun rebuild() {
        if (!NotificationState.dashboardEnabled) return
        val t0 = android.os.SystemClock.elapsedRealtime()
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        val ranking = runCatching { currentRanking }.getOrNull()
        val me = android.os.Process.myUserHandle()
        // Work = another profile of this user (not system notifications posted for all users).
        val profiles = runCatching { getSystemService(android.os.UserManager::class.java).userProfiles.toSet() }.getOrDefault(emptySet())
        fun isWork(u: android.os.UserHandle) = u != me && u in profiles
        val r = Ranking()
        NotificationState.items.value = active.asSequence()
            .filter { (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 && it.packageName != packageName }
            .mapNotNull { sbn ->
                val n = sbn.notification
                val ex = n.extras
                val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()
                val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString()
                val importance = if (ranking?.getRanking(sbn.key, r) == true) r.importance else -1
                val input = com.crimson.launcher.domain.NotifInput(
                    packageName = sbn.packageName, title = title, text = text, androidCategory = n.category, importance = importance,
                    isWorkProfile = isWork(sbn.user),
                    appCategory = com.crimson.launcher.domain.Categorizer.categorize(sbn.packageName, sbn.packageName, com.crimson.launcher.domain.CategoryHint.NONE, false)
                        .takeIf { it != com.crimson.launcher.domain.AppCategory.UNCATEGORIZED },
                    ongoing = sbn.isOngoing,
                )
                val cat = com.crimson.launcher.domain.NotificationRules.classify(input, NotificationState.rules)
                val shown = com.crimson.launcher.domain.NotificationRules.displayText(input, cat)
                // Lock-screen-secret notifications keep their content hidden here too.
                val secret = n.visibility == Notification.VISIBILITY_SECRET
                NotifItem(
                    key = sbn.key, packageName = sbn.packageName, isWork = isWork(sbn.user),
                    title = if (secret) null else title, text = if (secret) "Content hidden by the app" else shown,
                    postTime = sbn.postTime, category = cat,
                    actions = n.actions.orEmpty().take(3).map { a -> NotifAction(a.title?.toString().orEmpty(), a.actionIntent, a.remoteInputs?.firstOrNull { it.allowFreeFormInput }) },
                    contentIntent = n.contentIntent,
                    clearable = com.crimson.launcher.domain.NotificationRules.clearable(cat, sbn.isClearable),
                    masked = secret || shown != text,
                )
            }
            .sortedByDescending { it.postTime }
            .toList()
        NotificationState.lastProcessMs = android.os.SystemClock.elapsedRealtime() - t0
    }

    private fun publishCounts() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        NotificationState.counts.value = active.asSequence()
            .filter { !it.isOngoing && (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
            .groupingBy { it.packageName }.eachCount()
    }

    private fun bind(c: MediaController?) {
        NotificationState.controller?.let { runCatching { it.unregisterCallback(controllerCallback) } }
        NotificationState.controller = c
        c?.let { runCatching { it.registerCallback(controllerCallback) } }
        publishMedia()
    }

    private fun publishMedia() {
        val c = NotificationState.controller
        NotificationState.media.value = c?.let {
            val md = it.metadata
            MediaInfo(
                packageName = it.packageName,
                title = md?.getString(MediaMetadata.METADATA_KEY_TITLE),
                artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST),
                playing = it.playbackState?.state == PlaybackState.STATE_PLAYING,
            )
        }
    }
}
