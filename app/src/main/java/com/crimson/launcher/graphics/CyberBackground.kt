package com.crimson.launcher.graphics

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.crimson.launcher.domain.BackgroundMode
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Procedural cyberpunk backdrop. All geometry lives in preallocated arrays and paths that are
 * only rebuilt when the canvas size changes, so animation frames allocate (almost) nothing.
 */
class CyberBackground(seed: Int = 7) {
    private val rnd = Random(seed)
    private var w = 0f
    private var h = 0f
    private var d = 1f

    // Particles
    private val pCount = 70
    private val px = FloatArray(pCount); private val py = FloatArray(pCount)
    private val pv = FloatArray(pCount); private val ps = FloatArray(pCount); private val pp = FloatArray(pCount)

    // Digital rain
    private var cols = 0
    private var rainX = FloatArray(0); private var rainOff = FloatArray(0); private var rainSpeed = FloatArray(0); private var rainLen = IntArray(0)

    // Circuit traces
    private val traces = ArrayList<Path>()
    private val traceLen = ArrayList<Float>()
    private val traceEnds = ArrayList<Offset>()
    private val measure = PathMeasure()
    private val segment = Path()

    // Neural nodes
    private val nCount = 16
    private val nx = FloatArray(nCount); private val ny = FloatArray(nCount); private val nph = FloatArray(nCount)
    private val curX = FloatArray(nCount); private val curY = FloatArray(nCount)

    private val gridPath = Path()
    private var hair = Stroke(1f)
    private var traceStroke = Stroke(1f)
    private var pulseStroke = Stroke(2f)

    private fun ensure(size: Size, density: Float) {
        if (size.width == w && size.height == h && density == d) return
        w = size.width; h = size.height; d = density
        hair = Stroke(1f * d); traceStroke = Stroke(1.2f * d); pulseStroke = Stroke(2.5f * d)
        for (i in 0 until pCount) {
            px[i] = rnd.nextFloat() * w; py[i] = rnd.nextFloat() * h
            pv[i] = (6f + rnd.nextFloat() * 18f) * d; ps[i] = (0.8f + rnd.nextFloat() * 1.8f) * d; pp[i] = rnd.nextFloat() * 6.28f
        }
        cols = (w / (26f * d)).toInt().coerceAtLeast(4)
        rainX = FloatArray(cols) { (it + 0.5f) * w / cols }
        rainOff = FloatArray(cols) { rnd.nextFloat() * h * 1.5f }
        rainSpeed = FloatArray(cols) { (40f + rnd.nextFloat() * 90f) * d }
        rainLen = IntArray(cols) { 4 + rnd.nextInt(9) }
        buildTraces()
        for (i in 0 until nCount) { nx[i] = rnd.nextFloat() * w; ny[i] = rnd.nextFloat() * h * 0.75f; nph[i] = rnd.nextFloat() * 6.28f }
        gridPath.reset()
        val step = 28f * d
        var x = 0f
        while (x <= w) { gridPath.moveTo(x, 0f); gridPath.lineTo(x, h); x += step }
        var y = 0f
        while (y <= h) { gridPath.moveTo(0f, y); gridPath.lineTo(w, y); y += step }
    }

    private fun buildTraces() {
        traces.clear(); traceLen.clear(); traceEnds.clear()
        val grid = 18f * d
        repeat(12) {
            val p = Path()
            val fromLeft = rnd.nextBoolean()
            var x = if (fromLeft) 0f else w
            var y = (rnd.nextFloat() * h / grid).toInt() * grid
            p.moveTo(x, y)
            val steps = 3 + rnd.nextInt(4)
            for (s in 0 until steps) {
                val horizontal = s % 2 == 0
                val dist = (2 + rnd.nextInt(7)) * grid
                val dir = if (fromLeft) 1f else -1f
                if (horizontal) {
                    x += dir * dist
                } else {
                    x += dir * dist * 0.5f
                    y += if (rnd.nextBoolean()) dist else -dist
                }
                x = x.coerceIn(0f, w); y = y.coerceIn(0f, h)
                p.lineTo(x, y)
            }
            measure.setPath(p, false)
            traces += p; traceLen += measure.length; traceEnds += Offset(x, y)
        }
    }

