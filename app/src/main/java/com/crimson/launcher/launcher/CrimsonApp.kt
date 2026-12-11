package com.crimson.launcher.launcher

import android.app.Application
import android.os.SystemClock
import com.crimson.launcher.data.AppRepository
import com.crimson.launcher.data.IconCache
import com.crimson.launcher.data.SettingsRepository
import com.crimson.launcher.data.TelemetryRepository
import com.crimson.launcher.icons.IconPacks
import com.crimson.launcher.power.Flashlight

/** Minimal manual DI container. Everything is lazy: disabled modules never initialise. */
class CrimsonApp : Application() {
    /** Process start → Application.onCreate, used by Performance Lab. */
    var appCreateUptime = 0L
        private set

    override fun onCreate() {
        super.onCreate()
        appCreateUptime = SystemClock.uptimeMillis()
    }

    val appRepository by lazy { AppRepository(this) }
    val iconPacks by lazy { IconPacks(this) }
    val iconCache by lazy { IconCache(this, appRepository, iconPacks).also { cache -> appRepository.onPackagesChanged = { cache.invalidatePackages(it) } } }
    val settingsRepository by lazy { SettingsRepository(this) }
    val telemetryRepository by lazy { TelemetryRepository(this) }
    val flashlight by lazy { Flashlight(this) }
    val searchDb by lazy { com.crimson.launcher.search.SearchDb(this) }
    val documentIndexer by lazy { com.crimson.launcher.search.DocumentIndexer(this, searchDb) }
    val photoStore by lazy { com.crimson.launcher.photos.PhotoStore(this) }
    @Volatile var photoStoreReady = false
    val widgetHost by lazy { com.crimson.launcher.widgets.WidgetHostManager(this) }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        iconCache.trim(level)
        if (photoStoreReady) photoStore.trim(level)
    }
}
