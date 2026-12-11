package com.crimson.launcher.ui.lock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.LockClock
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The eight Crimson clock designs. [scale] lets previews reuse them at thumbnail size. */
@Composable
fun ClockFace(style: LockClock, now: LocalDateTime, color: Color, modifier: Modifier = Modifier, scale: Float = 1f, family: FontFamily? = null) {
    val c = LocalCrimson.current
    val hh = now.format(DateTimeFormatter.ofPattern("HH")); val mm = now.format(DateTimeFormatter.ofPattern("mm"))
    val f = family ?: CrimsonFonts.orbitron
    Box(modifier.semantics { contentDescription = "Clock ${style.title} $hh:$mm" }, contentAlignment = Alignment.Center) {
        when (style) {
            LockClock.MATRIX -> CText("$hh:$mm", size = (96 * scale).sp, color = color, family = CrimsonFonts.dots, weight = FontWeight.Black, spacing = (4 * scale).sp)
            LockClock.MONOLITH -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CText(hh, size = (124 * scale).sp, color = color, family = f, weight = FontWeight.Bold)
                CText(mm, size = (124 * scale).sp, color = color.copy(alpha = 0.55f), family = f, weight = FontWeight.Bold)
            }
            LockClock.REACTOR -> Box(contentAlignment = Alignment.Center) {
                val minuteFrac = now.minute / 60f; val hourFrac = (now.hour % 12 + now.minute / 60f) / 12f
                Canvas(Modifier.size((220 * scale).dp)) {
                    val r = size.minDimension / 2f; val w = 6.dp.toPx() * scale
                    drawCircle(color.copy(alpha = 0.15f), r - w, style = Stroke(w))
                    drawArc(color, -90f, 360f * minuteFrac, false, style = Stroke(w, cap = StrokeCap.Round), topLeft = Offset(w, w), size = androidx.compose.ui.geometry.Size(size.width - 2 * w, size.height - 2 * w))
                    val inset = w * 3.2f
                    drawArc(color.copy(alpha = 0.6f), -90f, 360f * hourFrac, false, style = Stroke(w * 0.7f, cap = StrokeCap.Round), topLeft = Offset(inset, inset), size = androidx.compose.ui.geometry.Size(size.width - 2 * inset, size.height - 2 * inset))
                }
                CText("$hh:$mm", size = (46 * scale).sp, color = c.text, family = f, weight = FontWeight.Bold)
            }
            LockClock.DIGITAL -> CText("$hh:$mm", size = (88 * scale).sp, color = color, family = FontFamily.Monospace, weight = FontWeight.Bold)
            LockClock.ANALOG -> Canvas(Modifier.size((200 * scale).dp)) {
                val r = size.minDimension / 2f; val ctr = Offset(size.width / 2f, size.height / 2f)
                for (i in 0 until 12) {
                    val a = i * PI / 6; val o = if (i % 3 == 0) 0.78f else 0.86f
                    drawLine(color.copy(alpha = if (i % 3 == 0) 1f else 0.5f), ctr + Offset((sin(a) * r * o).toFloat(), (-cos(a) * r * o).toFloat()), ctr + Offset((sin(a) * r * 0.95f).toFloat(), (-cos(a) * r * 0.95f).toFloat()), 3.dp.toPx() * scale, StrokeCap.Round)
                }
                val ha = (now.hour % 12 + now.minute / 60.0) * PI / 6; val ma = now.minute * PI / 30
                drawLine(c.text, ctr, ctr + Offset((sin(ha) * r * 0.5f).toFloat(), (-cos(ha) * r * 0.5f).toFloat()), 6.dp.toPx() * scale, StrokeCap.Round)
                drawLine(color, ctr, ctr + Offset((sin(ma) * r * 0.78f).toFloat(), (-cos(ma) * r * 0.78f).toFloat()), 4.dp.toPx() * scale, StrokeCap.Round)
                drawCircle(color, 5.dp.toPx() * scale, ctr)
            }
            LockClock.MINIMAL -> CText("$hh:$mm", size = (72 * scale).sp, color = color, family = FontFamily.SansSerif, weight = FontWeight.Light)
            LockClock.VERTICAL -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy((-18 * scale).dp)) {
                (hh + mm).forEach { ch -> CText(ch.toString(), size = (70 * scale).sp, color = color, family = f, weight = FontWeight.Bold) }
            }
            LockClock.ELEGANT -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CText(now.format(DateTimeFormatter.ofPattern("h:mm")), size = (84 * scale).sp, color = color, family = FontFamily.Serif, weight = FontWeight.Normal)
                CText(now.format(DateTimeFormatter.ofPattern("a", Locale.ENGLISH)).lowercase(), size = (20 * scale).sp, color = color.copy(alpha = 0.7f), family = FontFamily.Serif)
            }
        }
    }
}

@Composable
fun ClockInfoRow(now: LocalDateTime, battery: Int?, charging: Boolean, notifCount: Int?, media: String?, showDate: Boolean, showBattery: Boolean, scale: Float = 1f) {
    val c = LocalCrimson.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (showDate) CText(now.format(DateTimeFormatter.ofPattern("EEEE dd MMMM", Locale.ENGLISH)).uppercase(), size = (13 * scale).sp, color = c.text.copy(alpha = 0.85f), family = CrimsonFonts.orbitron, spacing = (2 * scale).sp)
        Row(horizontalArrangement = Arrangement.spacedBy((12 * scale).dp)) {
            if (showBattery && battery != null) CText("$battery%" + if (charging) " ⚡" else "", size = (13 * scale).sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black)
            if (notifCount != null && notifCount > 0) CText("$notifCount NOTIFICATIONS", size = (12 * scale).sp, color = c.textDim, spacing = (1 * scale).sp)
        }
        media?.let { CText("♪ $it", size = (12 * scale).sp, color = c.textDim) }
    }
}
