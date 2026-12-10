package com.crimson.launcher.graphics

import android.annotation.SuppressLint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import java.time.LocalDateTime

/**
 * Animation time in seconds, advanced once per display frame only while [running].
 * Read it inside a draw lambda so frames invalidate drawing, not composition.
 * Frame pacing follows the display (60/90/120 Hz) via Choreographer.
 */
@Composable
fun rememberAnimationClock(running: Boolean): FloatState {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        val base = t.floatValue
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { n -> t.floatValue = base + (n - start) / 1_000_000_000f }
        }
    }
    return t
}

/** Wall clock that ticks on minute boundaries (no per-second recomposition). */
@SuppressLint("ProduceStateDoesNotAssignValue") // assigned before and inside the loop
@Composable
fun rememberMinuteClock(key: Any?): State<LocalDateTime> = produceState(LocalDateTime.now(), key) {
    value = LocalDateTime.now()
    while (true) {
        delay(60_000L - (System.currentTimeMillis() % 60_000L) + 25L)
        value = LocalDateTime.now()
    }
}
