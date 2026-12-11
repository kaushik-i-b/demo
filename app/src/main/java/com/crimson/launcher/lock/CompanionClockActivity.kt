package com.crimson.launcher.lock

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.launcher.CrimsonApp
import com.crimson.launcher.notifications.NotificationState
import com.crimson.launcher.photos.LocalPhotoUi
import com.crimson.launcher.photos.PhotoUi
import com.crimson.launcher.ui.lock.LockLayout
import com.crimson.launcher.ui.theme.CrimsonTheme
import java.time.LocalDateTime

/**
 * Experimental companion clock. Shown over the keyguard (setShowWhenLocked) only when the user
 * opens it; it never dismisses or bypasses the keyguard, draws no PIN/fingerprint UI, keeps the
 * screen-on behaviour of the system and finishes as soon as it is touched or leaves the foreground.
 */
class CompanionClockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        val app = application as CrimsonApp
        app.photoStoreReady = true
        setContent {
            val s by app.settingsRepository.settings.collectAsState(initial = LauncherSettings())
            if (!s.lock.companion) { finish(); return@setContent }
            val counts by NotificationState.counts.collectAsState()
            val media by NotificationState.media.collectAsState()
            val ui = remember { PhotoUi(app.photoStore, { _, _ -> }, { }) }
            androidx.compose.runtime.CompositionLocalProvider(LocalPhotoUi provides ui) {
                CrimsonTheme(s) {
                    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { finish() }) {
                        LockLayout(s, s.lock, (s.photos.lockPhoto ?: s.photos.homePhoto)?.takeIf { app.photoStore.exists(it) },
                            LocalDateTime.now(), null, false, counts.values.sum(), media?.title, 1f)
                    }
                }
            }
        }
    }

    override fun onStop() { super.onStop(); finish() }
}
