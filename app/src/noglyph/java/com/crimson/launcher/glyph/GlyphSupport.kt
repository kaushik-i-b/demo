package com.crimson.launcher.glyph

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder

/** Build without Nothing's SDK: Glyph features report themselves unavailable. */
object GlyphSupport {
    const val sdkPresent = false
    fun isNothingDevice(): Boolean = android.os.Build.MANUFACTURER.equals("Nothing", ignoreCase = true)
    fun available(context: Context): Boolean = false
    fun openToysManager(context: Context): Boolean = false
    fun flashLogo(context: Context, onDone: (String) -> Unit) = onDone("GLYPH SDK NOT INCLUDED IN THIS BUILD")
}

class CrimsonBatteryToy : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}
