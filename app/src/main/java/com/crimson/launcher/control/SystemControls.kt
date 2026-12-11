package com.crimson.launcher.control

import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.crimson.launcher.domain.ControlId

/** Real state as read back from Android. null = Android gives apps no way to read it. */
data class ControlStates(
    val on: Map<ControlId, Boolean?>,
    val brightness: Int?,          // 0–255, null if unreadable
    val autoBrightness: Boolean?,
    val volume: Int, val volumeMax: Int,
    val canWriteSettings: Boolean,
    val dndAccess: Boolean,
)

/**
 * Public APIs only. Toggles Crimson may not perform (Wi-Fi, Bluetooth, mobile data, airplane, hotspot,
 * NFC, location, battery saver) open the matching Android panel or settings page instead, and the tile
 * keeps showing whatever Android reports afterwards: never an optimistic "on".
 */
class SystemControls(private val context: Context) {
    private val cr get() = context.contentResolver

    fun read(torchOn: Boolean, ultra: Boolean): ControlStates {
        val am = context.getSystemService(AudioManager::class.java)
        val nm = context.getSystemService(NotificationManager::class.java)
        val on = HashMap<ControlId, Boolean?>()
        on[ControlId.WIFI] = runCatching { context.applicationContext.getSystemService(WifiManager::class.java).isWifiEnabled }.getOrNull()
        on[ControlId.BLUETOOTH] = runCatching { context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled }.getOrNull()
        on[ControlId.MOBILE_DATA] = runCatching { Settings.Global.getInt(cr, "mobile_data") == 1 }.getOrNull()
        on[ControlId.AIRPLANE] = runCatching { Settings.Global.getInt(cr, Settings.Global.AIRPLANE_MODE_ON) == 1 }.getOrNull()
        on[ControlId.FLASHLIGHT] = torchOn
        on[ControlId.DND] = runCatching { nm.currentInterruptionFilter.let { it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN } }.getOrNull()
        on[ControlId.BATTERY_SAVER] = runCatching { context.getSystemService(PowerManager::class.java).isPowerSaveMode }.getOrNull()
        on[ControlId.ULTRA] = ultra
        on[ControlId.ROTATION] = runCatching { Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION) == 1 }.getOrNull()
        on[ControlId.HOTSPOT] = null // no public read API
        on[ControlId.NFC] = runCatching { NfcAdapter.getDefaultAdapter(context)?.isEnabled }.getOrNull()
        on[ControlId.LOCATION] = runCatching { context.getSystemService(LocationManager::class.java).isLocationEnabled }.getOrNull()
        return ControlStates(
            on = on,
            brightness = runCatching { Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS) }.getOrNull(),
            autoBrightness = runCatching { Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC }.getOrNull(),
            volume = am.getStreamVolume(AudioManager.STREAM_MUSIC), volumeMax = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
            canWriteSettings = Settings.System.canWrite(context),
            dndAccess = nm.isNotificationPolicyAccessGranted,
        )
    }

    fun nfcAvailable() = runCatching { NfcAdapter.getDefaultAdapter(context) != null }.getOrDefault(false)

    /** Returns false when Android refused (e.g. permission revoked); callers re-read state either way. */
    fun setBrightness(v: Int): Boolean = runCatching {
        if (!Settings.System.canWrite(context)) return false
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, v.coerceIn(1, 255))
    }.getOrDefault(false)

    fun setAutoBrightness(on: Boolean): Boolean = runCatching {
        Settings.System.canWrite(context) && Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
            if (on) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
    }.getOrDefault(false)

    fun setVolume(v: Int) = runCatching {
        context.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_MUSIC, v, AudioManager.FLAG_SHOW_UI)
    }.isSuccess

    fun setRotation(on: Boolean): Boolean = runCatching {
        Settings.System.canWrite(context) && Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, if (on) 1 else 0)
    }.getOrDefault(false)

    fun setDnd(on: Boolean): Boolean = runCatching {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (!nm.isNotificationPolicyAccessGranted) return false
        nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
        true
    }.getOrDefault(false)

    /** The Android screen for a control Crimson may not toggle itself. */
    fun intentFor(id: ControlId): Intent? = when (id) {
        ControlId.WIFI -> if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_WIFI) else Intent(Settings.ACTION_WIFI_SETTINGS)
        ControlId.MOBILE_DATA -> if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) else Intent(Settings.ACTION_DATA_ROAMING_SETTINGS)
        ControlId.NFC -> if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_NFC) else Intent(Settings.ACTION_NFC_SETTINGS)
        ControlId.MEDIA_OUTPUT -> if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_VOLUME) else Intent(Settings.ACTION_SOUND_SETTINGS)
        ControlId.BLUETOOTH -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        ControlId.AIRPLANE -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
        ControlId.BATTERY_SAVER -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        ControlId.HOTSPOT -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
        ControlId.LOCATION -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        ControlId.DND -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        ControlId.ROTATION -> writeSettingsIntent()
        ControlId.SETTINGS -> Intent(Settings.ACTION_SETTINGS)
        else -> null
    }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun writeSettingsIntent() = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun open(intent: Intent?): Boolean = intent != null && runCatching { context.startActivity(intent) }.isSuccess
}
