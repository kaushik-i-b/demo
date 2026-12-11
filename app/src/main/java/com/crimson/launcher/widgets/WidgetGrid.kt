package com.crimson.launcher.widgets

import com.crimson.launcher.domain.WidgetSlot

/** A slot positioned on the widget grid (cells). */
data class Placed(val slot: WidgetSlot, val x: Int, val y: Int)

/** First-fit packing onto a fixed-column grid: deterministic, so layouts persist as an ordered list. */
object WidgetGrid {
    const val COLUMNS = 4

    fun pack(slots: List<WidgetSlot>, cols: Int = COLUMNS): List<Placed> {
        val occupied = ArrayList<BooleanArray>()
        fun free(x: Int, y: Int, w: Int, h: Int): Boolean {
            for (yy in y until y + h) {
                while (occupied.size <= yy) occupied.add(BooleanArray(cols))
                for (xx in x until x + w) if (occupied[yy][xx]) return false
            }
            return true
        }
        return slots.map { s ->
            val w = s.spanX.coerceIn(1, cols)
            val h = s.spanY.coerceIn(1, 6)
            var y = 0
            while (true) {
                val x = (0..cols - w).firstOrNull { free(it, y, w, h) }
                if (x != null) {
                    for (yy in y until y + h) for (xx in x until x + w) occupied[yy][xx] = true
                    return@map Placed(s.copy(spanX = w, spanY = h), x, y)
                }
                y++
            }
            @Suppress("UNREACHABLE_CODE") Placed(s, 0, 0)
        }
    }

    fun rows(placed: List<Placed>): Int = placed.maxOfOrNull { it.y + it.slot.spanY } ?: 0
}
