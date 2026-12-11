package com.crimson.launcher.glyph

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.PI

/**
 * Pure frame builders for the 25×25 Phone (3) Glyph Matrix (row-major brightness values).
 * Static frames only — Crimson never runs a continuous LED animation.
 */
object GlyphFrames {
    const val SIZE = 25
    const val ON = 255
    const val DIM = 70

    private val font3x5 = mapOf(
        '0' to "111101101101111", '1' to "010110010010111", '2' to "111001111100111", '3' to "111001111001111",
        '4' to "101101111001001", '5' to "111100111001111", '6' to "111100111101111", '7' to "111001010010010",
        '8' to "111101111101111", '9' to "111101111001111", ':' to "000010000010000", '%' to "101001010100101",
    )

    fun blank() = IntArray(SIZE * SIZE)

    /** Pixels inside the round matrix (corners of the 25×25 grid are not populated on Phone (3)). */
    fun inCircle(x: Int, y: Int, n: Int = SIZE): Boolean = hypot(x - (n - 1) / 2.0, y - (n - 1) / 2.0) <= n / 2.0

    fun text(frame: IntArray, s: String, top: Int, value: Int = ON, n: Int = SIZE) {
        val width = s.length * 4 - 1
        var x0 = (n - width) / 2
        for (ch in s) {
            val g = font3x5[ch]
            if (g != null) for (i in 0 until 15) if (g[i] == '1') {
                val x = x0 + i % 3; val y = top + i / 3
                if (x in 0 until n && y in 0 until n) frame[y * n + x] = value
            }
            x0 += 4
        }
    }

    /** Battery: percentage digits plus a ring that fills clockwise; a bolt mark when charging. */
    fun battery(percent: Int, charging: Boolean, n: Int = SIZE): IntArray {
        val f = IntArray(n * n)
        val p = percent.coerceIn(0, 100)
        val c = (n - 1) / 2.0
        for (y in 0 until n) for (x in 0 until n) {
            val r = hypot(x - c, y - c)
            if (r in (n / 2.0 - 1.6)..(n / 2.0 - 0.4)) {
                val ang = (atan2(x - c, -(y - c)) + 2 * PI) % (2 * PI)
                f[y * n + x] = if (ang / (2 * PI) * 100 <= p) ON else DIM / 3
            }
        }
        text(f, if (p == 100) "100" else p.toString(), top = 9, n = n)
        if (charging) { // small bolt under the digits
            listOf(12 to 16, 11 to 17, 12 to 17, 13 to 17, 12 to 18).forEach { (x, y) -> f[y * n + x] = ON }
        }
        return f
    }

    fun clock(hour: Int, minute: Int, n: Int = SIZE): IntArray {
        val f = IntArray(n * n)
        text(f, "%02d".format(hour), top = 5, n = n)
        text(f, "%02d".format(minute), top = 14, n = n)
        return f
    }

    /** Crimson "C" mark used by the app-matrix test. */
    fun logo(n: Int = SIZE): IntArray {
        val f = IntArray(n * n)
        for (y in 6..18) for (x in 6..18) {
            val edge = (y == 6 || y == 18) && x in 8..17 || x == 6 && y in 8..16 || (x == 7 && (y == 7 || y == 17))
            if (edge) f[y * n + x] = ON
        }
        for (y in 11..13) for (x in 15..17) f[y * n + x] = ON
        return f
    }
}
