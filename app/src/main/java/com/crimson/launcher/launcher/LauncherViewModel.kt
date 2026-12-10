package com.crimson.launcher.launcher

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.crimson.launcher.commands.CommandAction
import com.crimson.launcher.commands.CommandContext
import com.crimson.launcher.commands.CommandEngine
import com.crimson.launcher.commands.CommandSuggestion
import com.crimson.launcher.commands.CompositeCommandEngine
import com.crimson.launcher.commands.LocalCommandEngine
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.BatteryInfo
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.MAX_DOCK
import com.crimson.launcher.domain.MAX_RECENTS
import com.crimson.launcher.domain.MemoryInfo
import com.crimson.launcher.domain.NetworkInfo
import com.crimson.launcher.domain.StorageInfo
import com.crimson.launcher.domain.move
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val container = application as CrimsonApp
    private val appRepo = container.appRepository
    private val settingsRepo = container.settingsRepository
    private val telemetry = container.telemetryRepository
    val iconCache = container.iconCache

    val apps: StateFlow<List<AppEntry>> = appRepo.apps
    val settings: StateFlow<LauncherSettings> =
        settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, LauncherSettings())

    private val visible = SharingStarted.WhileSubscribed(5_000)

    // Session history for microcharts: real samples taken while the launcher was visible.
    private val _batteryHistory = MutableStateFlow(FloatArray(0))
    val batteryHistory = _batteryHistory.asStateFlow()
    private val _memoryHistory = MutableStateFlow(FloatArray(0))
    val memoryHistory = _memoryHistory.asStateFlow()

    val battery: StateFlow<BatteryInfo?> = telemetry.battery()
        .onEach { b -> _batteryHistory.value = (_batteryHistory.value + b.percent / 100f).takeLast(48).toFloatArray() }
        .stateIn(viewModelScope, visible, null)
    val memory: StateFlow<MemoryInfo?> = telemetry.memory()
        .onEach { m -> _memoryHistory.value = (_memoryHistory.value + m.usedFraction).takeLast(48).toFloatArray() }
        .stateIn(viewModelScope, visible, null)
    val storage: StateFlow<StorageInfo?> = telemetry.storage().stateIn(viewModelScope, visible, null)
    val network: StateFlow<NetworkInfo> = telemetry.network().stateIn(viewModelScope, visible, NetworkInfo.Offline)
    val powerSave: StateFlow<Boolean> = telemetry.powerSaveMode().stateIn(viewModelScope, visible, false)
    val device = telemetry.device()

    private val engine: CommandEngine = CompositeCommandEngine(listOf(LocalCommandEngine()))

    private val _homeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val homeEvents: SharedFlow<Unit> = _homeEvents.asSharedFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            val s = settingsRepo.settings.first()
            if (s.dock == null) {
                val list = apps.first { it.isNotEmpty() }
                val suggested = SystemActions.suggestDock(getApplication(), list)
                settingsRepo.update { cur -> if (cur.dock == null) cur.copy(dock = suggested) else cur }
            }
        }
    }

    fun goHome() { _homeEvents.tryEmit(Unit) }
    fun toast(msg: String) { _messages.tryEmit(msg) }

    fun suggest(input: String): List<CommandSuggestion> = engine.suggest(input, CommandContext(apps.value))

    fun launch(app: AppEntry) {
        if (appRepo.launch(app)) {
            updateSettings { s -> s.copy(recents = (listOf(app.key) + s.recents.filter { it != app.key }).take(MAX_RECENTS)) }
        } else {
            toast("UNABLE TO OPEN ${app.label.uppercase()}")
            appRepo.refresh()
        }
    }

    fun openAppInfo(app: AppEntry) { if (!appRepo.openAppInfo(app)) toast("APP INFO UNAVAILABLE") }

    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        viewModelScope.launch { settingsRepo.update(transform) }
    }

    fun togglePin(key: String) = updateSettings { s ->
        s.copy(favorites = if (key in s.favorites) s.favorites - key else s.favorites + key)
    }
    fun movePin(key: String, delta: Int) = updateSettings { s -> s.copy(favorites = s.favorites.move(key, delta)) }

    fun toggleDock(key: String) = updateSettings { s ->
        val dock = s.dock.orEmpty()
        when {
            key in dock -> s.copy(dock = dock - key)
            dock.size >= MAX_DOCK -> { toast("DOCK FULL // MAX $MAX_DOCK"); s }
            else -> s.copy(dock = dock + key)
        }
    }
    fun moveDock(key: String, delta: Int) = updateSettings { s -> s.copy(dock = s.dock.orEmpty().move(key, delta)) }
    fun resetDock() = viewModelScope.launch {
        val suggested = SystemActions.suggestDock(getApplication(), apps.value)
        settingsRepo.update { it.copy(dock = suggested) }
    }

    /** Returns false when the action is UI-level and must be handled by the caller. */
    fun runSystemAction(action: CommandAction): Boolean {
        val ctx = getApplication<Application>()
        when (action) {
            is CommandAction.LaunchApp -> { launch(action.app); true }
            CommandAction.OpenCamera -> SystemActions.camera(ctx).also { if (!it) toast("NO CAMERA APP FOUND") }
            CommandAction.OpenSystemSettings -> SystemActions.systemSettings(ctx)
            CommandAction.OpenCalculator -> SystemActions.calculator(ctx).also { if (!it) toast("NO CALCULATOR FOUND") }
            else -> return false
        }
        return true
    }
}
