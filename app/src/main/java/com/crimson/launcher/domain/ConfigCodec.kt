package com.crimson.launcher.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Versioned JSON for storage, backup and theme sharing. Pure Kotlin (unit-tested). */
object ConfigCodec {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
        explicitNulls = false
        prettyPrint = false
    }
    private val pretty = Json(json) { prettyPrint = true }

    fun encode(s: LauncherSettings): String = json.encodeToString(LauncherSettings.serializer(), s)

    fun decodeOrNull(text: String): LauncherSettings? = runCatching {
        upgrade(json.decodeFromString(LauncherSettings.serializer(), migrate(text)))
    }.getOrNull()

    /**
     * Typed upgrades by stored schema. 2→3: drawer + categories (defaults). 3→4: swipe-down now opens
     * the Control Centre when it still had the old default (search); any custom choice is kept.
     */
    fun upgrade(s: LauncherSettings): LauncherSettings {
        var out = s
        if (out.schema < 4 && out.gestures.swipeDown == GestureAction.SEARCH) out = out.copy(gestures = out.gestures.copy(swipeDown = GestureAction.CONTROL_CENTRE))
        // 4→5 (v2.1.1): the one-handed layout became COMPACT + a one-handed switch usable with any grid.
        if (out.drawer.layout == DrawerLayout.ONE_HANDED) out = out.copy(drawer = out.drawer.copy(layout = DrawerLayout.COMPACT, oneHanded = true))
        return if (out.schema < CONFIG_SCHEMA) out.copy(schema = CONFIG_SCHEMA) else out
    }

    /** Schema migrations go here, keyed by the stored "schema" number. */
    private fun migrate(text: String): String = text

    // ---------------- Backup / theme export ----------------

    const val KIND_BACKUP = "crimson-backup"
    const val KIND_THEME = "crimson-theme"

    /** Personal data (recents, launch counts) is stripped unless explicitly included. */
    fun exportBackup(s: LauncherSettings, includePersonal: Boolean = false): String {
        val clean = if (includePersonal) s else s.copy(recents = emptyList(), launchCounts = emptyMap())
        // Native widget ids belong to this install only; keep Crimson widgets, drop native ones.
        val portable = clean.copy(widgetPages = clean.widgetPages.map { p -> p.copy(slots = p.slots.filter { it.crimson != null }) })
        val body = json.encodeToJsonElement(LauncherSettings.serializer(), portable)
        return pretty.encodeToString(JsonObject.serializer(), buildJsonObject {
            put("kind", KIND_BACKUP); put("schema", CONFIG_SCHEMA); put("app", "Crimson AI 2.1")
            put("config", body)
        })
    }

    fun bundleOf(s: LauncherSettings) = ThemeBundle(
        visualStyle = s.visualStyle, theme = s.theme, customHue = s.customHue, typography = s.typography,
        clockStyle = s.clockStyle, wallpaper = if (s.wallpaper == WallpaperMode.PHOTO) WallpaperMode.CRIMSON else s.wallpaper,
        scanlines = s.scanlines, glow = s.glow, iconStyle = s.iconStyle, iconScale = s.iconScale, gridColumns = s.gridColumns,
        icons = s.icons.copy(iconPack = null), background = s.background, animatedHud = s.animatedHud,
        animationIntensity = s.animationIntensity, look = s.look, themeId = s.themeId,
    )

    /** Theme files carry only look & feel: never layout, contacts, history or credentials. */
    fun exportTheme(s: LauncherSettings): String {
        val theme = bundleOf(s)
        val body = json.encodeToJsonElement(ThemeBundle.serializer(), theme)
        return pretty.encodeToString(JsonObject.serializer(), buildJsonObject {
            put("kind", KIND_THEME); put("schema", CONFIG_SCHEMA); put("theme", body)
        })
    }

    sealed interface ImportResult {
        data class Backup(val settings: LauncherSettings) : ImportResult
        data class Theme(val apply: (LauncherSettings) -> LauncherSettings) : ImportResult
        data class Invalid(val reason: String) : ImportResult
    }

    /** Validates kind + schema; newer schemas are rejected rather than half-applied. */
    fun import(text: String, current: LauncherSettings): ImportResult = runCatching {
        val root = json.parseToJsonElement(text).jsonObject
        val kind = root["kind"]?.jsonPrimitive?.content ?: return ImportResult.Invalid("NOT A CRIMSON FILE")
        val schema = root["schema"]?.jsonPrimitive?.int ?: return ImportResult.Invalid("MISSING SCHEMA")
        if (schema > CONFIG_SCHEMA) return ImportResult.Invalid("FILE IS FROM A NEWER VERSION (SCHEMA $schema)")
        when (kind) {
            KIND_BACKUP -> {
                val cfg = root["config"] ?: return ImportResult.Invalid("EMPTY BACKUP")
                val s = upgrade(json.decodeFromJsonElement(LauncherSettings.serializer(), cfg))
                // Keep this device's personal data and native widgets; take everything else.
                val nativeSlots = current.widgetPages.map { p -> p.slots.filter { it.appWidgetId != null } }
                val pages = s.widgetPages.mapIndexed { i, p -> p.copy(slots = p.slots + nativeSlots.getOrElse(i) { emptyList() }) }
                ImportResult.Backup(s.copy(recents = current.recents, launchCounts = current.launchCounts, widgetPages = pages.ifEmpty { current.widgetPages }))
            }
            KIND_THEME -> {
                val t = json.decodeFromJsonElement(ThemeBundle.serializer(), root["theme"] ?: return ImportResult.Invalid("EMPTY THEME"))
                ImportResult.Theme { s -> t.applyTo(s) }
            }
            else -> ImportResult.Invalid("UNKNOWN FILE KIND")
        }
    }.getOrElse { ImportResult.Invalid("INVALID JSON") }
}

