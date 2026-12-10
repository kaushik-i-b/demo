package com.crimson.launcher

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.crimson.launcher.launcher.LauncherViewModel
import com.crimson.launcher.ui.LauncherRoot

/**
 * Same component name as v0.1 (com.crimson.launcher.MainActivity), so an update keeps the
 * user's default-home selection and the HOME/LAUNCHER intent filters are unchanged.
 */
class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()
    private var highRefreshModeId = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        highRefreshModeId = findHighRefreshMode()
        setContent { LauncherRoot(vm, ::setHighRefresh) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Home button pressed while the launcher is already in front: return to the home panel.
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) vm.goHome()
    }

    @Suppress("DEPRECATION")
    private fun currentDisplay(): Display? = if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay

    /** Highest refresh-rate mode at the current resolution (e.g. 120 Hz on Nothing Phone (3)). */
    private fun findHighRefreshMode(): Int = runCatching {
        val d = currentDisplay() ?: return 0
        val cur = d.mode
        d.supportedModes
            .filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
            .maxByOrNull { it.refreshRate }
            ?.takeIf { it.refreshRate > 61f }
            ?.modeId ?: 0
    }.getOrDefault(0)

    /**
     * Ask for the high-refresh mode only while something is animating; otherwise release the
     * preference so the display can drop to its low idle rate and save power.
     */
    private fun setHighRefresh(animating: Boolean) {
        if (highRefreshModeId == 0) return
        runCatching {
            val attrs = window.attributes
            val wanted = if (animating) highRefreshModeId else 0
            if (attrs.preferredDisplayModeId != wanted) {
                attrs.preferredDisplayModeId = wanted
                window.attributes = attrs
            }
        }
    }
}
