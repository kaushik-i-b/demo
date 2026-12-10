package com.crimson.launcher.graphics

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The central command HUD. Stateless renderer; strokes and paths are preallocated
 * so a frame only issues draw calls (no per-frame object churn beyond Compose internals).
 *
 * @param t animation clock in seconds (frozen when motion is off)
 * @param motion 0..1 animation intensity
 * @param battery 0..1, or -1 when unknown
 * @param secondFraction 0..1 position of the seconds marker, or -1 to hide
 */
class HudRenderer {
    private val marker = Path()
    private val bracket = Path()
    private var lastDensity = -1f
    private lateinit var thin: Stroke
    private lateinit var hair: Stroke
    private lateinit var mid: Stroke
    private lateinit var thick: Stroke
    private lateinit var heavy: Stroke

    private fun ensure(d: Float) {
        if (d == lastDensity) return
        lastDensity = d
        hair = Stroke(0.75f * d)
        thin = Stroke(1.2f * d)
        mid = Stroke(2.5f * d, cap = StrokeCap.Butt)
        thick = Stroke(5f * d, cap = StrokeCap.Butt)
        heavy = Stroke(9f * d, cap = StrokeCap.Butt)
    }

    fun DrawScope.draw(
        t: Float, motion: Float, battery: Float, charging: Boolean, secondFraction: Float,
        accent: Color, deep: Color, dim: Color,
    ) {
        ensure(density)
        val c = center
        val r = min(size.width, size.height) / 2f * 0.97f
        val pulse = 0.5f + 0.5f * sin(t * 1.6f)
        val m = motion

        // 1. Outer radial tick ring, drifting very slowly.
        rotate(-t * 1.5f * m, c) {
            val n = 120
            for (i in 0 until n) {
                val a = (i * 360f / n) * DEG
                val major = i % 10 == 0
                val mid5 = i % 5 == 0
                val r0 = r * if (major) 0.905f else if (mid5) 0.925f else 0.94f
                val ca = cos(a); val sa = sin(a)
                drawLine(
                    if (major) accent else dim.copy(alpha = if (mid5) 0.55f else 0.3f),
                    Offset(c.x + ca * r0, c.y + sa * r0), Offset(c.x + ca * r * 0.96f, c.y + sa * r * 0.96f),
                    if (major) 2f * density else 1f * density,
                )
            }
        }
        drawCircle(accent.copy(alpha = 0.22f), r * 0.985f, c, style = hair)

        // 2. Rotating segmented arcs.
        val r2 = r * 0.85f
        val tl2 = Offset(c.x - r2, c.y - r2); val sz2 = Size(r2 * 2, r2 * 2)
        rotate(t * 9f * m, c) {
            for (i in 0 until 6) drawArc(accent.copy(alpha = 0.85f), i * 60f, 34f, false, tl2, sz2, style = mid)
            for (i in 0 until 6) drawArc(deep.copy(alpha = 0.9f), i * 60f + 38f, 6f, false, tl2, sz2, style = mid)
        }
        val r2b = r * 0.81f
        rotate(-t * 14f * m, c) {
            drawArc(accent.copy(alpha = 0.5f), 20f, 70f, false, Offset(c.x - r2b, c.y - r2b), Size(r2b * 2, r2b * 2), style = hair)
            drawArc(accent.copy(alpha = 0.5f), 200f, 70f, false, Offset(c.x - r2b, c.y - r2b), Size(r2b * 2, r2b * 2), style = hair)
        }

        // 3. Battery ring: 270° segmented sweep.
        val r3 = r * 0.72f
        val tl3 = Offset(c.x - r3, c.y - r3); val sz3 = Size(r3 * 2, r3 * 2)
        val segs = 54
        val per = 270f / segs
        val lit = if (battery >= 0f) (battery * segs) else 0f
        for (i in 0 until segs) {
            val on = i < lit
            val head = on && i >= lit - 1f
            val col = when {
                !on -> dim.copy(alpha = 0.14f)
                head && charging -> accent.copy(alpha = 0.55f + 0.45f * pulse)
                battery in 0f..0.15f -> Color(0xFFFFB020)
                else -> accent
            }
            drawArc(col, 135f + i * per, per * 0.66f, false, tl3, sz3, style = thick)
        }
        // End caps of the gauge.
        for (endA in floatArrayOf(135f, 45f)) {
            val a = endA * DEG
            drawLine(accent, Offset(c.x + cos(a) * r3 * 0.9f, c.y + sin(a) * r3 * 0.9f), Offset(c.x + cos(a) * r3 * 1.1f, c.y + sin(a) * r3 * 1.1f), 2f * density)
        }

        // 4. Seconds marker on its own orbit.
        if (secondFraction >= 0f) {
            val r4 = r * 0.78f
            val a = (secondFraction * 360f - 90f) * DEG
            val px = c.x + cos(a) * r4; val py = c.y + sin(a) * r4
            val k = 5f * density
            marker.reset()
            marker.moveTo(px + cos(a) * k, py + sin(a) * k)
            marker.lineTo(px + cos(a + 2.4f) * k, py + sin(a + 2.4f) * k)
            marker.lineTo(px + cos(a - 2.4f) * k, py + sin(a - 2.4f) * k)
            marker.close()
            drawPath(marker, accent)
        }

        // 5. Inner rings and pulse.
        val r5 = r * 0.6f
        drawCircle(dim.copy(alpha = 0.25f), r5, c, style = hair)
        drawCircle(accent.copy(alpha = 0.05f + 0.06f * pulse * m), r * 0.56f, c)
        rotate(t * 22f * m, c) {
            val tl5 = Offset(c.x - r5, c.y - r5); val sz5 = Size(r5 * 2, r5 * 2)
            drawArc(accent, -30f, 24f, false, tl5, sz5, style = thin)
            drawArc(accent, 150f, 24f, false, tl5, sz5, style = thin)
        }
        val r6 = r * 0.53f
        rotate(-t * 6f * m, c) {
            val n = 72
            for (i in 0 until n step 2) {
                val a = i * 5f * DEG
                drawLine(dim.copy(alpha = 0.35f), Offset(c.x + cos(a) * r6, c.y + sin(a) * r6), Offset(c.x + cos(a) * r6 * 0.97f, c.y + sin(a) * r6 * 0.97f), 1f * density)
            }
        }

        // 6. Targeting brackets (breathing).
        val rb = r * (0.47f + 0.012f * pulse * m)
        val len = r * 0.08f
        for (q in 0 until 4) {
            val a = (45f + q * 90f) * DEG
            val bx = c.x + cos(a) * rb; val by = c.y + sin(a) * rb
            val sx = if (cos(a) > 0) -1f else 1f
            val sy = if (sin(a) > 0) -1f else 1f
            bracket.reset()
            bracket.moveTo(bx + sx * len, by); bracket.lineTo(bx, by); bracket.lineTo(bx, by + sy * len)
            drawPath(bracket, accent.copy(alpha = 0.9f), style = mid)
        }

        // 7. Cardinal crosshair spokes.
        for (q in 0 until 4) {
            val a = q * 90f * DEG
            drawLine(accent.copy(alpha = 0.7f), Offset(c.x + cos(a) * r * 0.985f, c.y + sin(a) * r * 0.985f), Offset(c.x + cos(a) * r * 1.03f, c.y + sin(a) * r * 1.03f), 2f * density)
            drawLine(dim.copy(alpha = 0.5f), Offset(c.x + cos(a) * r * 0.6f, c.y + sin(a) * r * 0.6f), Offset(c.x + cos(a) * r * 0.66f, c.y + sin(a) * r * 0.66f), 1f * density)
        }

        // 8. Faint sweeping scan sector.
        if (m > 0f) {
            val sweep = (t * 40f) % 360f
            drawArc(accent.copy(alpha = 0.07f * m), sweep, 28f, true, Offset(c.x - r * 0.85f, c.y - r * 0.85f), Size(r * 1.7f, r * 1.7f))
        }
    }

    companion object { private const val DEG = (PI / 180.0).toFloat() }
}
