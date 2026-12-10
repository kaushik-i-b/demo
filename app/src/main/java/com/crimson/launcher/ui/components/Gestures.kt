package com.crimson.launcher.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import kotlin.math.abs

enum class SwipeDirection { UP, DOWN, LEFT, RIGHT }

/**
 * Four-way swipe detection that leaves the system gesture zones alone: touches starting in the
 * left/right back-gesture edges or the bottom home-gesture bar are ignored entirely, so Android
 * navigation always wins. Children that consume a gesture (scrolling lists, sliders) also win.
 */
fun Modifier.launcherSwipes(enabled: Boolean, onSwipe: (SwipeDirection) -> Unit): Modifier =
    if (!enabled) this else pointerInput(Unit) {
        val edge = 30.dp.toPx()
        val bottom = 56.dp.toPx()
        val top = 36.dp.toPx()
        val threshold = 56.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val p = down.position
            if (p.x < edge || p.x > size.width - edge || p.y > size.height - bottom || p.y < top) return@awaitEachGesture
            var total = Offset.Zero
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                if (change.isConsumed) break
                total += change.positionChange()
                if (total.getDistance() > threshold) {
                    val dir = if (abs(total.x) > abs(total.y) * 1.2f) {
                        if (total.x < 0) SwipeDirection.LEFT else SwipeDirection.RIGHT
                    } else if (abs(total.y) > abs(total.x) * 1.2f) {
                        if (total.y < 0) SwipeDirection.UP else SwipeDirection.DOWN
                    } else null
                    if (dir != null) {
                        change.consume()
                        onSwipe(dir)
                        while (true) {
                            val e = awaitPointerEvent()
                            e.changes.forEach { it.consume() }
                            if (e.changes.none { it.pressed }) break
                        }
                    }
                    break
                }
            }
        }
    }
