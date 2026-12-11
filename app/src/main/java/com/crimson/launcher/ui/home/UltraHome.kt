package com.crimson.launcher.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.BatteryInfo
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.ui.components.AppIcon
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.theme.CrimsonFonts
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class UltraActions(
    val launch: (AppEntry) -> Unit,
    val toggleTorch: (() -> Unit)?,
    val emergency: () -> Unit,
    val allApps: () -> Unit,
    val exit: () -> Unit,
    val androidSaver: () -> Unit,
)

/**
 * Ultra saver home: pure black, no animation, no telemetry sampling, static monochrome icons,
 * only essential apps. Everything else stays reachable through ALL APPS.
 */
@Composable
fun UltraHome(now: LocalDateTime, battery: BatteryInfo?, essentials: List<AppEntry>, torchOn: Boolean, actions: UltraActions) {
    val dim = Color(0xFF9A9AA2)
    val white = Color(0xFFE6E6EA)
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 22.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CText("ULTRA", size = 14.sp, color = white, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 5.sp)
            Spacer(Modifier.width(8.dp))
            CText("SAVER", size = 14.sp, color = dim, family = CrimsonFonts.orbitron, spacing = 5.sp)
            Spacer(Modifier.weight(1f))
            battery?.let { CText("${it.percent}%" + if (it.charging) " ⚡" else "", size = 18.sp, color = white, family = CrimsonFonts.dots, weight = FontWeight.Black) }
        }
        Spacer(Modifier.height(28.dp))
        CText(now.format(DateTimeFormatter.ofPattern("HH:mm")), size = 84.sp, color = white, family = CrimsonFonts.dots, weight = FontWeight.Black)
        CText(now.format(DateTimeFormatter.ofPattern("EEEE dd MMMM", Locale.ENGLISH)).uppercase(), size = 13.sp, color = dim, family = CrimsonFonts.orbitron, spacing = 2.sp)
        Spacer(Modifier.height(30.dp))
        essentials.forEach { app ->
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { actions.launch(app) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(app, IconStyle.STEALTH, 34.dp)
                Spacer(Modifier.width(16.dp))
                CText(app.label.uppercase(), size = 19.sp, color = white, family = CrimsonFonts.orbitron, spacing = 1.5.sp)
            }
        }
        if (actions.toggleTorch != null) {
            UltraRow(if (torchOn) "FLASHLIGHT · ON" else "FLASHLIGHT", white, actions.toggleTorch)
        }
        UltraRow("ALL APPS", white, actions.allApps)
        UltraRow("EMERGENCY DIALER", Color(0xFFFF4A4A), actions.emergency)
        UltraRow("ANDROID BATTERY SAVER", dim, actions.androidSaver)
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .border(1.5.dp, white)
                .clickable(role = Role.Button, onClickLabel = "Exit Ultra mode", onClick = actions.exit)
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) { CText("EXIT ULTRA MODE", size = 16.sp, color = white, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 3.sp) }
        Spacer(Modifier.height(12.dp))
        CText(
            "CALLS, ALARMS AND NOTIFICATIONS WORK NORMALLY. ULTRA ONLY TURNS OFF CRIMSON'S OWN EFFECTS, AI, INDEXING AND WIDGETS.",
            size = 10.sp, color = dim, spacing = 0.8.sp, maxLines = 3,
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun UltraRow(label: String, color: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CText("›", size = 18.sp, color = color)
        Spacer(Modifier.width(18.dp))
        CText(label, size = 17.sp, color = color, family = CrimsonFonts.orbitron, spacing = 1.5.sp)
    }
}
