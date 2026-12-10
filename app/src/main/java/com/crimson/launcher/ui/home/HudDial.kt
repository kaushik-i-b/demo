package com.crimson.launcher.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.BatteryInfo
import com.crimson.launcher.graphics.HudRenderer
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
private val dayFmt = DateTimeFormatter.ofPattern("EEE dd MMM", Locale.ENGLISH)

@Composable
fun HudDial(
    diameter: Dp,
    now: LocalDateTime,
    battery: BatteryInfo?,
    clock: FloatState,
    animate: Boolean,
    motion: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalCrimson.current
    val renderer = remember { HudRenderer() }
    val density = LocalDensity.current
    val timeSize = with(density) { (diameter * 0.17f).toSp() }
    val label = "Time ${now.format(timeFmt)}" + (battery?.let { ", battery ${it.percent} percent" } ?: "")
    Box(
        modifier
            .semantics { contentDescription = label }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val t = clock.floatValue
            val sec = if (animate) ((System.currentTimeMillis() % 60_000L) / 60_000f) else -1f
            with(renderer) {
                draw(
                    t = t, motion = if (animate) motion else 0f,
                    battery = battery?.let { it.percent / 100f } ?: -1f,
                    charging = battery?.charging == true,
                    secondFraction = sec,
                    accent = c.accent, deep = c.accentDeep, dim = c.textDim,
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CText(now.format(dayFmt).uppercase(), size = 12.sp, color = c.textDim, family = CrimsonFonts.orbitron, weight = FontWeight.SemiBold, spacing = 2.5.sp)
            CText(now.format(timeFmt), size = timeSize, color = c.text, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 1.sp)
            Spacer(Modifier.height(2.dp))
            val b = battery
            if (b != null) {
                val state = when {
                    b.full -> "FULL"
                    b.charging -> "CHARGING" + (b.source?.let { " · $it" } ?: "")
                    else -> "PWR"
                }
                CText("${b.percent}%", size = 20.sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black)
                CText(state, size = 10.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 2.sp)
            }
        }
    }
}
