package com.crimson.launcher.charge

import android.service.dreams.DreamService
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.crimson.launcher.domain.BatteryInfo
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.launcher.CrimsonApp
import com.crimson.launcher.photos.LocalPhotoUi
import com.crimson.launcher.photos.PhotoUi
import com.crimson.launcher.ui.charge.ChargeScreen
import com.crimson.launcher.ui.theme.CrimsonTheme
import java.time.LocalDateTime

/**
 * "Crimson Charge" Android screen saver (Settings → Display → Screen saver). Android starts and stops
 * it (typically while charging or docked); it holds no wake lock and keeps the screen dim-able.
 */
class CrimsonChargeDream : DreamService(), LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    override fun onCreate() { super.onCreate(); saved.performRestore(null); registry.currentState = Lifecycle.State.CREATED }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false
        val app = application as CrimsonApp
        app.photoStoreReady = true
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@CrimsonChargeDream)
            setViewTreeSavedStateRegistryOwner(this@CrimsonChargeDream)
            setContent {
                val s by app.settingsRepository.settings.collectAsState(initial = LauncherSettings())
                val b by app.telemetryRepository.battery().collectAsState(initial = null as BatteryInfo?)
                val ui = remember { PhotoUi(app.photoStore, { _, _ -> }, { }) }
                androidx.compose.runtime.CompositionLocalProvider(LocalPhotoUi provides ui) {
                    CrimsonTheme(s, decorative = false, global = false) {
                        ChargeScreen(s, b, FloatArray(0), LocalDateTime.now(), powerSave = true, glyphAvailable = false, a = null, dream = true)
                    }
                }
            }
        }
        setContentView(view)
        registry.currentState = Lifecycle.State.RESUMED
    }

    override fun onDetachedFromWindow() { registry.currentState = Lifecycle.State.CREATED; super.onDetachedFromWindow() }
    override fun onDestroy() { registry.currentState = Lifecycle.State.DESTROYED; super.onDestroy() }
}
