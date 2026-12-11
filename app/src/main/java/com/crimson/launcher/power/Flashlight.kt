package com.crimson.launcher.power

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Torch control via CameraManager (no camera permission needed). Callback is event driven. */
class Flashlight(context: Context) {
    private val cm = context.getSystemService(CameraManager::class.java)
    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on.asStateFlow()

    private val torchId: String? by lazy {
        runCatching {
            cm?.cameraIdList?.firstOrNull { id -> cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        }.getOrNull()?.also { id ->
            runCatching {
                cm?.registerTorchCallback(object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { if (cameraId == id) _on.value = enabled }
                }, Handler(Looper.getMainLooper()))
            }
        }
    }

    val available: Boolean get() = torchId != null

    fun set(enabled: Boolean): Boolean {
        val id = torchId ?: return false
        return runCatching { cm?.setTorchMode(id, enabled); _on.value = enabled; true }.getOrDefault(false)
    }

    fun toggle(): Boolean = set(!_on.value)
}
