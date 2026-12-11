package com.crimson.launcher.perf

import android.os.Process
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Measured (not estimated) launcher timings for this process. In-memory only. */
data class PerfSnapshot(
    val coldStartMs: Long? = null,
    val activityToFirstFrameMs: Long? = null,
    val lastWarmStartMs: Long? = null,
    val searchSamples: List<Long> = emptyList(),
)

object PerfStats {
    private val _state = MutableStateFlow(PerfSnapshot())
    val state: StateFlow<PerfSnapshot> = _state.asStateFlow()

    private fun onNextDraw(view: View, block: () -> Unit) {
        val vto = view.viewTreeObserver
        val l = object : ViewTreeObserver.OnDrawListener {
            var done = false
            override fun onDraw() {
                if (done) return
                done = true
                view.post { runCatching { view.viewTreeObserver.removeOnDrawListener(this) }; block() }
            }
        }
        runCatching { vto.addOnDrawListener(l) }
    }

    /** Cold start = process start → first frame (Process.getStartUptimeMillis, API 24+). */
    fun markFirstFrame(view: View, cold: Boolean, startUptime: Long) {
        onNextDraw(view) {
            val now = SystemClock.uptimeMillis()
            _state.value = _state.value.copy(
                coldStartMs = if (cold) now - Process.getStartUptimeMillis() else _state.value.coldStartMs,
                activityToFirstFrameMs = now - startUptime,
            )
        }
    }

    fun markWarmStart(view: View, restartUptime: Long) {
        onNextDraw(view) { _state.value = _state.value.copy(lastWarmStartMs = SystemClock.uptimeMillis() - restartUptime) }
    }

    fun recordSearch(ms: Long) {
        _state.value = _state.value.copy(searchSamples = (_state.value.searchSamples + ms).takeLast(50))
    }
}
