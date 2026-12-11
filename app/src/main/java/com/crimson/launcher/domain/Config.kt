package com.crimson.launcher.domain

import kotlinx.serialization.Serializable

/**
 * The whole launcher configuration. Persisted as versioned JSON (DataStore) and used
 * directly for backup / theme export. Every field has a default so older JSON keeps loading.
 */
const val CONFIG_SCHEMA = 5

@Serializable
enum class ThemePreset(val title: String, val argb: Long) {
    CRIMSON("CRIMSON RED", 0xFFFF003C),
    CYAN("NEURAL CYAN", 0xFF00E5FF),
    BLUE("PLASMA BLUE", 0xFF2E7BFF),
    MATRIX("MATRIX GREEN", 0xFF19FF6A),
    VIOLET("QUANTUM VIOLET", 0xFFA855FF),
    AMBER("REACTOR AMBER", 0xFFFFA000),
    MONO("NOTHING MONO", 0xFFF2F2F2),
    CUSTOM("CUSTOM", 0xFFFF003C),
}

/** Complete look presets (Theme Studio). Applying one sets several fields at once. */
@Serializable
enum class VisualStyle(val title: String) {
    CRIMSON_CYBERPUNK("CRIMSON CYBERPUNK"),
    STEALTH_OLED("STEALTH OLED"),
    GLYPH_MATRIX("GLYPH MATRIX"),
    CYBER_HUD("CYBER HUD"),
    MINIMAL_MONO("MINIMAL MONO"),
    ORIGINAL_ANDROID("ORIGINAL ANDROID"),
    CUSTOM("CUSTOM"),
}

@Serializable enum class IconStyle(val title: String) { NEON("NEON"), STEALTH("STEALTH"), HUD("CYBER HUD"), GLYPH("GLYPH PIXEL"), ORIGINAL("ORIGINAL") }
@Serializable enum class IconShape(val title: String) { CHAMFER("CHAMFER"), SQUARE("SQUARE"), ROUNDED("ROUNDED"), CIRCLE("CIRCLE"), NONE("NONE") }
@Serializable enum class IconBackground(val title: String) { TILE("TILE"), BLACK("BLACK"), ACCENT("ACCENT DIM"), NONE("NONE") }
@Serializable enum class BackgroundMode(val title: String) { STATIC("AMOLED"), GRID("STATIC GRID"), HUD("MINIMAL HUD"), FULL("FULL CYBER") }
@Serializable enum class WallpaperMode(val title: String) { CRIMSON("CRIMSON"), SYSTEM("SYSTEM WALLPAPER"), PHOTO("MY PHOTO") }
@Serializable enum class Typography(val title: String) { TECH("TECH"), DOT("DOT MATRIX"), CLEAN("CLEAN"), SERIF("ELEGANT SERIF"), MONO("MONOSPACE") }
@Serializable enum class ClockStyle(val title: String) { HUD("HUD RING"), DOT("DOT MATRIX"), MINIMAL("MINIMAL") }
@Serializable enum class PowerMode(val title: String) { PERFORMANCE("PERFORMANCE"), BALANCED("BALANCED"), SAVER("SAVER"), ULTRA("ULTRA") }

@Serializable
enum class GestureAction(val title: String) {
    NONE("NONE"), SEARCH("SEARCH / COMMAND"), DRAWER("APP DRAWER"), DASHBOARD("DASHBOARD"),
    FAVOURITES("FAVOURITES"), WIDGETS("WIDGETS"), SETTINGS("SETTINGS"), ASSISTANT("AI ASSISTANT"),
    CAMERA("CAMERA"), FLASHLIGHT("FLASHLIGHT"), PERFORMANCE_LAB("PERFORMANCE LAB"), ULTRA_TOGGLE("ULTRA MODE"),
    CONTROL_CENTRE("CONTROL CENTRE"), NOTIFICATIONS("NOTIFICATIONS"), EDGE("CRIMSON EDGE"),
}

@Serializable enum class IconGesture(val title: String) { NONE("NONE"), SHORTCUTS("SHORTCUTS"), APP_INFO("APP INFO"), MENU("MENU"), TOGGLE_PIN("PIN / UNPIN") }

@Serializable
enum class AssistantProvider(val title: String, val packageName: String?) {
    CHATGPT("CHATGPT", "com.openai.chatgpt"),
    GEMINI("GEMINI", "com.google.android.apps.bard"),
    CLAUDE("CLAUDE", "com.anthropic.claude"),
    PERPLEXITY("PERPLEXITY", "ai.perplexity.app.android"),
    CRIMSON_LOCAL("CRIMSON LOCAL", null),
    ANDROID_DEFAULT("ANDROID ASSISTANT", null),
}

