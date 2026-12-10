package com.crimson.launcher.launcher

import android.app.Application
import com.crimson.launcher.data.AppRepository
import com.crimson.launcher.data.IconCache
import com.crimson.launcher.data.SettingsRepository
import com.crimson.launcher.data.TelemetryRepository

/** Minimal manual DI container. */
class CrimsonApp : Application() {
    val appRepository by lazy { AppRepository(this) }
    val iconCache by lazy { IconCache(this, appRepository).also { cache -> appRepository.onPackagesChanged = { cache.invalidatePackages(it) } } }
    val settingsRepository by lazy { SettingsRepository(this) }
    val telemetryRepository by lazy { TelemetryRepository(this) }
}
