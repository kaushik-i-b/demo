package com.crimson.launcher.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.ClockStyle
import com.crimson.launcher.domain.FOLDER_PREFIX
import com.crimson.launcher.domain.Folder
import androidx.compose.ui.unit.Dp
import com.crimson.launcher.ui.components.IconGestureHandlers
import com.crimson.launcher.domain.BatteryInfo
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.MemoryInfo
import com.crimson.launcher.domain.NetworkInfo
import com.crimson.launcher.domain.StorageInfo
import com.crimson.launcher.ui.components.AppIcon
import com.crimson.launcher.ui.components.AppTile
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.components.SegmentedBar
import com.crimson.launcher.ui.components.neonPlate
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson
import java.time.LocalDateTime
import java.util.Locale

class HomeActions(
    val openDrawer: () -> Unit,
    val openCommand: () -> Unit,
    val openDashboard: () -> Unit,
    val openFavourites: () -> Unit,
    val openSettings: () -> Unit,
    val openWidgets: () -> Unit,
    val assistant: (() -> Unit)?,
    val setDefaultHome: () -> Unit,
    val launch: (AppEntry) -> Unit,
    val longPress: (AppEntry) -> Unit,
    val openFolder: (String) -> Unit,
    val iconGestures: (AppEntry) -> IconGestureHandlers?,
)

@Composable
fun HomeScreen(
    settings: LauncherSettings,
    appsByKey: Map<String, AppEntry>,
    now: LocalDateTime,
    battery: BatteryInfo?,
    network: NetworkInfo,
    memory: MemoryInfo?,
    storage: StorageInfo?,
    powerSave: Boolean,
    isDefaultHome: Boolean,
    clock: FloatState,
    hudAnimate: Boolean,
    actions: HomeActions,
    powerLabel: String,
) {
    val c = LocalCrimson.current
    val folders = remember(settings.folders) { settings.folders.associateBy { it.id } }
    val pinned = remember(settings.favorites, appsByKey, folders) {
        settings.favorites.mapNotNull { k ->
            if (k.startsWith(FOLDER_PREFIX)) folders[k.removePrefix(FOLDER_PREFIX)]?.let { PinnedItem.FolderItem(it) }
            else appsByKey[k]?.let { PinnedItem.App(it) }
        }
    }
    val dock = remember(settings.dock, appsByKey) { settings.dock.orEmpty().mapNotNull { appsByKey[it] } }
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 18.dp),
    ) {
        StatusStrip(battery, network, memory, powerSave, now, powerLabel)
        val clockAlign = if (settings.photos.smartClock && settings.wallpaper == com.crimson.launcher.domain.WallpaperMode.PHOTO)
            when (settings.photos.clockZone) { 1 -> Alignment.Center; 2 -> Alignment.BottomCenter; else -> Alignment.TopCenter } else Alignment.Center
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = clockAlign) {
            val d = if (maxWidth < maxHeight) maxWidth else maxHeight
            when (settings.clockStyle) {
                ClockStyle.HUD -> HudDial(
                    diameter = d * 0.94f, now = now, battery = battery, clock = clock, animate = hudAnimate,
                    motion = settings.animationIntensity, onClick = actions.openDashboard, modifier = Modifier.size(d * 0.94f),
                )
                ClockStyle.DOT -> TextClock(now, battery, dot = true, onClick = actions.openDashboard)
                ClockStyle.MINIMAL -> TextClock(now, battery, dot = false, onClick = actions.openDashboard)
            }
        }
        TelemetryStrip(battery, memory, storage, actions.openDashboard)
        Spacer(Modifier.height(12.dp))
        CommandBar(actions.openCommand, actions.assistant)
        Spacer(Modifier.height(14.dp))
        SectionLabel("PINNED", trailing = String.format(Locale.US, "%02d", pinned.size))
        Spacer(Modifier.height(4.dp))
        val cols = settings.gridColumns
        val iconSize = (50 * settings.iconScale).dp
        if (pinned.isEmpty()) {
            CText(
                "LONG-PRESS ANY APP IN THE DRAWER TO PIN IT HERE",
                Modifier.fillMaxWidth().padding(vertical = 14.dp), size = 12.sp, color = c.textDim, spacing = 1.sp,
            )
        } else {
            pinned.take(cols * 2).chunked(cols).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { item ->
                        when (item) {
                            is PinnedItem.App -> AppTile(
                                item.app, settings.iconStyle, iconSize, { actions.launch(item.app) }, { actions.longPress(item.app) }, Modifier.weight(1f),
                                gestures = actions.iconGestures(item.app),
                            )
                            is PinnedItem.FolderItem -> FolderTile(item.folder, appsByKey, settings, iconSize, { actions.openFolder(item.folder.id) }, Modifier.weight(1f))
                        }
                    }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (!isDefaultHome) {
            NeonButton("SET CRIMSON AS DEFAULT HOME", actions.setDefaultHome, Modifier.fillMaxWidth(), compact = true)
            Spacer(Modifier.height(10.dp))
        }
        Dock(dock, settings, actions)
        Spacer(Modifier.height(8.dp))
        NavStrip(actions)
        Spacer(Modifier.height(4.dp))
    }
}