@Serializable
data class PowerSettings(
    val mode: PowerMode = PowerMode.BALANCED,
    /** 0 = off, else battery % at or below which Ultra activates automatically. */
    val autoUltraAt: Int = 0,
    val restoreOnCharge: Boolean = true,
    /** Mode to return to after an automatic Ultra activation. */
    val modeBeforeAuto: PowerMode? = null,
    /** null = not chosen yet; resolved from defaults (phone, messages, contacts, WhatsApp, settings). */
    val essentialApps: List<String>? = null,
    val followSystemSaver: Boolean = true,
    /** Set when the user leaves auto-Ultra while still below the threshold; cleared on charge. */
    val autoSuppressed: Boolean = false,
    /** Mode to return to when Ultra is switched off. */
    val lastMode: PowerMode = PowerMode.BALANCED,
)

@Serializable
data class IconSettings(
    val shape: IconShape = IconShape.CHAMFER,
    val cornerPercent: Int = 20,
    val outlineDp: Float = 1f,
    val background: IconBackground = IconBackground.TILE,
    /** null = follow theme accent. */
    val accentHue: Float? = null,
    val showLabels: Boolean = true,
    val labelSize: Float = 11.5f,
    val rowSpacingDp: Int = 6,
    /** Package of an installed ADW/Nova-format icon pack, used by the ORIGINAL style. */
    val iconPack: String? = null,
    val notificationDots: Boolean = true,
    val contextBadges: Boolean = true,
)

@Serializable
data class GestureSettings(
    val swipeUp: GestureAction = GestureAction.DRAWER,
    val swipeDown: GestureAction = GestureAction.CONTROL_CENTRE,
    val swipeLeft: GestureAction = GestureAction.WIDGETS,
    val swipeRight: GestureAction = GestureAction.FAVOURITES,
    val doubleTap: GestureAction = GestureAction.ASSISTANT,
    val iconSwipeUp: IconGesture = IconGesture.SHORTCUTS,
    val iconSwipeDown: IconGesture = IconGesture.APP_INFO,
    val iconDoubleTap: IconGesture = IconGesture.NONE,
)

@Serializable data class Folder(val id: String, val name: String, val apps: List<String> = emptyList())

@Serializable data class AppOverride(val alias: String? = null, val hidden: Boolean = false, val packIcon: String? = null)

@Serializable
data class SearchSettings(
    val apps: Boolean = true,
    val shortcuts: Boolean = true,
    val settings: Boolean = true,
    val commands: Boolean = true,
    val contacts: Boolean = false,
    val media: Boolean = false,
    val documents: Boolean = false,
    val calendar: Boolean = false,
    val history: Boolean = true,
    /** SAF tree URIs the user granted for document search. */
    val documentTrees: List<String> = emptyList(),
    /** Heavy (re)indexing only while charging. */
    val indexOnlyWhileCharging: Boolean = true,
)

@Serializable
data class AiSettings(
    /** Master switch: off = no assistant buttons, no voice, commands keyword-only. */
    val enabled: Boolean = true,
    val assistant: AssistantProvider = AssistantProvider.CHATGPT,
    val voiceEnabled: Boolean = true,
    val speakReplies: Boolean = false,
    val preferOfflineRecognition: Boolean = true,
    val confirmSensitive: Boolean = true,
)

@Serializable data class GlyphSettings(val enabled: Boolean = true, val buttonOpensAssistant: Boolean = false)

@Serializable
enum class CrimsonWidget(val title: String) {
    CLOCK("CYBER CLOCK"), BATTERY("BATTERY HUD"), TEMPERATURE("BATTERY TEMP"), CHARGING("CHARGING"),
    CALENDAR("CALENDAR"), MEDIA("MEDIA"), SEARCH("AI SEARCH"), SHORTCUTS("APP SHORTCUTS"),
    SYSTEM("SYSTEM STATUS"), GLYPH("GLYPH CONTROL"), PROFILE("PROFILE SWITCHER"), PHOTO("PHOTO"),
}

/** A placed widget: either a native AppWidget (appWidgetId) or a Crimson widget. */
@Serializable
data class WidgetSlot(
    val id: String,
    val appWidgetId: Int? = null,
    val provider: String? = null,
    val crimson: CrimsonWidget? = null,
    val spanX: Int = 4,
    val spanY: Int = 2,
    /** PHOTO widgets: id of a photo in Crimson's private photo cache. */
    val photoId: String? = null,
)

@Serializable data class WidgetPage(val slots: List<WidgetSlot> = emptyList())

@Serializable
enum class ProfileId(val title: String) {
    GAMING("GAMING"), PRODUCTIVITY("PRODUCTIVITY"), SLEEP("SLEEP"), TRAVEL("TRAVEL"), PRIVACY("PRIVACY"),
    ENDURANCE("ENDURANCE"), PERFORMANCE("PERFORMANCE"), MINIMALIST("MINIMALIST"), CUSTOM("CUSTOM"),
}

