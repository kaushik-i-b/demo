package com.crimson.launcher.glyph

import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import androidx.core.content.ContextCompat
import com.crimson.launcher.domain.PowerMode
import com.crimson.launcher.intelligence.Assistants
import com.crimson.launcher.launcher.CrimsonApp
import com.nothing.ketchum.Glyph
import com.nothing.ketchum.GlyphMatrixManager
import com.nothing.ketchum.GlyphToy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalTime

/**
 * Nothing Glyph Matrix integration through Nothing's public GlyphMatrix SDK.
 * Every entry point first checks for a Nothing device on Android 13+, so other phones never
 * load Nothing classes. All calls are wrapped: an SDK/firmware mismatch disables the feature.
 */
object GlyphSupport {
    const val sdkPresent = true
    private val toysManager = ComponentName("com.nothing.thirdparty", "com.nothing.thirdparty.matrix.toys.manager.ToysManagerActivity")

    fun isNothingDevice(): Boolean = Build.MANUFACTURER.equals("Nothing", ignoreCase = true)

    fun available(context: Context): Boolean = Build.VERSION.SDK_INT >= 33 && isNothingDevice() &&
        runCatching { context.packageManager.getPackageInfo("com.nothing.thirdparty", 0); true }.getOrDefault(false)

    /** Nothing's documented way to let the user add a toy to the Glyph Button carousel. */
    fun openToysManager(context: Context): Boolean = available(context) &&
        runCatching { context.startActivity(Intent().setComponent(toysManager).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)

    /** Shows the Crimson mark on the matrix for ~4 s using the app-matrix API (system 20250801+). */
    fun flashLogo(context: Context, onDone: (String) -> Unit) {
        if (!available(context)) { onDone("GLYPH MATRIX NOT AVAILABLE ON THIS DEVICE"); return }
        try {
            val gm = GlyphMatrixManager.getInstance(context.applicationContext) ?: run { onDone("GLYPH SERVICE UNAVAILABLE"); return }
            gm.init(object : GlyphMatrixManager.Callback {
                override fun onServiceConnected(name: ComponentName?) {
                    try {
                        gm.register(Glyph.DEVICE_23112)
                        gm.setAppMatrixFrame(GlyphFrames.logo())
                        Handler(Looper.getMainLooper()).postDelayed({
                            runCatching { gm.closeAppMatrix() }; runCatching { gm.unInit() }
                            onDone("GLYPH TEST COMPLETE")
                        }, 4000)
                    } catch (t: Throwable) { runCatching { gm.unInit() }; onDone("GLYPH ERROR: ${t.javaClass.simpleName}") }
                }
                override fun onServiceDisconnected(name: ComponentName?) {}
            })
        } catch (t: Throwable) { onDone("GLYPH ERROR: ${t.javaClass.simpleName}") }
    }
}

/**
 * "Crimson Battery" Glyph Toy. Nothing OS binds it only while the user has selected it on the
 * Glyph Button carousel. Frames are static and change on battery broadcasts (event driven);
 * long-press toggles a clock. Off when Glyph is disabled in Crimson or Ultra mode is on.
 */
class CrimsonBatteryToy : Service() {
    private var gm: GlyphMatrixManager? = null
    private var showClock = false
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var percent = 0
    private var charging = false
    private val main = Handler(Looper.getMainLooper())
    private val minuteTick = object : Runnable {
        override fun run() { if (showClock) { render(); main.postDelayed(this, 60_000L - System.currentTimeMillis() % 60_000L) } }
    }

    private val battery = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            i ?: return
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).takeIf { it > 0 } ?: 100
            if (level >= 0) percent = level * 100 / scale
            charging = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1) == BatteryManager.BATTERY_STATUS_CHARGING
            if (!showClock) render()
        }
    }

    private val handler = object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            if (msg.what != GlyphToy.MSG_GLYPH_TOY) { super.handleMessage(msg); return }
            when (msg.data?.getString(GlyphToy.MSG_GLYPH_TOY_DATA)) {
                GlyphToy.EVENT_CHANGE -> onLongPress()
                GlyphToy.EVENT_AOD -> render()
            }
        }
    }
    private val messenger = Messenger(handler)

    override fun onBind(intent: Intent?): IBinder? {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        try {
            val m = GlyphMatrixManager.getInstance(applicationContext) ?: return messenger.binder
            gm = m
            m.init(object : GlyphMatrixManager.Callback {
                override fun onServiceConnected(name: ComponentName?) {
                    runCatching { m.register(Glyph.DEVICE_23112) }
                    ContextCompat.registerReceiver(this@CrimsonBatteryToy, battery, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
                }
                override fun onServiceDisconnected(name: ComponentName?) {}
            })
        } catch (t: Throwable) { gm = null }
        return messenger.binder
    }

    private fun onLongPress() {
        scope.launch {
            val s = (application as CrimsonApp).settingsRepository.settings.first()
            if (s.glyph.buttonOpensAssistant && s.ai.enabled) {
                // Experimental: Android may block activity starts from a background service.
                Assistants.intentFor(this@CrimsonBatteryToy, s.ai.assistant)?.let { runCatching { startActivity(it) } }
            } else {
                showClock = !showClock
                main.removeCallbacks(minuteTick)
                if (showClock) minuteTick.run() else render()
            }
        }
    }

    private fun render() {
        val m = gm ?: return
        scope.launch {
            val s = (application as CrimsonApp).settingsRepository.settings.first()
            val frame = if (!s.glyph.enabled || s.power.mode == PowerMode.ULTRA) GlyphFrames.blank()
            else if (showClock) LocalTime.now().let { GlyphFrames.clock(it.hour, it.minute) }
            else GlyphFrames.battery(percent, charging)
            runCatching { m.setMatrixFrame(frame) }
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        main.removeCallbacks(minuteTick)
        runCatching { unregisterReceiver(battery) }
        gm?.let { runCatching { it.turnOff() }; runCatching { it.unInit() } }
        gm = null
        scope.cancel()
        return false
    }
}