sealed interface PinnedItem {
    data class App(val app: AppEntry) : PinnedItem
    data class FolderItem(val folder: Folder) : PinnedItem
}

@Composable
private fun TextClock(now: LocalDateTime, battery: BatteryInfo?, dot: Boolean, onClick: () -> Unit) {
    val c = LocalCrimson.current
    Column(
        Modifier.clickable(role = Role.Button, onClickLabel = "Open dashboard", onClick = onClick).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CText(now.format(java.time.format.DateTimeFormatter.ofPattern("EEE dd MMM", Locale.ENGLISH)).uppercase(), size = 13.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 3.sp)
        CText(
            now.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
            size = if (dot) 104.sp else 92.sp, color = c.text,
            family = if (dot) CrimsonFonts.dots else CrimsonFonts.orbitron, weight = if (dot) FontWeight.Black else FontWeight.Normal, spacing = 2.sp,
        )
        if (battery != null) CText("${battery.percent}%" + if (battery.charging) "  ·  CHARGING" else "", size = 14.sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black)
    }
}

@Composable
fun FolderTile(folder: Folder, appsByKey: Map<String, AppEntry>, settings: LauncherSettings, iconSize: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalCrimson.current
    val apps = folder.apps.mapNotNull { appsByKey[it] }.take(4)
    Column(
        modifier.clickable(role = Role.Button, onClickLabel = "Open folder ${folder.name}", onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(iconSize).neonPlate(c.accent.copy(alpha = 0.6f), c.surface, remember { ChamferShape(9.dp, tl = true, tr = true, br = true, bl = false) }, glow = 0.3f).padding(5.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                apps.chunked(2).forEach { r ->
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { r.forEach { AppIcon(it, settings.iconStyle, (iconSize - 12.dp) / 2) } }
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        CText(folder.name, Modifier.fillMaxWidth(), size = 11.5.sp, color = c.text.copy(alpha = 0.85f), align = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun StatusStrip(battery: BatteryInfo?, network: NetworkInfo, memory: MemoryInfo?, powerSave: Boolean, now: LocalDateTime, powerLabel: String) {
    val c = LocalCrimson.current
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CText("CRIMSON", size = 17.sp, color = c.accent, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 5.sp)
            Spacer(Modifier.width(8.dp))
            CText("OS·02", size = 12.sp, color = c.textDim, family = CrimsonFonts.dots, weight = FontWeight.Black)
            Spacer(Modifier.weight(1f))
            NetworkGlyph(network)
            Spacer(Modifier.width(6.dp))
            CText(network.transport, size = 12.sp, color = if (network.connected) c.text else c.textDim, family = CrimsonFonts.orbitron, spacing = 1.sp)
            Spacer(Modifier.width(12.dp))
            if (battery != null) {
                BatteryGlyph(battery.percent / 100f, battery.charging)
                Spacer(Modifier.width(6.dp))
                CText("${battery.percent}", size = 15.sp, color = c.text, family = CrimsonFonts.dots, weight = FontWeight.Black)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Indicator(if (network.validated) "LINK OK" else if (network.connected) "NO INTERNET" else "NO LINK", network.validated)
            if (battery?.charging == true) Indicator("CHG", true)
            if (powerSave) Indicator("SAVER", true, c.warn)
            Indicator(powerLabel, true, if (powerLabel == "PERFORMANCE") c.accent else c.textDim)
            if (memory?.lowMemory == true) Indicator("LOW MEM", true, c.warn)
            if (network.metered && network.connected) Indicator("METERED", false)
        }
    }
}

@Composable
private fun Indicator(text: String, on: Boolean, color: Color = LocalCrimson.current.accent) {
    val c = LocalCrimson.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(6.dp)) { drawRect(if (on) color else c.textDim.copy(alpha = 0.5f)) }
        Spacer(Modifier.width(4.dp))
        CText(text, size = 10.sp, color = if (on) c.text.copy(alpha = 0.8f) else c.textDim, family = CrimsonFonts.orbitron, spacing = 1.sp)
    }
}

@Composable
fun NetworkGlyph(n: NetworkInfo) {
    val c = LocalCrimson.current
    // Bars only reflect a real signal reading; otherwise show connected/disconnected state.
    val bars = n.signalStrength?.let { s -> when { s >= -60 -> 4; s >= -70 -> 3; s >= -80 -> 2; else -> 1 } } ?: if (n.connected) 4 else 0
    Canvas(Modifier.size(16.dp, 12.dp).semantics { contentDescription = "Network ${n.transport}" }) {
        val w = size.width / 4f
        for (i in 0 until 4) {
            val h = size.height * (i + 1) / 4f
            drawRect(if (i < bars) c.accent else c.textDim.copy(alpha = 0.3f), Offset(i * w + 1f, size.height - h), Size(w - 2.5f, h))
        }
    }
}

@Composable
fun BatteryGlyph(fraction: Float, charging: Boolean) {
    val c = LocalCrimson.current
    Canvas(Modifier.size(24.dp, 12.dp)) {
        val cap = 2.dp.toPx()
        val body = Path().apply {
            val k = 3.dp.toPx()
            moveTo(k, 0f); lineTo(size.width - cap, 0f); lineTo(size.width - cap, size.height); lineTo(0f, size.height); lineTo(0f, k); close()
        }
        drawPath(body, c.textDim, style = Stroke(1.dp.toPx()))
        drawRect(c.textDim, Offset(size.width - cap, size.height * 0.3f), Size(cap, size.height * 0.4f))
        val pad = 2.dp.toPx()
        val col = if (fraction < 0.15f && !charging) c.warn else c.accent
        drawRect(col, Offset(pad, pad), Size((size.width - cap - pad * 2) * fraction.coerceIn(0f, 1f), size.height - pad * 2))
    }
}

@Composable
private fun TelemetryStrip(battery: BatteryInfo?, memory: MemoryInfo?, storage: StorageInfo?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (battery != null) {
            MiniGauge("BATT", "${battery.percent}%", battery.percent / 100f, battery.temperatureC?.let { String.format(Locale.US, "%.1f°C", it) }, onClick, Modifier.weight(1f))
        }
        if (memory != null) {
            MiniGauge("MEM", "${(memory.usedFraction * 100).toInt()}%", memory.usedFraction, "${gb(memory.availBytes)} FREE", onClick, Modifier.weight(1f))
        }
        if (storage != null) {
            MiniGauge("STOR", "${(storage.usedFraction * 100).toInt()}%", storage.usedFraction, "${gb(storage.freeBytes, 0)} FREE", onClick, Modifier.weight(1f))
        }
    }
}

fun gb(bytes: Long, decimals: Int = 1): String = String.format(Locale.US, "%.${decimals}f GB", bytes / 1_073_741_824.0)

@Composable
private fun MiniGauge(label: String, value: String, fraction: Float, sub: String?, onClick: () -> Unit, modifier: Modifier) {
    val c = LocalCrimson.current
    val shape = remember { ChamferShape(7.dp) }
    Column(
        modifier
            .neonPlate(c.accent.copy(alpha = 0.45f), c.surface.copy(alpha = 0.75f), shape, glow = 0.2f)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 7.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            CText(label, size = 9.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.5.sp)
            Spacer(Modifier.weight(1f))
            CText(value, size = 14.sp, color = c.text, family = CrimsonFonts.dots, weight = FontWeight.Black)
        }
        Spacer(Modifier.height(5.dp))
        SegmentedBar(fraction, Modifier.fillMaxWidth(), segments = 14)
        if (sub != null) {
            Spacer(Modifier.height(4.dp))
            CText(sub, size = 10.sp, color = c.textDim, spacing = 0.5.sp)
        }
    }
}

@Composable
private fun CommandBar(onClick: () -> Unit, onAssistant: (() -> Unit)?) {
    val c = LocalCrimson.current
    val shape = remember { ChamferShape(10.dp, tl = true, tr = false, br = true, bl = false) }
    Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .fillMaxSize()
                .neonPlate(c.accent, c.surface.copy(alpha = 0.85f), shape, glow = 0.7f)
                .clickable(role = Role.Button, onClickLabel = "Open search and commands", onClick = onClick)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CText(">_", size = 15.sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black)
            Spacer(Modifier.width(10.dp))
            CText("SEARCH OR COMMAND...", Modifier.weight(1f), size = 13.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.5.sp)
        }
        if (onAssistant != null) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(46.dp)
                    .neonPlate(c.accent, c.accent.copy(alpha = 0.18f), remember { ChamferShape(10.dp, tl = false, tr = true, br = false, bl = true) }, glow = 1f)
                    .clickable(role = Role.Button, onClickLabel = "Open AI assistant", onClick = onAssistant),
                contentAlignment = Alignment.Center,
            ) { CText("AI", size = 14.sp, color = c.text, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 1.sp) }
        }
    }
}