/** What a profile changes. null fields = leave unchanged. */
@Serializable
data class ProfileSpec(
    val power: PowerMode? = null,
    val background: BackgroundMode? = null,
    val iconStyle: IconStyle? = null,
    val animatedHud: Boolean? = null,
    val aiEnabled: Boolean? = null,
    val searchContacts: Boolean? = null,
    val searchMedia: Boolean? = null,
    val glyph: Boolean? = null,
    val hiddenCategories: List<AppCategory>? = null,
    val haptics: Boolean? = null,
    val searchHistory: Boolean? = null,
)

@Serializable
data class ProfileSettings(
    val active: ProfileId? = null,
    /** User edits per profile; missing = built-in default. */
    val overrides: Map<ProfileId, ProfileSpec> = emptyMap(),
    /** Optional event rules. */
    val chargingProfile: ProfileId? = null,
    val nightProfile: ProfileId? = null,
    val nightStartHour: Int = 23,
    val nightEndHour: Int = 7,
    val hiddenCategories: List<AppCategory> = emptyList(),
)

@Serializable
enum class DrawerLayout(val title: String, val legacy: Boolean = false) {
    GRID("GRID"), LIST("A–Z LIST"), CATEGORIES("SMART CATEGORIES"), COMPACT("COMPACT"), FOLDERS("FOLDERS"), SEARCH_FIRST("SEARCH-FIRST"),
    /** v2.1.0 only; upgraded to COMPACT + oneHanded. */
    ONE_HANDED("ONE-HANDED", legacy = true);
    companion object { val visible get() = entries.filter { !it.legacy } }
}

@Serializable enum class DrawerBackground(val title: String) { THEME("THEME"), AMOLED("AMOLED"), TRANSLUCENT("TRANSLUCENT"), PHOTO("PHOTO") }

@Serializable data class CustomCategory(val id: String, val name: String)

@Serializable
data class DrawerSettings(
    val layout: DrawerLayout = DrawerLayout.CATEGORIES,
    /** Category ids in display order: AppCategory names or "c:<id>" for custom categories. */
    val categoryOrder: List<String> = emptyList(),
    val renames: Map<String, String> = emptyMap(),
    val custom: List<CustomCategory> = emptyList(),
    /** Built-in categories the user removed (their apps fall back to UNCATEGORIZED). */
    val deleted: List<String> = emptyList(),
    /** app key -> category id. Survives reinstalls of the app; wins over automatic classification. */
    val overrides: Map<String, String> = emptyMap(),
    val showFrequent: Boolean = true,
    val showRecentInstalls: Boolean = true,
    /** Rank "frequent" with Android usage stats (needs Usage access) instead of Crimson's own counts. */
    val useUsageAccess: Boolean = false,
    val separateWork: Boolean = true,
    val fastScroll: Boolean = true,
    val background: DrawerBackground = DrawerBackground.THEME,
    val backgroundAlpha: Float = 0.97f,
    val swipeDownToClose: Boolean = true,
    val autoKeyboard: Boolean = false,
    /** Apps kept in Crimson's private folder (hidden in drawer/search/home until unlocked). */
    val privateApps: List<String> = emptyList(),
    val privateRequiresAuth: Boolean = true,
    // v2.1.1: drawer-specific look (independent of the home screen)
    /** 0 = follow the home grid columns. */
    val columns: Int = 0,
    val iconScale: Float = 1f,
    val showLabels: Boolean = true,
    /** Search at the bottom and content gathered toward the thumb. */
    val oneHanded: Boolean = false,
    /** Photo for DrawerBackground.PHOTO; null = the home photo. */
    val photo: String? = null,
    val photoDim: Float = 0.55f,
)

