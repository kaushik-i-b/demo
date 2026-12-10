package com.crimson.launcher.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.BatteryInfo
import com.crimson.launcher.domain.DeviceInfo
import com.crimson.launcher.domain.MemoryInfo
import com.crimson.launcher.domain.NetworkInfo
import com.crimson.launcher.domain.StorageInfo
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.PanelHeader
import com.crimson.launcher.ui.components.PanelSurface
import com.crimson.launcher.ui.components.RingGauge
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.components.SegmentedBar
import com.crimson.launcher.ui.components.Sparkline
import com.crimson.launcher.ui.components.neonPlate
import com.crimson.launcher.ui.home.gb
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson
import java.util.Locale

@Composable
fun DashboardScreen(
    battery: BatteryInfo?,
    memory: MemoryInfo?,
    storage: StorageInfo?,
    network: NetworkInfo,
    powerSave: Boolean,
    device: DeviceInfo,
    batteryHistory: FloatArray,
    memoryHistory: FloatArray,
    onClose: () -> Unit,
) {
    val c = LocalCrimson.current
    PanelSurface {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        ) {
            PanelHeader("SYSTEM TELEMETRY", "SYS//", onClose, closeGlyph = "▶")

            // ---- Battery ----
            if (battery != null) {
                Plate {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                            RingGauge(battery.percent / 100f, Modifier.fillMaxSize(), thickness = 9.dp, color = if (battery.percent <= 15 && !battery.charging) c.warn else c.accent)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CText("${battery.percent}", size = 42.sp, color = c.text, family = CrimsonFonts.dots, weight = FontWeight.Black)
                                CText("PERCENT", size = 9.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 2.sp)
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Stat("STATE", when { battery.full -> "FULL"; battery.charging -> "CHARGING"; else -> "DISCHARGING" })
                            battery.source?.let { Stat("SOURCE", it) }
                            battery.temperatureC?.let { Stat("TEMP", String.format(Locale.US, "%.1f °C", it)) }
                            battery.voltageMv?.let { Stat("VOLTAGE", String.format(Locale.US, "%.2f V", it / 1000f)) }
                            battery.health?.let { Stat("HEALTH", it) }
                            battery.chargeTimeRemainingMs?.let { Stat("TO FULL", formatDuration(it)) }
                            if (powerSave) Stat("MODE", "BATTERY SAVER")
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    CText("LEVEL · THIS SESSION", size = 9.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.5.sp)
                    Sparkline(batteryHistory, Modifier.fillMaxWidth().height(36.dp).padding(top = 4.dp))
                }
            }

            // ---- Memory ----
            if (memory != null) {
                Plate {
                    SectionLabel("MEMORY", trailing = "${(memory.usedFraction * 100).toInt()}%")
                    Spacer(Modifier.height(10.dp))
                    SegmentedBar(memory.usedFraction, Modifier.fillMaxWidth(), segments = 32)
                    Spacer(Modifier.height(8.dp))
                    Row {
                        Stat("AVAILABLE", gb(memory.availBytes), Modifier.weight(1f))
                        Stat("TOTAL", gb(memory.totalBytes), Modifier.weight(1f))
                    }
                    if (memory.lowMemory) Stat("STATUS", "LOW MEMORY")
                    Spacer(Modifier.height(8.dp))
                    CText("USAGE · 15 S SAMPLES", size = 9.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.5.sp)
                    Sparkline(memoryHistory, Modifier.fillMaxWidth().height(32.dp).padding(top = 4.dp))
                }
            }

            // ---- Storage ----
            if (storage != null) {
                Plate {
                    SectionLabel("STORAGE", trailing = "${(storage.usedFraction * 100).toInt()}%")
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RingGauge(storage.usedFraction, Modifier.size(84.dp), thickness = 6.dp)
                        Spacer(Modifier.width(16.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Stat("USED", gb(storage.totalBytes - storage.freeBytes))
                            Stat("FREE", gb(storage.freeBytes))
                            Stat("TOTAL", gb(storage.totalBytes))
                        }
                    }
                }
            }

            // ---- Network ----
            Plate {
                SectionLabel("NETWORK", trailing = if (network.connected) "ONLINE" else "OFFLINE")
                Spacer(Modifier.height(10.dp))
                Row {
                    Stat("LINK", network.transport, Modifier.weight(1f))
                    Stat("INTERNET", if (network.validated) "VERIFIED" else if (network.connected) "UNVERIFIED" else "—", Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                Row {
                    Stat("METERED", if (!network.connected) "—" else if (network.metered) "YES" else "NO", Modifier.weight(1f))
                    network.signalStrength?.let { Stat("SIGNAL", "$it dBm", Modifier.weight(1f)) }
                }
            }

            // ---- Device ----
            Plate {
                SectionLabel("DEVICE")
                Spacer(Modifier.height(10.dp))
                Stat("MODEL", "${device.manufacturer} ${device.model}")
                Spacer(Modifier.height(6.dp))
                Row {
                    Stat("ANDROID", "${device.androidVersion} · API ${device.sdk}", Modifier.weight(1f))
                    device.maxRefreshHz?.let { Stat("DISPLAY", String.format(Locale.US, "%.0f HZ MAX", it), Modifier.weight(1f)) }
                }
                device.resolution?.let { Spacer(Modifier.height(6.dp)); Stat("RESOLUTION", it) }
            }

            CText(
                "CPU, GPU AND NETWORK-SPEED FIGURES ARE NOT EXPOSED BY PUBLIC ANDROID APIS, SO THEY ARE NOT SHOWN.",
                Modifier.padding(vertical = 18.dp), size = 10.sp, color = c.textDim, spacing = 1.sp, maxLines = 3,
            )
        }
    }
}

private fun formatDuration(ms: Long): String {
    val min = ms / 60_000
    return if (min >= 60) "${min / 60}H ${min % 60}M" else "${min}M"
}

@Composable
private fun Plate(content: @Composable ColumnScope.() -> Unit) {
    val c = LocalCrimson.current
    Column(
        Modifier
            .padding(vertical = 6.dp)
            .fillMaxWidth()
            .neonPlate(c.accent.copy(alpha = 0.5f), c.surface.copy(alpha = 0.8f), remember { ChamferShape(14.dp) }, glow = 0.3f)
            .padding(14.dp),
        content = content,
    )
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    val c = LocalCrimson.current
    Column(modifier) {
        CText(label, size = 9.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.5.sp)
        CText(value, size = 15.sp, color = c.text, weight = FontWeight.Bold, spacing = 0.8.sp)
    }
}
