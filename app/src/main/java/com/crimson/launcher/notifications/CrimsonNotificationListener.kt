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

/** Shared, in-memory only. Nothing here is persisted, logged or exported. */
object NotificationState {
    val counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val connected = MutableStateFlow(false)
    val media = MutableStateFlow<MediaInfo?>(null)
    @Volatile var controller: MediaController? = null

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
        publishCounts()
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
        NotificationState.counts.value = emptyMap()
        runCatching { sessions?.removeOnActiveSessionsChangedListener(sessionsListener) }
        bind(null)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = publishCounts()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = publishCounts()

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
