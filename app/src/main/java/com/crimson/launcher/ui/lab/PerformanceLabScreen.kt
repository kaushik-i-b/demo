package com.crimson.launcher.ui.lab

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.components.PanelHeader
import com.crimson.launcher.ui.components.PanelSurface
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.components.Sparkline
import com.crimson.launcher.ui.components.neonPlate
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson

/** A measured or reported value; estimates are labelled as such. */
data class Metric(val label: String, val value: String, val kind: Kind = Kind.MEASURED) {
    enum class Kind(val tag: String) { MEASURED("MEASURED"), REPORTED("ANDROID-REPORTED"), ESTIMATE("ESTIMATE") }
}

class LabData(
    val startup: List<Metric>,
    val search: List<Metric>,
    val frames: List<Metric>,
    val frameMonitorOn: Boolean,
    val memory: List<Metric>,
    val battery: List<Metric>,
    val batteryHistory: FloatArray,
    val thermal: List<Metric>,
    val jobs: List<Metric>,
    val power: List<Metric>,
    val v21: List<Metric> = emptyList(),
)

class LabActions(val toggleFrameMonitor: () -> Unit, val clearIconCache: () -> Unit, val refresh: () -> Unit, val openBatteryStats: () -> Unit)

@Composable
fun PerformanceLabScreen(d: LabData, a: LabActions, onClose: () -> Unit) {
    val c = LocalCrimson.current
    PanelSurface(alpha = 0.98f) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            PanelHeader("PERFORMANCE LAB", "LAB//", onClose)
            CText("ONLY VALUES ANDROID ACTUALLY EXPOSES ARE SHOWN. EACH IS TAGGED MEASURED, ANDROID-REPORTED OR ESTIMATE.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 2)
            Spacer(Modifier.height(6.dp))
            Row { NeonButton("REFRESH", a.refresh, compact = true); Spacer(Modifier.width(8.dp)); NeonButton("CLEAR ICON CACHE", a.clearIconCache, compact = true) }
            Block("POWER POLICY") { d.power.forEach { M(it) } }
            Block("LAUNCHER STARTUP") { d.startup.forEach { M(it) } }
            Block("SEARCH LATENCY") { d.search.forEach { M(it) }; Note("TARGET: CACHED SEARCH UNDER 100 MS ON THE TARGET DEVICE (A GOAL, NOT A CLAIM).") }
            Block("FRAME RENDERING") {
                NeonButton(if (d.frameMonitorOn) "STOP FRAME MONITOR" else "START FRAME MONITOR", a.toggleFrameMonitor, active = d.frameMonitorOn, compact = true)
                Spacer(Modifier.height(6.dp))
                d.frames.forEach { M(it) }
                Note("USES ANDROID FRAMEMETRICS ON THIS WINDOW. START IT, USE THE LAUNCHER, THEN COME BACK. OFF BY DEFAULT.")
            }
            Block("MEMORY") { d.memory.forEach { M(it) } }
            Block("BATTERY") {
                d.battery.forEach { M(it) }
                CText("LEVEL SAMPLES WHILE CRIMSON WAS VISIBLE", size = 9.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.sp)
                Sparkline(d.batteryHistory, Modifier.fillMaxWidth().height(34.dp).padding(top = 4.dp))
                Spacer(Modifier.height(6.dp))
                NeonButton("ANDROID BATTERY USAGE", a.openBatteryStats, compact = true)
            }
            Block("THERMAL") { d.thermal.forEach { M(it) } }
            Block("CRIMSON BACKGROUND WORK") { d.jobs.forEach { M(it) } }
            Block("V2.1 SUBSYSTEMS") { d.v21.forEach { M(it) }; Note("COMPARE LAUNCHERS WITH docs/BATTERY_TEST.md (NOTHING LAUNCHER, V0.2, V2.0, V2.1).") }
            Block("NOT AVAILABLE TO LAUNCHERS") {
                Note("SYSTEM-WIDE CPU LOAD, GPU LOAD, PER-APP BATTERY USE, DEEP-SLEEP TIME AND BATTERY HEALTH % ARE NOT EXPOSED BY PUBLIC ANDROID APIS, SO CRIMSON DOES NOT SHOW THEM. USE ADB (dumpsys batterystats, Perfetto) — SEE docs/BATTERY_TEST.md.")
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
private fun Block(title: String, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalCrimson.current
    Column(
        Modifier.padding(vertical = 6.dp).fillMaxWidth().neonPlate(c.accent.copy(alpha = 0.4f), c.surface.copy(alpha = 0.8f), remember { ChamferShape(12.dp) }, glow = 0.2f).padding(14.dp),
    ) { SectionLabel(title); Spacer(Modifier.height(8.dp)); content() }
}

@Composable
private fun M(m: Metric) {
    val c = LocalCrimson.current
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Column(Modifier.weight(1f)) {
            CText(m.label, size = 12.sp, color = c.text)
            CText(m.kind.tag, size = 8.sp, color = if (m.kind == Metric.Kind.ESTIMATE) c.warn else c.textDim, family = CrimsonFonts.orbitron, spacing = 1.sp)
        }
        CText(m.value, size = 14.sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black)
    }
}

@Composable
private fun Note(t: String) {
    CText(t, Modifier.padding(top = 4.dp), size = 10.sp, color = LocalCrimson.current.textDim, spacing = 0.6.sp, maxLines = 5)
}