    fun DrawScope.draw(t: Float, mode: BackgroundMode, intensity: Float, animate: Boolean, accent: Color) {
        ensure(size, density)
        if (mode == BackgroundMode.STATIC) return
        val k = intensity.coerceIn(0f, 1f)
        val time = if (animate && mode != BackgroundMode.GRID) t else 0f

        // Micro grid texture.
        drawPath(gridPath, accent.copy(alpha = 0.035f), style = hair)

        // Perspective floor grid.
        val horizon = h * 0.7f
        val vpX = w / 2f
        val gAlpha = 0.10f + 0.12f * k
        for (i in -10..10) {
            val bx = vpX + i * w * 0.16f
            drawLine(accent.copy(alpha = gAlpha * (1f - abs(i) / 12f)), Offset(vpX + i * w * 0.012f, horizon), Offset(bx, h), 1f * d)
        }
        val scroll = (time * 0.35f) % 1f
        for (j in 0 until 10) {
            val z = (j + 1f - scroll)
            val y = horizon + (h - horizon) * (1f / (1f + (10f - z) * 0.45f))
            if (y < horizon || y > h) continue
            val fade = ((y - horizon) / (h - horizon)).coerceIn(0f, 1f)
            drawLine(accent.copy(alpha = gAlpha * fade * 1.3f), Offset(0f, y), Offset(w, y), 1f * d)
        }
        drawLine(accent.copy(alpha = 0.25f * (0.5f + k)), Offset(0f, horizon), Offset(w, horizon), 1f * d)
        if (mode == BackgroundMode.GRID) return // static: drawn once, never invalidated

        // Occasional scanning light.
        val cycle = 11f
        val ph = (time % cycle) / 2.8f
        if (animate && ph < 1f) {
            val sy = ph * h
            for (i in 0 until 6) {
                drawLine(accent.copy(alpha = (0.10f - i * 0.016f) * (0.5f + k)), Offset(0f, sy - i * 3f * d), Offset(w, sy - i * 3f * d), 2f * d)
            }
        }

        if (mode == BackgroundMode.HUD) {
            // Sparse slow particles only.
            for (i in 0 until pCount step 3) drawParticle(i, time, k * 0.7f, accent)
            return
        }

        // Circuit-board traces with travelling pulses.
        for (i in traces.indices) {
            val p = traces[i]
            drawPath(p, accent.copy(alpha = 0.07f + 0.05f * k), style = traceStroke)
            val e = traceEnds[i]
            drawCircle(accent.copy(alpha = 0.25f), 2.5f * d, e)
            if (animate) {
                val len = traceLen[i]
                if (len > 0f) {
                    val head = ((time * (60f * d) + i * 137f) % (len * 1.8f))
                    if (head < len) {
                        measure.setPath(p, false)
                        segment.reset()
                        measure.getSegment((head - 40f * d).coerceAtLeast(0f), head, segment, true)
                        drawPath(segment, accent.copy(alpha = 0.55f * k + 0.15f), style = pulseStroke)
                    }
                }
            }
        }

        // Neural network.
        val maxDist = w * 0.32f
        for (i in 0 until nCount) {
            curX[i] = nx[i] + sin(time * 0.17f + nph[i]) * 18f * d
            curY[i] = ny[i] + sin(time * 0.13f + nph[i] * 1.7f) * 14f * d
        }
        for (i in 0 until nCount) {
            for (j in i + 1 until nCount) {
                val dx = curX[i] - curX[j]; val dy = curY[i] - curY[j]
                val dist = sqrt(dx * dx + dy * dy)
                if (dist < maxDist) {
                    drawLine(accent.copy(alpha = (1f - dist / maxDist) * 0.12f * (0.4f + k)), Offset(curX[i], curY[i]), Offset(curX[j], curY[j]), 1f * d)
                }
            }
            drawCircle(accent.copy(alpha = 0.35f), 2f * d, Offset(curX[i], curY[i]))
        }

        // Digital rain (bit blocks, no text shaping per frame).
        val cell = 7f * d
        val block = 3.2f * d
        for (cI in 0 until cols) {
            if (cI % 2 == 1 && k < 0.5f) continue
            val head = (rainOff[cI] + time * rainSpeed[cI]) % (h * 1.5f)
            val n = rainLen[cI]
            for (s in 0 until n) {
                val y = head - s * cell
                if (y < 0f || y > h) continue
                val a = (if (s == 0) 0.55f else 0.28f * (1f - s.toFloat() / n)) * (0.35f + 0.65f * k)
                val wide = ((cI * 31 + s * 17 + (time * 3f).toInt()) % 3) != 0
                drawRect(accent.copy(alpha = a), Offset(rainX[cI] - block / 2, y), Size(if (wide) block else block * 0.5f, block))
            }
        }

        // Particles.
        for (i in 0 until pCount) drawParticle(i, time, k, accent)
    }

    private fun DrawScope.drawParticle(i: Int, time: Float, k: Float, accent: Color) {
        val y = (py[i] - time * pv[i]) % h
        val yy = if (y < 0) y + h else y
        val x = px[i] + sin(time * 0.3f + pp[i]) * 10f * d
        val tw = 0.35f + 0.65f * (0.5f + 0.5f * sin(time * 1.3f + pp[i]))
        drawCircle(accent.copy(alpha = 0.45f * tw * (0.3f + 0.7f * k)), ps[i], Offset(x, yy))
    }
}
