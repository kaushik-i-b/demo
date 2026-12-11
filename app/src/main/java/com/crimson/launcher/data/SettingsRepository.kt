package com.crimson.launcher.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.migrations.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.crimson.launcher.domain.BackgroundMode
import com.crimson.launcher.domain.ConfigCodec
import com.crimson.launcher.domain.GestureAction
import com.crimson.launcher.domain.GestureSettings
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.ThemePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

private const val SEP = "\n"

/** v2 stores the whole config as one versioned JSON document. */
private val CONFIG_JSON = stringPreferencesKey("config_json")

/** v0.2 individual keys, read once for migration. */
private object Legacy {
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

/** Migrates v0.1's SharedPreferences("crimson").favorites string-set into the ordered list. */
private val Context.crimsonStore: DataStore<Preferences> by preferencesDataStore(
    name = "crimson_settings",
    produceMigrations = { ctx ->
        listOf(
            SharedPreferencesMigration(ctx, "crimson") { prefs, current ->
                val old = prefs.getStringSet("favorites", emptySet()).orEmpty()
                val m = current.toMutablePreferences()
                if (old.isNotEmpty() && m[Legacy.favorites] == null) m[Legacy.favorites] = old.sorted().joinToString(SEP)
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
        .distinctUntilChanged()

    suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
        store.edit { p ->
            val next = transform(read(p))
            p[CONFIG_JSON] = ConfigCodec.encode(next)
        }
    }

    private fun read(p: Preferences): LauncherSettings {
        p[CONFIG_JSON]?.let { json -> ConfigCodec.decodeOrNull(json)?.let { return it } }
        return migrateLegacy(p)
    }

    private inline fun <reified E : Enum<E>> enumOf(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    private fun list(s: String?): List<String> = s?.split(SEP)?.filter { it.isNotBlank() }.orEmpty()

    /** Builds a v2 config from v0.2 keys (or defaults on a fresh install). */
    private fun migrateLegacy(p: Preferences): LauncherSettings {
        val d = LauncherSettings()
        val hadLegacy = p[Legacy.theme] != null
        val doubleTap = when (p[Legacy.doubleTap]) {
            null -> d.gestures.doubleTap
            "COMMAND" -> GestureAction.SEARCH
            else -> enumOf(p[Legacy.doubleTap], d.gestures.doubleTap)
        }
        return d.copy(
            theme = enumOf(p[Legacy.theme], d.theme),
            customHue = p[Legacy.hue] ?: d.customHue,
            iconStyle = if (p[Legacy.iconStyle] == "ORIGINAL") IconStyle.ORIGINAL else IconStyle.NEON,
            iconScale = (p[Legacy.iconScale] ?: d.iconScale).coerceIn(0.75f, 1.35f),
            gridColumns = (p[Legacy.columns] ?: d.gridColumns).coerceIn(3, 6),
            animationIntensity = (p[Legacy.intensity] ?: d.animationIntensity).coerceIn(0f, 1f),
            // v0.2 users keep their background; new installs start static.
            background = if (hadLegacy) enumOf(p[Legacy.background], d.background) else d.background,
            animatedHud = hadLegacy && p[Legacy.reducedMotion] != true,
            reducedMotion = p[Legacy.reducedMotion] ?: d.reducedMotion,
            haptics = p[Legacy.haptics] ?: d.haptics,
            gestures = GestureSettings(doubleTap = doubleTap),
            favorites = list(p[Legacy.favorites]),
            dock = p[Legacy.dock]?.let { list(it) },
            recents = list(p[Legacy.recents]),
        )
    }
}
