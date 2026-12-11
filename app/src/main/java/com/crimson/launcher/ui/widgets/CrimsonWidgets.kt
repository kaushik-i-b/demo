package com.crimson.launcher.ui.widgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.BatteryInfo
import com.crimson.launcher.domain.CrimsonWidget
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.domain.MemoryInfo
import com.crimson.launcher.domain.NetworkInfo
import com.crimson.launcher.domain.StorageInfo
import com.crimson.launcher.notifications.MediaInfo
import com.crimson.launcher.ui.components.AppIcon
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.components.RingGauge
import com.crimson.launcher.ui.components.SegmentedBar
import com.crimson.launcher.ui.components.neonPlate
import com.crimson.launcher.ui.home.gb
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson
import java.text.DateFormat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/** Live data for Crimson widgets. All of it is event-driven or minute-ticked; nothing polls when hidden. */
class WidgetData(
    val now: LocalDateTime,
    val battery: BatteryInfo?,
    val memory: MemoryInfo?,
    val storage: StorageInfo?,
    val network: NetworkInfo,
    val media: MediaInfo?,
    val mediaAccess: Boolean,
    val events: List<Pair<String, Long>>,
    val calendarAccess: Boolean,
    val topApps: List<AppEntry>,
    val iconStyle: IconStyle,
    val glyphAvailable: Boolean,
    val profileName: String?,
    val profiles: List<String>,
)

class WidgetCallbacks(
    val openSearch: () -> Unit,
    val openDashboard: () -> Unit,
    val launch: (AppEntry) -> Unit,
    val mediaPlay: () -> Unit,
    val mediaPause: () -> Unit,
    val mediaNext: () -> Unit,
    val mediaPrev: () -> Unit,
    val grantCalendar: () -> Unit,
    val grantMedia: () -> Unit,
    val openGlyph: () -> Unit,
    val applyProfile: (String) -> Unit,
)