@Composable
private fun Dock(dock: List<AppEntry>, settings: LauncherSettings, actions: HomeActions) {
    val c = LocalCrimson.current
    val shape = remember { ChamferShape(14.dp, tl = true, tr = true, br = false, bl = false) }
    Box(
        Modifier
            .fillMaxWidth()
            .neonPlate(c.accent.copy(alpha = 0.6f), c.surface.copy(alpha = 0.92f), shape, glow = 0.5f)
            .padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        if (dock.isEmpty()) {
            CText("DOCK EMPTY // LONG-PRESS AN APP → ADD TO DOCK", Modifier.fillMaxWidth().padding(8.dp), size = 11.sp, color = c.textDim, spacing = 1.sp)
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                dock.forEach { app ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        AppTile(app, settings.iconStyle, (48 * settings.iconScale).dp, { actions.launch(app) }, { actions.longPress(app) }, showLabel = false, gestures = actions.iconGestures(app))
                    }
                }
            }
        }
    }
}

/** Visible, tappable alternatives for every gesture (accessibility). */
@Composable
private fun NavStrip(actions: HomeActions) {
    val c = LocalCrimson.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        NavItem("APPS", "▲", actions.openDrawer)
        NavItem("FIND", "▼", actions.openCommand)
        NavItem("WGT", "◀", actions.openWidgets)
        NavItem("SYS", "■", actions.openDashboard)
        NavItem("CFG", "◆", actions.openSettings)
    }
}

@Composable
private fun NavItem(label: String, glyph: String, onClick: () -> Unit) {
    val c = LocalCrimson.current
    Row(
        Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CText(glyph, size = 9.sp, color = c.accent)
        Spacer(Modifier.width(4.dp))
        CText(label, size = 11.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.5.sp)
    }
}