@Serializable
data class LauncherSettings(
    val schema: Int = CONFIG_SCHEMA,
    // Look
    val visualStyle: VisualStyle = VisualStyle.CRIMSON_CYBERPUNK,
    val theme: ThemePreset = ThemePreset.CRIMSON,
    val customHue: Float = 345f,
    val typography: Typography = Typography.TECH,
    val clockStyle: ClockStyle = ClockStyle.HUD,
    val wallpaper: WallpaperMode = WallpaperMode.CRIMSON,
    val scanlines: Boolean = true,
    val glow: Float = 1f,
    // Icons & grid
    val iconStyle: IconStyle = IconStyle.NEON,
    val iconScale: Float = 1f,
    val gridColumns: Int = 4,
    val icons: IconSettings = IconSettings(),
    // Motion — static by default (battery first)
    val animationIntensity: Float = 0.6f,
    val background: BackgroundMode = BackgroundMode.GRID,
    val animatedHud: Boolean = false,
    val reducedMotion: Boolean = false,
    val haptics: Boolean = true,
    // Behaviour
    val gestures: GestureSettings = GestureSettings(),
    val power: PowerSettings = PowerSettings(),
    val search: SearchSettings = SearchSettings(),
    val ai: AiSettings = AiSettings(),
    val glyph: GlyphSettings = GlyphSettings(),
    val profiles: ProfileSettings = ProfileSettings(),
    // Layout
    /** Entries are app keys or "folder:<id>". */
    val favorites: List<String> = emptyList(),
    val folders: List<Folder> = emptyList(),
    /** null = never configured; filled with suggestions on first run. */
    val dock: List<String>? = null,
    val widgetPages: List<WidgetPage> = listOf(WidgetPage(listOf(WidgetSlot("w-clock", crimson = CrimsonWidget.CLOCK, spanY = 2), WidgetSlot("w-sys", crimson = CrimsonWidget.SYSTEM, spanY = 2)))),
    val appOverrides: Map<String, AppOverride> = emptyMap(),
    val drawer: DrawerSettings = DrawerSettings(),
    // v2.1 personalisation
    val look: LookTokens = LookTokens(),
    /** Built-in theme id or "custom:<id>" last applied; informational only. */
    val themeId: String? = null,
    val customThemes: List<SavedTheme> = emptyList(),
    val photos: PhotoSettings = PhotoSettings(),
    val controlCentre: ControlCentreSettings = ControlCentreSettings(),
    val notifications: NotificationSettings = NotificationSettings(),
    val lock: LockSettings = LockSettings(),
    val charge: ChargeSettings = ChargeSettings(),
    val edge: EdgeSettings = EdgeSettings(),
    // Local, personal: never exported
    val recents: List<String> = emptyList(),
    val launchCounts: Map<String, Int> = emptyMap(),
)

const val MAX_DOCK = 5
const val MAX_RECENTS = 8
const val FOLDER_PREFIX = "folder:"


// ---------------------------------------------------------------- v2.1 design tokens

@Serializable enum class CornerStyle(val title: String) { CHAMFER("CHAMFER"), ROUNDED("ROUNDED"), SQUARE("SQUARE") }

/**
 * Design tokens layered on top of the v2.0 look fields (accent = theme/customHue, fonts = typography,
 * icons = iconStyle/icons, clock = clockStyle, glow, background, animationIntensity).
 * Colours are ARGB; null means "derive from the accent and light/dark".
 */
@Serializable
data class LookTokens(
    val dark: Boolean = true,
    /** Overrides the preset accent (e.g. pastel or gold tones a hue alone cannot express). */
    val accent: Long? = null,
    val secondary: Long? = null,
    val background: Long? = null,
    val surface: Long? = null,
    val text: Long? = null,
    val textDim: Long? = null,
    val corner: CornerStyle = CornerStyle.CHAMFER,
    /** Multiplier for every corner cut / radius (0.4 – 2). */
    val cornerScale: Float = 1f,
    /** Opacity of panels and plates (0.5 – 1). */
    val surfaceAlpha: Float = 0.92f,
    val borderScale: Float = 1f,
    val shadow: Boolean = false,
    /** Spacing density multiplier (0.8 compact – 1.25 airy). */
    val density: Float = 1f,
    /** Derive accent and contrast from the home photo instead of the preset accent. */
    val accentFromPhoto: Boolean = false,
)

/** Where and how a photo is drawn: scale ≥ 1 zooms in, offsets pan within the overflow (-1..1). */
@Serializable data class PhotoTransform(val scale: Float = 1f, val offsetX: Float = 0f, val offsetY: Float = 0f)

@Serializable
data class PhotoSettings(
    /** Crimson home background (WallpaperMode.PHOTO). */
    val homePhoto: String? = null,
    val homeTransform: PhotoTransform = PhotoTransform(),
    val dim: Float = 0.35f,
    /** Static blur radius step (0 = off, 1 – 3). Pre-computed once and cached. */
    val blur: Int = 0,
    /** Photo the user last applied to the Android lock screen (informational). */
    val lockPhoto: String? = null,
    val lockTransform: PhotoTransform = PhotoTransform(),
    /** Photo + crop last applied as the Android home wallpaper (independent of Crimson's own background). */
    val androidHomePhoto: String? = null,
    val androidHomeTransform: PhotoTransform = PhotoTransform(),
    /** Optional, off by default: move the clock to the calmest area of the photo. */
    val smartClock: Boolean = false,
    /** Result of the last user-triggered analysis: 0 = top, 1 = middle, 2 = bottom. */
    val clockZone: Int = 0,
)

@Serializable
data class SavedTheme(val id: String, val name: String, val bundle: ThemeBundle)
