package com.crimson.launcher

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Display
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.crimson.launcher.intelligence.Assistants
import com.crimson.launcher.launcher.LauncherViewModel
import com.crimson.launcher.launcher.Modules
import com.crimson.launcher.perf.PerfStats
import com.crimson.launcher.ui.HostCallbacks
import com.crimson.launcher.ui.LauncherRoot

/**
 * Same component name as v0.1/v0.2 (com.crimson.launcher.MainActivity), so an update keeps the
 * user's default-home selection and the HOME/LAUNCHER intent filters are unchanged.
 */
class MainActivity : ComponentActivity() {
    companion object {
        const val ACTION_PANEL = "com.crimson.launcher.action.OPEN_PANEL"
        const val EXTRA_PANEL = "panel"
        val OPENABLE = setOf("CONTROL", "NOTIFICATIONS", "EDGE", "LOCK_STUDIO", "CHARGE", "CUSTOMIZE", "DRAWER")
    }

    private val vm: LauncherViewModel by viewModels()
    private var highRefreshModeId = 0
    private var startMark = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        startMark = SystemClock.uptimeMillis()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        highRefreshModeId = findHighRefreshMode()
        val host = HostCallbacks(onAnimatingChanged = ::setHighRefresh, onWallpaperMode = ::setShowWallpaper, onWindowColor = ::setWindowColor)
        setContent { LauncherRoot(vm, host, Modules.panels(this, vm)) }
        PerfStats.markFirstFrame(window.decorView, cold = savedInstanceState == null, startUptime = startMark)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        Modules.onStart(vm)
    }

    override fun onStop() {
        Modules.onStop(vm)
        vm.lockPrivate()
        super.onStop()
    }

    override fun onRestart() {
        super.onRestart()
        PerfStats.markWarmStart(window.decorView, SystemClock.uptimeMillis())
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        when {
            // Home button pressed while the launcher is already in front: return to the home panel.
            intent?.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME) -> vm.goHome()
            intent?.action == Intent.ACTION_ASSIST || intent?.action == Assistants.ACTION_CRIMSON_ASSIST -> vm.requestAssist()
            // Only Crimson's own panels can be requested; anything else is ignored.
            intent?.action == ACTION_PANEL -> intent.getStringExtra(EXTRA_PANEL)?.takeIf { it in OPENABLE }?.let { vm.requestPanel(it) }
        }
    }

    @Deprecated("Needed for AppWidget configuration results")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        Modules.onActivityResult(this, vm, requestCode, resultCode, data)
    }

    private var windowColor = 0xFF050505.toInt()
    private var showingWallpaper = false

    private fun setShowWallpaper(show: Boolean) {
        showingWallpaper = show
        if (show) window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(if (show) Color.TRANSPARENT else windowColor))
    }

    /** Window background follows the theme, so light themes never flash a dark window (IME, transitions). */
    private fun setWindowColor(argb: Int) {
        if (argb == windowColor) return
        windowColor = argb
        if (!showingWallpaper) window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(argb))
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

    /** High refresh only while something animates; otherwise the display may idle at its low rate. */
    private fun setHighRefresh(animating: Boolean) {
        vm.animating.value = animating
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
