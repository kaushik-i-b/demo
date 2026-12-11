package com.crimson.launcher.power

import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.crimson.launcher.domain.PowerMode
import com.crimson.launcher.domain.PowerRules
import com.crimson.launcher.intelligence.Assistants
import com.crimson.launcher.launcher.CrimsonApp
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Quick Settings tile: toggles Crimson Ultra. Runs only while the shade is open. */
class UltraTileService : TileService() {
    private val scope = MainScope()
    private val repo get() = (application as CrimsonApp).settingsRepository

    override fun onStartListening() {
        scope.launch { render(repo.settings.first().power.mode == PowerMode.ULTRA) }
    }

    override fun onClick() {
        scope.launch {
            var ultra = false
            repo.update { s -> PowerRules.toggleUltra(s, null).also { ultra = it.power.mode == PowerMode.ULTRA } }
            render(ultra)
        }
    }

    private fun render(ultra: Boolean) {
        qsTile?.apply {
            state = if (ultra) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= 29) subtitle = if (ultra) "On" else "Off"
            updateTile()
        }
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}

/** Quick Settings tile: opens the preferred AI assistant. */
class AssistantTileService : TileService() {
    private val scope = MainScope()

    override fun onClick() {
        scope.launch {
            val app = application as CrimsonApp
            val s = app.settingsRepository.settings.first()
            if (!s.ai.enabled) return@launch
            val intent = Assistants.intentFor(this@AssistantTileService, s.ai.assistant) ?: return@launch
            runCatching {
                if (Build.VERSION.SDK_INT >= 34) {
                    startActivityAndCollapse(PendingIntent.getActivity(this@AssistantTileService, 7, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                } else {
                    @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
                    startActivityAndCollapse(intent)
                }
            }
        }
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
