package com.crimson.launcher.ui.charge

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.BatteryInfo
import com.crimson.launcher.domain.ChargeMath
import com.crimson.launcher.domain.ChargeSettings
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.photos.LocalPhotoUi
import com.crimson.launcher.photos.PhotoBackground
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.CrimsonSwitch
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.lock.ClockFace
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson
import java.time.LocalDateTime
import java.util.Locale

class ChargeActions(val update: ((ChargeSettings) -> ChargeSettings) -> Unit, val openScreenSaverSettings: () -> Unit, val close: () -> Unit)

/**
 * Crimson Charge. Every number comes from Android (BatteryManager / battery broadcast); nothing is
 * estimated by Crimson. Holds no wake lock and never forces the screen on: inside the launcher the
 * normal screen timeout applies; as a screen saver Android decides when it shows.
 */
@Composable
fun ChargeScreen(s: LauncherSettings, b: BatteryInfo?, history: FloatArray, now: LocalDateTime, powerSave: Boolean, glyphAvailable: Boolean, a: ChargeActions?, dream: Boolean = false) {
    val c = LocalCrimson.current
    val cs = s.charge
    val photo = s.photos.homePhoto?.takeIf { cs.usePhoto && LocalPhotoUi.current?.store?.exists(it) == true }
    Box(Modifier.fillMaxSize().background(if (cs.amoled) Color.Black else c.background).semantics { contentDescription = "Crimson Charge" }) {
        if (photo != null) PhotoBackground(photo, s.photos.homeTransform, 0.6f, 2, null, darkText = false)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!dream && a != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                CText("CRIMSON CHARGE", size = 14.sp, color = c.accent, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 3.sp)
                NeonButton("CLOSE", a.close, compact = true)
            }
            Spacer(Modifier.height(18.dp))
            ClockFace(cs.clock, now, c.text, scale = 0.7f)
            Spacer(Modifier.weight(1f))
            val pct = b?.percent ?: 0
            val animate = cs.animation && b?.charging == true && !powerSave && !dream
            val sweep = if (animate) {
                val t = rememberInfiniteTransition(label = "charge")
                t.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "sweep").value
            } else 0f
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(230.dp)) {
                    val w = 10.dp.toPx(); val inset = w / 2
                    val arc = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
                    drawArc(c.accent.copy(alpha = 0.15f), -90f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
                    drawArc(c.accent, -90f, 360f * pct / 100f, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
                    if (animate) drawArc(Color.White.copy(alpha = 0.5f), -90f + 360f * pct / 100f * sweep, 8f, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CText(if (b == null) "--" else "$pct", size = 72.sp, color = c.text, family = CrimsonFonts.dots, weight = FontWeight.Black)
                    CText("%", size = 16.sp, color = c.textDim)
                }
            }
            Spacer(Modifier.height(14.dp))
            val status = when { b == null -> "READING BATTERY…"; b.full -> "FULLY CHARGED"; b.charging -> "CHARGING · ${b.source ?: "PLUGGED IN"}"; else -> "ON BATTERY" }
            CText(status, size = 15.sp, color = if (b?.charging == true) c.accent else c.text, family = CrimsonFonts.orbitron, spacing = 2.sp)
            if (b?.charging == true) CText(ChargeMath.format(ChargeMath.minutesToFull(b.chargeTimeRemainingMs)), size = 12.sp, color = c.textDim, spacing = 1.sp)
            b?.temperatureC?.let { CText(String.format(Locale.US, "BATTERY %.1f °C", it), size = 12.sp, color = c.textDim, spacing = 1.sp) }
            if (cs.showHistory && history.size > 1) {
                Spacer(Modifier.height(14.dp))
                CText("LEVEL SINCE CRIMSON STARTED", size = 9.sp, color = c.textDim, spacing = 1.sp)
                Canvas(Modifier.fillMaxWidth().height(46.dp).padding(top = 4.dp)) {
                    val p = Path(); val step = size.width / (history.size - 1)
                    history.forEachIndexed { i, v -> val x = i * step; val y = size.height * (1 - v); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }
                    drawPath(p, c.accent, style = Stroke(2.dp.toPx()))
                }
            }
            Spacer(Modifier.weight(1f))
            if (!dream && a != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeonButton(if (cs.amoled) "AMOLED ✓" else "AMOLED", { a.update { it.copy(amoled = !it.amoled) } }, compact = true)
                    NeonButton(if (cs.usePhoto) "PHOTO ✓" else "PHOTO", { a.update { it.copy(usePhoto = !it.usePhoto) } }, compact = true)
                    NeonButton(if (cs.animation) "ANIMATION ✓" else "ANIMATION", { a.update { it.copy(animation = !it.animation) } }, compact = true)
                }
                Spacer(Modifier.height(8.dp))
                NeonButton("USE AS ANDROID SCREEN SAVER ↗", a.openScreenSaverSettings, compact = true)
                CText("NO WAKE LOCKS: THE NORMAL SCREEN TIMEOUT APPLIES. AS A SCREEN SAVER, ANDROID DECIDES WHEN IT SHOWS (WHILE CHARGING/DOCKED).", Modifier.padding(top = 6.dp), size = 9.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 3)
                if (glyphAvailable) CText("GLYPH: USE THE GLYPH PANEL'S BATTERY TOY TO MIRROR CHARGE ON THE MATRIX.", size = 9.sp, color = c.textDim, maxLines = 2)
            }
        }
    }
}