@Composable
fun CrimsonWidgetView(type: CrimsonWidget, d: WidgetData, cb: WidgetCallbacks, modifier: Modifier = Modifier) {
    val c = LocalCrimson.current
    Box(
        modifier.fillMaxSize().neonPlate(c.accent.copy(alpha = 0.5f), c.surface.copy(alpha = 0.85f), remember { ChamferShape(12.dp) }, glow = 0.3f).padding(12.dp),
    ) {
        when (type) {
            CrimsonWidget.CLOCK -> Column(Modifier.align(Alignment.CenterStart)) {
                CText(d.now.format(DateTimeFormatter.ofPattern("EEEE dd MMM", Locale.ENGLISH)).uppercase(), size = 11.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 2.sp)
                CText(d.now.format(DateTimeFormatter.ofPattern("HH:mm")), size = 54.sp, color = c.text, family = CrimsonFonts.dots, weight = FontWeight.Black)
            }
            CrimsonWidget.BATTERY -> Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(86.dp), contentAlignment = Alignment.Center) {
                    RingGauge((d.battery?.percent ?: 0) / 100f, Modifier.fillMaxSize(), thickness = 7.dp)
                    CText("${d.battery?.percent ?: "--"}", size = 26.sp, color = c.text, family = CrimsonFonts.dots, weight = FontWeight.Black)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Label("BATTERY HUD")
                    CText(when { d.battery == null -> "—"; d.battery.full -> "FULL"; d.battery.charging -> "CHARGING"; else -> "ON BATTERY" }, size = 16.sp, weight = FontWeight.Bold)
                    d.battery?.temperatureC?.let { CText(String.format(Locale.US, "%.1f °C", it), size = 13.sp, color = c.textDim) }
                }
            }
            CrimsonWidget.TEMPERATURE -> Column(Modifier.align(Alignment.CenterStart)) {
                Label("BATTERY TEMP")
                CText(d.battery?.temperatureC?.let { String.format(Locale.US, "%.1f°", it) } ?: "N/A", size = 40.sp, color = c.text, family = CrimsonFonts.dots, weight = FontWeight.Black)
                CText("MEASURED BY THE BATTERY SENSOR", size = 9.sp, color = c.textDim, spacing = 1.sp)
            }
            CrimsonWidget.CHARGING -> Column(Modifier.align(Alignment.CenterStart)) {
                Label("CHARGING")
                val b = d.battery
                CText(if (b?.charging == true) "⚡ ${b.source ?: "PLUGGED"}" else if (b?.full == true) "FULL" else "NOT CHARGING", size = 22.sp, weight = FontWeight.Bold, color = if (b?.charging == true) c.accent else c.text)
                b?.chargeTimeRemainingMs?.let { CText("FULL IN ~${it / 60_000} MIN (ANDROID ESTIMATE)", size = 10.sp, color = c.textDim, spacing = 0.8.sp) }
            }
            CrimsonWidget.CALENDAR -> Column {
                Label("NEXT 7 DAYS")
                Spacer(Modifier.height(6.dp))
                if (!d.calendarAccess) NeonButton("ALLOW CALENDAR", cb.grantCalendar, compact = true)
                else if (d.events.isEmpty()) CText("NO EVENTS", size = 14.sp, color = c.textDim)
                else {
                    val df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                    d.events.forEach { (t, b) ->
                        CText(t, size = 15.sp, weight = FontWeight.Bold)
                        CText(df.format(Date(b)), size = 11.sp, color = c.textDim)
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
            CrimsonWidget.MEDIA -> Column {
                Label("MEDIA")
                if (!d.mediaAccess) { Spacer(Modifier.height(6.dp)); NeonButton("ALLOW NOTIFICATION ACCESS", cb.grantMedia, compact = true) }
                else {
                    CText(d.media?.title ?: "NOTHING PLAYING", size = 17.sp, weight = FontWeight.Bold)
                    CText(d.media?.artist ?: "", size = 12.sp, color = c.textDim)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NeonButton("◀◀", cb.mediaPrev, compact = true)
                        if (d.media?.playing == true) NeonButton("PAUSE", cb.mediaPause, active = true, compact = true) else NeonButton("PLAY", cb.mediaPlay, compact = true)
                        NeonButton("▶▶", cb.mediaNext, compact = true)
                    }
                }
            }
            CrimsonWidget.SEARCH -> Row(
                Modifier.fillMaxSize().clickable(role = Role.Button, onClickLabel = "Search", onClick = cb.openSearch),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CText(">_", size = 18.sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black)
                Spacer(Modifier.width(10.dp))
                CText("SEARCH APPS, CONTACTS, FILES…", size = 13.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.sp)
            }
            CrimsonWidget.SHORTCUTS -> Column {
                Label("MOST USED")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    d.topApps.take(5).forEach { a -> Box(Modifier.clickable(role = Role.Button) { cb.launch(a) }) { AppIcon(a, d.iconStyle, 44.dp) } }
                    if (d.topApps.isEmpty()) CText("LAUNCH A FEW APPS FIRST", size = 12.sp, color = c.textDim)
                }
            }
            CrimsonWidget.SYSTEM -> Column(Modifier.clickable(role = Role.Button, onClick = cb.openDashboard)) {
                Label("SYSTEM STATUS")
                Spacer(Modifier.height(6.dp))
                d.memory?.let { m -> Row(verticalAlignment = Alignment.CenterVertically) { CText("RAM", Modifier.width(48.dp), size = 11.sp, color = c.textDim); SegmentedBar(m.usedFraction, Modifier.weight(1f), segments = 18) } }
                Spacer(Modifier.height(6.dp))
                d.storage?.let { s -> Row(verticalAlignment = Alignment.CenterVertically) { CText("DISK", Modifier.width(48.dp), size = 11.sp, color = c.textDim); SegmentedBar(s.usedFraction, Modifier.weight(1f), segments = 18) } }
                Spacer(Modifier.height(6.dp))
                CText("${d.network.transport} · " + (if (d.network.validated) "ONLINE" else "NO INTERNET") + (d.storage?.let { " · ${gb(it.freeBytes, 0)} FREE" } ?: ""), size = 12.sp, color = c.textDim)
            }
            CrimsonWidget.GLYPH -> Column {
                Label("GLYPH MATRIX")
                Spacer(Modifier.height(6.dp))
                if (d.glyphAvailable) NeonButton("MANAGE GLYPH TOYS", cb.openGlyph, compact = true)
                else CText("NOT AVAILABLE ON THIS DEVICE / BUILD", size = 12.sp, color = c.textDim)
            }
            CrimsonWidget.PHOTO -> CText("PHOTO", size = 11.sp, color = c.textDim)
            CrimsonWidget.PROFILE -> Column {
                Label("PROFILE · ${d.profileName ?: "NONE"}")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { d.profiles.take(4).forEach { p -> NeonButton(p, { cb.applyProfile(p) }, active = p == d.profileName, compact = true) } }
            }
        }
    }
}

@Composable
private fun Label(t: String) {
    val c = LocalCrimson.current
    CText(t, size = 10.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 2.sp)
}

fun defaultSpan(type: CrimsonWidget): Pair<Int, Int> = when (type) {
    CrimsonWidget.SEARCH -> 4 to 1
    CrimsonWidget.CLOCK, CrimsonWidget.SYSTEM, CrimsonWidget.MEDIA, CrimsonWidget.SHORTCUTS, CrimsonWidget.PROFILE -> 4 to 2
    CrimsonWidget.CALENDAR -> 4 to 3
    CrimsonWidget.BATTERY -> 4 to 2
    CrimsonWidget.TEMPERATURE, CrimsonWidget.CHARGING, CrimsonWidget.GLYPH, CrimsonWidget.PHOTO -> 2 to 2
}