@kotlinx.serialization.Serializable
data class ThemeBundle(
    val visualStyle: VisualStyle = VisualStyle.CUSTOM,
    val theme: ThemePreset = ThemePreset.CRIMSON,
    val customHue: Float = 345f,
    val typography: Typography = Typography.TECH,
    val clockStyle: ClockStyle = ClockStyle.HUD,
    val wallpaper: WallpaperMode = WallpaperMode.CRIMSON,
    val scanlines: Boolean = true,
    val glow: Float = 1f,
    val iconStyle: IconStyle = IconStyle.NEON,
    val iconScale: Float = 1f,
    val gridColumns: Int = 4,
    val icons: IconSettings = IconSettings(),
    val background: BackgroundMode = BackgroundMode.GRID,
    val animatedHud: Boolean = false,
    val animationIntensity: Float = 0.6f,
    val look: LookTokens = LookTokens(),
    val themeId: String? = null,
) {
    fun applyTo(s: LauncherSettings) = s.copy(
        look = look, themeId = themeId,
        visualStyle = visualStyle, theme = theme, customHue = customHue, typography = typography, clockStyle = clockStyle,
        wallpaper = wallpaper, scanlines = scanlines, glow = glow, iconStyle = iconStyle, iconScale = iconScale,
        gridColumns = gridColumns, icons = icons.copy(iconPack = s.icons.iconPack), background = background,
        animatedHud = animatedHud, animationIntensity = animationIntensity,
    )
}

/** Visual style presets used by Theme Studio. */
object VisualStyles {
    fun apply(style: VisualStyle, s0: LauncherSettings): LauncherSettings {
        // v2.0 presets are complete looks: they reset v2.1 design tokens (and leave photo mode).
        val s = if (style == VisualStyle.CUSTOM) s0 else s0.copy(look = LookTokens(), themeId = null,
            wallpaper = if (s0.wallpaper == WallpaperMode.PHOTO) WallpaperMode.CRIMSON else s0.wallpaper)
        return applyPreset(style, s)
    }

    private fun applyPreset(style: VisualStyle, s: LauncherSettings): LauncherSettings = when (style) {
        VisualStyle.CRIMSON_CYBERPUNK -> s.copy(visualStyle = style, theme = ThemePreset.CRIMSON, typography = Typography.TECH, clockStyle = ClockStyle.HUD,
            iconStyle = IconStyle.NEON, background = BackgroundMode.GRID, scanlines = true, glow = 1f, icons = s.icons.copy(shape = com.crimson.launcher.domain.IconShape.CHAMFER, background = IconBackground.TILE))
        VisualStyle.STEALTH_OLED -> s.copy(visualStyle = style, theme = ThemePreset.MONO, typography = Typography.TECH, clockStyle = ClockStyle.MINIMAL,
            iconStyle = IconStyle.STEALTH, background = BackgroundMode.STATIC, scanlines = false, glow = 0f, animatedHud = false, icons = s.icons.copy(shape = IconShape.NONE, background = IconBackground.NONE))
        VisualStyle.GLYPH_MATRIX -> s.copy(visualStyle = style, theme = ThemePreset.MONO, typography = Typography.DOT, clockStyle = ClockStyle.DOT,
            iconStyle = IconStyle.GLYPH, background = BackgroundMode.STATIC, scanlines = false, glow = 0.2f, icons = s.icons.copy(shape = IconShape.CIRCLE, background = IconBackground.BLACK))
        VisualStyle.CYBER_HUD -> s.copy(visualStyle = style, theme = ThemePreset.CYAN, typography = Typography.TECH, clockStyle = ClockStyle.HUD,
            iconStyle = IconStyle.HUD, background = BackgroundMode.HUD, scanlines = true, glow = 0.8f, icons = s.icons.copy(shape = IconShape.SQUARE, background = IconBackground.NONE))
        VisualStyle.MINIMAL_MONO -> s.copy(visualStyle = style, theme = ThemePreset.MONO, typography = Typography.CLEAN, clockStyle = ClockStyle.MINIMAL,
            iconStyle = IconStyle.STEALTH, background = BackgroundMode.STATIC, scanlines = false, glow = 0f, animatedHud = false, icons = s.icons.copy(shape = IconShape.NONE, background = IconBackground.NONE))
        VisualStyle.ORIGINAL_ANDROID -> s.copy(visualStyle = style, typography = Typography.CLEAN, clockStyle = ClockStyle.MINIMAL,
            iconStyle = IconStyle.ORIGINAL, background = BackgroundMode.STATIC, scanlines = false, glow = 0f, animatedHud = false, icons = s.icons.copy(shape = IconShape.NONE, background = IconBackground.NONE))
        VisualStyle.CUSTOM -> s.copy(visualStyle = style)
    }
}
