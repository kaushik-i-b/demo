package com.crimson.launcher.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.migrations.SharedPreferencesMigration
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.crimson.launcher.domain.BackgroundMode
import com.crimson.launcher.domain.GestureAction
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.ThemePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private object K {
    val theme = stringPreferencesKey("theme")
    val hue = floatPreferencesKey("custom_hue")
    val iconStyle = stringPreferencesKey("icon_style")
    val iconScale = floatPreferencesKey("icon_scale")
    val columns = intPreferencesKey("grid_columns")
    val intensity = floatPreferencesKey("anim_intensity")
    val background = stringPreferencesKey("background")
    val reducedMotion = booleanPreferencesKey("reduced_motion")
    val haptics = booleanPreferencesKey("haptics")
    val doubleTap = stringPreferencesKey("double_tap")
    val favorites = stringPreferencesKey("favorites_ordered")
    val dock = stringPreferencesKey("dock")
    val recents = stringPreferencesKey("recents")
}

private const val SEP = "\n"

/** Migrates v0.1's SharedPreferences("crimson").favorites string-set into the ordered list. */
private val Context.crimsonStore: DataStore<Preferences> by preferencesDataStore(
    name = "crimson_settings",
    produceMigrations = { ctx ->
        listOf(
            SharedPreferencesMigration(ctx, "crimson") { prefs, current ->
                val old = prefs.getStringSet("favorites", emptySet()).orEmpty()
                val m = current.toMutablePreferences()
                if (old.isNotEmpty() && m[K.favorites] == null) m[K.favorites] = old.sorted().joinToString(SEP)
                m.toPreferences()
            },
        )
    },
)

class SettingsRepository(context: Context) {
    private val store = context.applicationContext.crimsonStore

    val settings: Flow<LauncherSettings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { read(it) }

    suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
        store.edit { p -> write(p, transform(read(p))) }
    }

    private inline fun <reified E : Enum<E>> enumOf(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    private fun list(s: String?): List<String> = s?.split(SEP)?.filter { it.isNotBlank() }.orEmpty()

    private fun read(p: Preferences): LauncherSettings {
        val d = LauncherSettings()
        return LauncherSettings(
            theme = enumOf(p[K.theme], d.theme),
            customHue = p[K.hue] ?: d.customHue,
            iconStyle = enumOf(p[K.iconStyle], d.iconStyle),
            iconScale = (p[K.iconScale] ?: d.iconScale).coerceIn(0.75f, 1.35f),
            gridColumns = (p[K.columns] ?: d.gridColumns).coerceIn(3, 6),
            animationIntensity = (p[K.intensity] ?: d.animationIntensity).coerceIn(0f, 1f),
            background = enumOf(p[K.background], d.background),
            reducedMotion = p[K.reducedMotion] ?: d.reducedMotion,
            haptics = p[K.haptics] ?: d.haptics,
            doubleTap = enumOf(p[K.doubleTap], d.doubleTap),
            favorites = list(p[K.favorites]),
            dock = p[K.dock]?.let { list(it) },
            recents = list(p[K.recents]),
        )
    }

    private fun write(p: MutablePreferences, s: LauncherSettings) {
        p[K.theme] = s.theme.name
        p[K.hue] = s.customHue
        p[K.iconStyle] = s.iconStyle.name
        p[K.iconScale] = s.iconScale
        p[K.columns] = s.gridColumns
        p[K.intensity] = s.animationIntensity
        p[K.background] = s.background.name
        p[K.reducedMotion] = s.reducedMotion
        p[K.haptics] = s.haptics
        p[K.doubleTap] = s.doubleTap.name
        p[K.favorites] = s.favorites.joinToString(SEP)
        s.dock?.let { p[K.dock] = it.joinToString(SEP) } ?: p.remove(K.dock)
        p[K.recents] = s.recents.joinToString(SEP)
    }
}
