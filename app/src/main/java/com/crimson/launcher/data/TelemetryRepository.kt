package com.crimson.launcher.data

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.view.Display
import androidx.core.content.ContextCompat
import com.crimson.launcher.domain.BatteryInfo
import com.crimson.launcher.domain.DeviceInfo
import com.crimson.launcher.domain.MemoryInfo
import com.crimson.launcher.domain.NetworkInfo
import com.crimson.launcher.domain.StorageInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * Real device telemetry from public APIs only. Battery, power-saver and network are
 * event driven (broadcasts / callbacks). RAM and storage are sampled every 15 s, and only
 * while someone collects (the UI stops collecting when the launcher is not visible).
 */
class TelemetryRepository(private val context: Context) {

    fun battery(): Flow<BatteryInfo> = callbackFlow {
        val bm = context.getSystemService(BatteryManager::class.java)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                intent?.let { trySend(parseBattery(it, bm)) }
            }
        }
        val sticky = ContextCompat.registerReceiver(
            context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        sticky?.let { trySend(parseBattery(it, bm)) }
        awaitClose { runCatching { context.unregisterReceiver(receiver) } }
    }.conflate().distinctUntilChanged()

    private fun parseBattery(i: Intent, bm: BatteryManager?): BatteryInfo {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).takeIf { it > 0 } ?: 100
        val pct = if (level >= 0) (level * 100 / scale) else
            (bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 0)
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING
        val full = status == BatteryManager.BATTERY_STATUS_FULL
        val source = when (i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "WIRELESS"
            8 -> "DOCK"
            else -> null
        }
        val t = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val temp = if (t != Int.MIN_VALUE && t in -300..1200 && t != 0) t / 10f else null
        val mv = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1).takeIf { it in 1000..10000 }
        val health = when (i.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "GOOD"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "OVERHEAT"
            BatteryManager.BATTERY_HEALTH_DEAD -> "DEAD"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "OVER VOLTAGE"
            BatteryManager.BATTERY_HEALTH_COLD -> "COLD"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "FAILURE"
            else -> null
        }
        val remaining = if (charging) runCatching { bm?.computeChargeTimeRemaining() }.getOrNull()?.takeIf { it > 0 } else null
        return BatteryInfo(pct.coerceIn(0, 100), charging, full, source, temp, mv, health, remaining)
    }

    fun powerSaveMode(): Flow<Boolean> = callbackFlow {
        val pm = context.getSystemService(PowerManager::class.java)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) { trySend(pm?.isPowerSaveMode == true) }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        trySend(pm?.isPowerSaveMode == true)
        awaitClose { runCatching { context.unregisterReceiver(receiver) } }
    }.distinctUntilChanged()

    /** PowerManager thermal status (0 = none … 6 = shutdown), event driven. */
    fun thermalStatus(): Flow<Int> = callbackFlow {
        val pm = context.getSystemService(PowerManager::class.java)
        if (pm == null) { trySend(0); awaitClose { }; return@callbackFlow }
        val listener = PowerManager.OnThermalStatusChangedListener { trySend(it) }
        trySend(pm.currentThermalStatus)
        runCatching { pm.addThermalStatusListener(context.mainExecutor, listener) }
        awaitClose { runCatching { pm.removeThermalStatusListener(listener) } }
    }.distinctUntilChanged()

    /** Forecast headroom (1.0 = throttling) in N seconds; null when the device doesn't report it. */
    fun thermalHeadroom(seconds: Int = 10): Float? = runCatching {
        if (Build.VERSION.SDK_INT >= 30) context.getSystemService(PowerManager::class.java)?.getThermalHeadroom(seconds)?.takeIf { !it.isNaN() } else null
    }.getOrNull()

    fun network(): Flow<NetworkInfo> = callbackFlow {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        if (cm == null) {
            trySend(NetworkInfo.Offline); awaitClose { }; return@callbackFlow
        }
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { trySend(snapshot(caps)) }
            override fun onLost(network: Network) { trySend(NetworkInfo.Offline) }
        }
        trySend(runCatching { snapshot(cm.getNetworkCapabilities(cm.activeNetwork)) }.getOrDefault(NetworkInfo.Offline))
        val registered = runCatching { cm.registerDefaultNetworkCallback(cb) }.isSuccess
        awaitClose { if (registered) runCatching { cm.unregisterNetworkCallback(cb) } }
    }.conflate().distinctUntilChanged()

    private fun snapshot(caps: NetworkCapabilities?): NetworkInfo {
        if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return NetworkInfo.Offline
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "BLUETOOTH"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "LINK"
        }
        val signal = caps.signalStrength.takeIf { it != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED && it in -140..0 }
        return NetworkInfo(
            connected = true,
            transport = transport,
            validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            signalStrength = signal,
        )
    }

    fun memory(periodMs: Long = 15_000): Flow<MemoryInfo> = flow {
        val am = context.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo()
        while (true) {
            am?.getMemoryInfo(mi)
            emit(MemoryInfo(mi.availMem, mi.totalMem, mi.lowMemory))
            delay(periodMs)
        }
    }.flowOn(Dispatchers.IO)

    fun storage(periodMs: Long = 60_000): Flow<StorageInfo> = flow {
        while (true) {
            val s = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
            if (s != null) emit(StorageInfo(s.availableBytes, s.totalBytes))
            delay(periodMs)
        }
    }.flowOn(Dispatchers.IO)

    fun device(): DeviceInfo {
        val display = runCatching {
            context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        }.getOrNull()
        val mode = display?.mode
        val maxHz = display?.supportedModes?.maxOfOrNull { it.refreshRate }
        return DeviceInfo(
            manufacturer = Build.MANUFACTURER.orEmpty().uppercase(),
            model = Build.MODEL.orEmpty().uppercase(),
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            sdk = Build.VERSION.SDK_INT,
            maxRefreshHz = maxHz,
            resolution = mode?.let { "${it.physicalWidth}×${it.physicalHeight}" },
        )
    }
}
