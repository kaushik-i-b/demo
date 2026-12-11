package com.crimson.launcher.perf

import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class FrameStats(val frames: Int = 0, val p50Ms: Float = 0f, val p90Ms: Float = 0f, val p99Ms: Float = 0f, val over16: Int = 0, val over8: Int = 0, val running: Boolean = false)

/**
 * Real frame timings from Android's FrameMetrics (TOTAL_DURATION per rendered frame).
 * Off by default; the user turns it on in the Performance Lab, so it costs nothing normally.
 */
object FrameMonitor {
    private var thread: HandlerThread? = null
    private var window: Window? = null
    private val samples = FloatArray(4096)
    private var count = 0
    private val _stats = MutableStateFlow(FrameStats())
    val stats: StateFlow<FrameStats> = _stats.asStateFlow()

    private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
        val ms = metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000f
        synchronized(samples) { samples[count % samples.size] = ms; count++ }
        if (count % 30 == 0) publish()
    }

    fun start(w: Window) {
        if (window != null) return
        synchronized(samples) { count = 0 }
        val t = HandlerThread("crimson-frames").also { it.start() }
        thread = t
        window = w
        runCatching { w.addOnFrameMetricsAvailableListener(listener, Handler(t.looper)) }
        _stats.value = FrameStats(running = true)
    }

    fun stop() {
        window?.let { runCatching { it.removeOnFrameMetricsAvailableListener(listener) } }
        window = null
        thread?.quitSafely(); thread = null
        publish(running = false)
    }

    private fun publish(running: Boolean = window != null) {
        val arr = synchronized(samples) { samples.copyOf(minOf(count, samples.size)) }
        if (arr.isEmpty()) { _stats.value = FrameStats(running = running); return }
        arr.sort()
        fun pct(p: Float) = arr[((arr.size - 1) * p).toInt()]
        _stats.value = FrameStats(arr.size, pct(0.5f), pct(0.9f), pct(0.99f), arr.count { it > 16.7f }, arr.count { it > 8.4f }, running)
    }
}

/** Crimson-owned background work, listed honestly in the Performance Lab. */
object JobRegistry {
    data class Entry(val name: String, val state: String)
}
