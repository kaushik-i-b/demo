package com.crimson.launcher.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.crimson.launcher.domain.AiSettings
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.AssistantProvider
import com.crimson.launcher.domain.BackgroundMode
import com.crimson.launcher.domain.ClockStyle
import com.crimson.launcher.domain.GestureAction
import com.crimson.launcher.domain.GestureSettings
import com.crimson.launcher.domain.IconBackground
import com.crimson.launcher.domain.IconGesture
import com.crimson.launcher.domain.IconSettings
import com.crimson.launcher.domain.IconShape
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.MAX_DOCK
import com.crimson.launcher.domain.PowerMode
import com.crimson.launcher.domain.PowerState
import com.crimson.launcher.domain.ThemePreset
import com.crimson.launcher.domain.Typography
import com.crimson.launcher.domain.VisualStyle
import com.crimson.launcher.domain.VisualStyles
import com.crimson.launcher.domain.WallpaperMode
import com.crimson.launcher.icons.IconPackInfo
import com.crimson.launcher.ui.components.AppIcon
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.ChoiceRow
import com.crimson.launcher.ui.components.CrimsonSlider
import com.crimson.launcher.ui.components.CrimsonSwitch
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.components.PanelHeader
import com.crimson.launcher.ui.components.PanelSurface
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.components.neonPlate
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson
import com.crimson.launcher.ui.theme.hsvColor

class SettingsActions(
    val update: ((LauncherSettings) -> LauncherSettings) -> Unit,
    val moveDock: (String, Int) -> Unit,
    val removeDock: (String) -> Unit,
    val resetDock: () -> Unit,
    val addDock: (String) -> Unit,
    val openHomeSettings: () -> Unit,
    val setPowerMode: (PowerMode) -> Unit,
    val toggleEssential: (String) -> Unit,
    val resetEssentials: () -> Unit,
    val openBatterySaver: () -> Unit,
    val openNotificationAccess: () -> Unit,
    val unhide: (String) -> Unit,
    val openPerformanceLab: () -> Unit,
    val openThemeStudio: () -> Unit,
    val openSearchSettings: () -> Unit,
    val openBackup: () -> Unit,
    val openGlyph: () -> Unit,
    val openProfiles: () -> Unit,
    val openPanel: (String) -> Unit = {},
)

class SettingsData(
    val dockApps: List<AppEntry>,
    val suggestedDock: List<AppEntry>,
    val allApps: List<AppEntry>,
    val essentialApps: List<AppEntry>,
    val hiddenApps: List<AppEntry>,
    val iconPacks: List<IconPackInfo>,
    val assistants: List<AssistantProvider>,
    val notificationAccess: Boolean,
    val power: PowerState,
)

/** Remembered across sub-panel trips (Lab, Profiles, …) within the session. */
private object TabMemory { var last: Tab = Tab.LOOK }

private enum class Tab(val title: String) { LOOK("LOOK"), ICONS("ICONS"), HOME("HOME"), DRAWER("DRAWER"), GESTURES("GESTURES"), POWER("POWER"), AI("AI"), SYSTEM("SYSTEM") }

@Composable
fun SettingsScreen(
    settings: LauncherSettings,
    data: SettingsData,
    powerSave: Boolean,
    actions: SettingsActions,
    onClose: () -> Unit,
) {
    val c = LocalCrimson.current
    val u = actions.update
    var tab by rememberSaveable { mutableStateOf(TabMemory.last) }
    PanelSurface(alpha = 0.98f) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp)) {
            PanelHeader("CONFIGURATION", "CFG//", onClose)
            ChoiceRow(Tab.entries, tab, { it.title }, { tab = it; TabMemory.last = it })
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                when (tab) {
                    Tab.LOOK -> LookTab(settings, u, powerSave, actions)
                    Tab.ICONS -> IconsTab(settings, data, u, actions)
                    Tab.HOME -> HomeTab(settings, data, u, actions)
                    Tab.DRAWER -> DrawerTab(settings, u)
                    Tab.GESTURES -> GesturesTab(settings, u)
                    Tab.POWER -> PowerTab(settings, data, actions)
                    Tab.AI -> AiTab(settings, data, u)
                    Tab.SYSTEM -> SystemTab(actions)
                }
                Spacer(Modifier.height(30.dp))
            }
        }
    }
}

@Composable
private fun LookTab(settings: LauncherSettings, u: ((LauncherSettings) -> LauncherSettings) -> Unit, powerSave: Boolean, actions: SettingsActions) {
    val c = LocalCrimson.current
    Group("VISUAL STYLE") {
        NeonButton("OPEN THEME STUDIO (PREVIEW · IMPORT · EXPORT)", actions.openThemeStudio, Modifier.fillMaxWidth(), compact = true)
        Spacer(Modifier.height(6.dp))
        NeonButton("LOCK SCREEN STUDIO", { actions.openPanel("LOCK_STUDIO") }, Modifier.fillMaxWidth(), compact = true)
        Spacer(Modifier.height(6.dp))
        NeonButton("CRIMSON CHARGE", { actions.openPanel("CHARGE") }, Modifier.fillMaxWidth(), compact = true)
        Spacer(Modifier.height(10.dp))
        ChoiceRow(VisualStyle.entries.filter { it != VisualStyle.CUSTOM }, settings.visualStyle, { it.title }, { v -> u { VisualStyles.apply(v, it) } })
    }
    Group("ACCENT") {
        ThemeSwatches(settings.theme, settings.customHue) { t -> u { it.copy(theme = t, visualStyle = VisualStyle.CUSTOM) } }
        if (settings.theme == ThemePreset.CUSTOM) {
            HueBar()
            CrimsonSlider("CUSTOM ACCENT HUE", settings.customHue, { h -> u { it.copy(customHue = h) } }, range = 0f..360f, display = { "${it.toInt()}°" })
        }
    }
    Group("TYPE & CLOCK") {
        CText("TYPOGRAPHY", size = 13.sp, color = c.textDim); Spacer(Modifier.height(6.dp))
        ChoiceRow(Typography.entries, settings.typography, { it.title }, { t -> u { it.copy(typography = t, visualStyle = VisualStyle.CUSTOM) } })
        Spacer(Modifier.height(10.dp))
        CText("CLOCK", size = 13.sp, color = c.textDim); Spacer(Modifier.height(6.dp))
        ChoiceRow(ClockStyle.entries, settings.clockStyle, { it.title }, { t -> u { it.copy(clockStyle = t, visualStyle = VisualStyle.CUSTOM) } })
    }
    Group("BACKGROUND & MOTION") {
        ChoiceRow(WallpaperMode.entries, settings.wallpaper, { it.title }, { w -> u { it.copy(wallpaper = w) } })
        Spacer(Modifier.height(8.dp))
        ChoiceRow(BackgroundMode.entries, settings.background, { it.title }, { b -> u { it.copy(background = b) } })
        CrimsonSwitch("ANIMATED HUD", settings.animatedHud, { v -> u { it.copy(animatedHud = v) } })
        CrimsonSlider("ANIMATION INTENSITY", settings.animationIntensity, { v -> u { it.copy(animationIntensity = v) } })
        CrimsonSlider("GLOW", settings.glow, { v -> u { it.copy(glow = v) } }, range = 0f..1.5f)
        CrimsonSwitch("SCANLINES", settings.scanlines, { v -> u { it.copy(scanlines = v) } })
        CrimsonSwitch("REDUCED MOTION", settings.reducedMotion, { v -> u { it.copy(reducedMotion = v) } })
        CText("ANIMATED BACKGROUNDS AND HUD ARE OFF BY DEFAULT TO KEEP IDLE POWER LOW. THEY PAUSE WHENEVER CRIMSON IS NOT VISIBLE, IN SAVER/ULTRA, ANDROID BATTERY SAVER OR WHEN THE PHONE IS HOT.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 4)
        if (powerSave) CText("BATTERY SAVER IS ON — ANIMATIONS ARE PAUSED.", size = 11.sp, color = c.warn, spacing = 0.8.sp)
    }
}

@Composable
private fun IconsTab(settings: LauncherSettings, data: SettingsData, u: ((LauncherSettings) -> LauncherSettings) -> Unit, actions: SettingsActions) {
    val c = LocalCrimson.current
    val i = settings.icons
    fun ui(t: (IconSettings) -> IconSettings) = u { it.copy(icons = t(it.icons)) }
    Group("STYLE") {
        ChoiceRow(IconStyle.entries, settings.iconStyle, { it.title }, { s -> u { it.copy(iconStyle = s) } })
        Spacer(Modifier.height(8.dp))
        // Live preview using real installed apps.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { data.allApps.take(5).forEach { AppIcon(it, settings.iconStyle, (46 * settings.iconScale).dp) } }
        Spacer(Modifier.height(8.dp))
        CText("SHAPE", size = 13.sp, color = c.textDim); Spacer(Modifier.height(6.dp))
        ChoiceRow(IconShape.entries, i.shape, { it.title }, { v -> ui { it.copy(shape = v) } })
        Spacer(Modifier.height(8.dp))
        CText("BACKGROUND", size = 13.sp, color = c.textDim); Spacer(Modifier.height(6.dp))
        ChoiceRow(IconBackground.entries, i.background, { it.title }, { v -> ui { it.copy(background = v) } })
        CrimsonSlider("CORNER", i.cornerPercent.toFloat(), { v -> ui { it.copy(cornerPercent = v.toInt()) } }, range = 0f..50f, display = { "${it.toInt()}%" })
        CrimsonSlider("OUTLINE", i.outlineDp, { v -> ui { it.copy(outlineDp = v) } }, range = 0f..3f, display = { String.format(java.util.Locale.US, "%.1f DP", it) })
        CrimsonSlider("ICON SIZE", settings.iconScale, { v -> u { it.copy(iconScale = v) } }, range = 0.75f..1.35f, display = { "${(it * 100).toInt()}%" })
        CrimsonSwitch("ICON ACCENT FOLLOWS THEME", i.accentHue == null, { v -> ui { it.copy(accentHue = if (v) null else 0f) } })
        if (i.accentHue != null) CrimsonSlider("ICON ACCENT HUE", i.accentHue, { v -> ui { it.copy(accentHue = v) } }, range = 0f..360f, display = { "${it.toInt()}°" })
    }
    Group("LABELS & GRID") {
        CrimsonSwitch("SHOW LABELS", i.showLabels, { v -> ui { it.copy(showLabels = v) } })
        CrimsonSlider("LABEL SIZE", i.labelSize, { v -> ui { it.copy(labelSize = v) } }, range = 9f..15f, display = { "${it.toInt()} SP" })
        CrimsonSlider("ROW SPACING", i.rowSpacingDp.toFloat(), { v -> ui { it.copy(rowSpacingDp = v.toInt()) } }, range = 2f..16f, display = { "${it.toInt()} DP" })
        CText("GRID DENSITY", size = 13.sp, color = c.textDim); Spacer(Modifier.height(6.dp))
        ChoiceRow(listOf(4, 5), settings.gridColumns, { "$it COLUMNS" }, { n -> u { it.copy(gridColumns = n) } })
    }
    Group("ICON PACK") {
        if (data.iconPacks.isEmpty()) CText("NO ADW/NOVA-COMPATIBLE ICON PACKS INSTALLED.", size = 12.sp, color = c.textDim, spacing = 0.8.sp)
        else {
            ChoiceRow(listOf<IconPackInfo?>(null) + data.iconPacks, data.iconPacks.firstOrNull { it.packageName == i.iconPack }, { it?.label?.uppercase() ?: "NONE" }, { v -> ui { it.copy(iconPack = v?.packageName) } })
            CText("ICON PACKS APPLY TO THE ORIGINAL STYLE. PER-APP ICONS: LONG-PRESS AN APP › CHANGE ICON.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 2)
        }
    }
    Group("FUNCTIONAL ICONS") {
        CrimsonSwitch("CALENDAR DATE & MEDIA BADGES", i.contextBadges, { v -> ui { it.copy(contextBadges = v) } })
        CrimsonSwitch("NOTIFICATION DOTS", i.notificationDots, { v -> ui { it.copy(notificationDots = v) } })
        if (i.notificationDots && !data.notificationAccess) {
            CText("DOTS AND MEDIA STATUS NEED NOTIFICATION ACCESS. CRIMSON ONLY COUNTS NOTIFICATIONS PER APP — CONTENT IS NEVER READ OR STORED.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 3)
            Spacer(Modifier.height(6.dp))
            NeonButton("GRANT NOTIFICATION ACCESS", actions.openNotificationAccess, compact = true)
        }
    }
    if (data.hiddenApps.isNotEmpty()) Group("HIDDEN APPS") {
        data.hiddenApps.forEach { app ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app, settings.iconStyle, 30.dp); Spacer(Modifier.width(10.dp))
                CText(app.label, Modifier.weight(1f), size = 14.sp)
                NeonButton("SHOW", { actions.unhide(app.key) }, compact = true)
            }
        }
    }
}

@Composable
private fun HomeTab(settings: LauncherSettings, data: SettingsData, u: ((LauncherSettings) -> LauncherSettings) -> Unit, actions: SettingsActions) {
    val c = LocalCrimson.current
    Group("DOCK  ${data.dockApps.size}/$MAX_DOCK") {
        if (data.dockApps.isEmpty()) CText("EMPTY. LONG-PRESS ANY APP → ADD TO DOCK.", size = 12.sp, color = c.textDim, spacing = 1.sp)
        data.dockApps.forEachIndexed { i, app ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app, settings.iconStyle, 34.dp)
                Spacer(Modifier.width(10.dp))
                CText(app.label, Modifier.weight(1f), size = 15.sp)
                Ctl("◀", "Move left", i > 0) { actions.moveDock(app.key, -1) }
                Ctl("▶", "Move right", i < data.dockApps.size - 1) { actions.moveDock(app.key, 1) }
                Ctl("✕", "Remove from dock", true) { actions.removeDock(app.key) }
            }
        }
        if (data.suggestedDock.isNotEmpty() && data.dockApps.size < MAX_DOCK) {
            Spacer(Modifier.height(8.dp))
            CText("SUGGESTED FROM YOUR USAGE (ON-DEVICE)", size = 11.sp, color = c.textDim, spacing = 1.sp)
            data.suggestedDock.forEach { app ->
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { actions.addDock(app.key) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(app, settings.iconStyle, 28.dp); Spacer(Modifier.width(10.dp)); CText("+ ${app.label}", size = 14.sp, color = c.accent)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        NeonButton("RESTORE SUGGESTED DOCK", actions.resetDock, compact = true)
    }
    Group("HOME") {
        CrimsonSwitch("HAPTIC FEEDBACK", settings.haptics, { v -> u { it.copy(haptics = v) } })
        CText("FOLDERS: LONG-PRESS A PINNED APP › ADD TO FOLDER. WIDGETS: SWIPE LEFT OR TAP WGT.", size = 11.sp, color = c.textDim, spacing = 0.8.sp, maxLines = 2)
    }
}

@Composable
private fun DrawerTab(settings: LauncherSettings, u: ((LauncherSettings) -> LauncherSettings) -> Unit) {
    val c = LocalCrimson.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val d = settings.drawer
    fun ud(t: (com.crimson.launcher.domain.DrawerSettings) -> com.crimson.launcher.domain.DrawerSettings) = u { it.copy(drawer = t(it.drawer)) }
    Group("LAYOUT") {
        ChoiceRow(com.crimson.launcher.domain.DrawerLayout.entries, d.layout, { it.title }, { v -> ud { it.copy(layout = v) } })
        Spacer(Modifier.height(8.dp))
        CText("GRID DENSITY", size = 13.sp, color = c.textDim); Spacer(Modifier.height(6.dp))
        ChoiceRow(listOf(3, 4, 5, 6), settings.gridColumns, { "$it COLUMNS" }, { n -> u { it.copy(gridColumns = n) } })
        CrimsonSlider("ICON SPACING", settings.icons.rowSpacingDp.toFloat(), { v -> u { it.copy(icons = it.icons.copy(rowSpacingDp = v.toInt())) } }, range = 2f..16f, display = { "${it.toInt()} DP" })
        CrimsonSlider("LABEL SIZE", settings.icons.labelSize, { v -> u { it.copy(icons = it.icons.copy(labelSize = v)) } }, range = 9f..15f, display = { "${it.toInt()} SP" })
        CrimsonSwitch("SHOW LABELS", settings.icons.showLabels, { v -> u { it.copy(icons = it.icons.copy(showLabels = v)) } })
        CrimsonSwitch("A–Z FAST SCROLL", d.fastScroll, { v -> ud { it.copy(fastScroll = v) } })
    }
    Group("BACKGROUND") {
        ChoiceRow(com.crimson.launcher.domain.DrawerBackground.entries, d.background, { it.title }, { v -> ud { it.copy(background = v) } })
        CrimsonSlider("OPACITY", d.backgroundAlpha, { v -> ud { it.copy(backgroundAlpha = v) } }, range = 0.5f..1f)
    }
    Group("SECTIONS") {
        CrimsonSwitch("FREQUENTLY USED", d.showFrequent, { v -> ud { it.copy(showFrequent = v) } })
        CrimsonSwitch("RECENTLY INSTALLED (14 DAYS)", d.showRecentInstalls, { v -> ud { it.copy(showRecentInstalls = v) } })
        val granted = com.crimson.launcher.launcher.UsageAccess.granted(ctx)
        CrimsonSwitch("RANK FREQUENT WITH ANDROID USAGE ACCESS", d.useUsageAccess && granted, { v -> if (v && !granted) com.crimson.launcher.launcher.UsageAccess.request(ctx) else ud { it.copy(useUsageAccess = v) } })
        CText(if (granted) "USAGE ACCESS GRANTED. READ ONLY WHEN THE DRAWER OPENS; NEVER LEAVES THE PHONE." else "OPTIONAL. WITHOUT IT, CRIMSON RANKS BY ITS OWN LAUNCH COUNTS.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 2)
        CrimsonSwitch("SEPARATE WORK PROFILE TAB", d.separateWork, { v -> ud { it.copy(separateWork = v) } })
    }
    Group("GESTURES & PRIVACY") {
        CrimsonSwitch("PULL DOWN AT TOP TO CLOSE", d.swipeDownToClose, { v -> ud { it.copy(swipeDownToClose = v) } })
        CrimsonSwitch("OPEN KEYBOARD AUTOMATICALLY", d.autoKeyboard, { v -> ud { it.copy(autoKeyboard = v) } })
        CrimsonSwitch("PRIVATE FOLDER NEEDS BIOMETRIC / SCREEN LOCK", d.privateRequiresAuth, { v -> ud { it.copy(privateRequiresAuth = v) } })
        CText("PRIVATE FOLDER: ${d.privateApps.size} APPS. IT HIDES APPS INSIDE CRIMSON ONLY — NOT A SYSTEM-LEVEL APP LOCK.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 2)
    }
}

@Composable
private fun GesturesTab(settings: LauncherSettings, u: ((LauncherSettings) -> LauncherSettings) -> Unit) {
    val c = LocalCrimson.current
    val g = settings.gestures
    fun ug(t: (GestureSettings) -> GestureSettings) = u { it.copy(gestures = t(it.gestures)) }
    Group("HOME SCREEN") {
        GestureRow("SWIPE UP", g.swipeUp) { v -> ug { it.copy(swipeUp = v) } }
        GestureRow("SWIPE DOWN", g.swipeDown) { v -> ug { it.copy(swipeDown = v) } }
        GestureRow("SWIPE LEFT", g.swipeLeft) { v -> ug { it.copy(swipeLeft = v) } }
        GestureRow("SWIPE RIGHT", g.swipeRight) { v -> ug { it.copy(swipeRight = v) } }
        GestureRow("DOUBLE TAP", g.doubleTap) { v -> ug { it.copy(doubleTap = v) } }
        CText("LONG-PRESS EMPTY SPACE ALWAYS OPENS CUSTOMIZE. GESTURES STARTING AT THE SCREEN EDGES ARE LEFT TO ANDROID NAVIGATION. EVERY ACTION ALSO HAS A BUTTON.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 3)
    }
    Group("CRIMSON EDGE") {
        val e = settings.edge
        CrimsonSwitch("EDGE PANEL", e.enabled, { v -> u { it.copy(edge = it.edge.copy(enabled = v)) } })
        ChoiceRow(com.crimson.launcher.domain.EdgeSide.entries, e.side, { it.title }, { v -> u { it.copy(edge = it.edge.copy(side = v)) } })
        CrimsonSwitch("HANDLE ON HOME SCREEN", e.showHandle, { v -> u { it.copy(edge = it.edge.copy(showHandle = v)) } })
        CrimsonSwitch("STARRED CONTACTS", e.showContacts, { v -> u { it.copy(edge = it.edge.copy(showContacts = v)) } })
        CText("EDGE LIVES INSIDE CRIMSON ONLY — NO SYSTEM OVERLAY, NO ACCESSIBILITY SERVICE.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 2)
    }
    Group("APP ICONS (HOME & DOCK)") {
        IconGestureRow("SWIPE UP ON ICON", g.iconSwipeUp) { v -> ug { it.copy(iconSwipeUp = v) } }
        IconGestureRow("SWIPE DOWN ON ICON", g.iconSwipeDown) { v -> ug { it.copy(iconSwipeDown = v) } }
        IconGestureRow("DOUBLE TAP ON ICON", g.iconDoubleTap) { v -> ug { it.copy(iconDoubleTap = v) } }
        CText("ICON SWIPES NEED A DELIBERATE VERTICAL MOVE, SO TAPS NEVER TRIGGER THEM. DOUBLE TAP ADDS A SHORT DELAY TO SINGLE TAPS WHEN ENABLED.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 3)
    }
}

@Composable
private fun GestureRow(label: String, value: GestureAction, onChange: (GestureAction) -> Unit) {
    val c = LocalCrimson.current
    CText(label, size = 13.sp, color = c.textDim); Spacer(Modifier.height(4.dp))
    ChoiceRow(GestureAction.entries, value, { it.title }, onChange)
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun IconGestureRow(label: String, value: IconGesture, onChange: (IconGesture) -> Unit) {
    val c = LocalCrimson.current
    CText(label, size = 13.sp, color = c.textDim); Spacer(Modifier.height(4.dp))
    ChoiceRow(IconGesture.entries, value, { it.title }, onChange)
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun PowerTab(settings: LauncherSettings, data: SettingsData, actions: SettingsActions) {
    val c = LocalCrimson.current
    val p = settings.power
    val u = actions.update
    Group("POWER MODE") {
        ChoiceRow(PowerMode.entries, p.mode, { it.title }, actions.setPowerMode)
        Spacer(Modifier.height(8.dp))
        val desc = when (p.mode) {
            PowerMode.PERFORMANCE -> "ALL EFFECTS AVAILABLE, INDEXING ANY TIME, FASTER TELEMETRY."
            PowerMode.BALANCED -> "EVENT-DRIVEN UPDATES, HEAVY INDEXING ONLY WHILE CHARGING, AI ON DEMAND."
            PowerMode.SAVER -> "NO ANIMATION, INDEXING SUSPENDED, SLOWER TELEMETRY, AI MANUAL ONLY."
            PowerMode.ULTRA -> "BLACK ESSENTIALS-ONLY HOME. AI, INDEXING, WIDGETS AND GLYPH EFFECTS OFF."
        }
        CText(desc, size = 11.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 2)
        if (data.power.reasons.isNotEmpty()) { Spacer(Modifier.height(6.dp)); CText("ACTIVE NOW: " + data.power.reasons.joinToString(" · "), size = 11.sp, color = c.warn, spacing = 0.6.sp, maxLines = 3) }
    }
    Group("AUTOMATIC ULTRA") {
        ChoiceRow(listOf(0, 20, 15, 10, 5), p.autoUltraAt, { if (it == 0) "OFF" else "≤ $it%" }, { v -> u { it.copy(power = it.power.copy(autoUltraAt = v, autoSuppressed = false)) } })
        CrimsonSwitch("RESTORE PREVIOUS MODE WHEN CHARGING", p.restoreOnCharge, { v -> u { it.copy(power = it.power.copy(restoreOnCharge = v)) } })
        CrimsonSwitch("FOLLOW ANDROID BATTERY SAVER", p.followSystemSaver, { v -> u { it.copy(power = it.power.copy(followSystemSaver = v)) } })
        CText("THRESHOLDS ARE CHECKED WHEN CRIMSON IS ON SCREEN. CRIMSON NEVER WAKES THE PHONE TO MONITOR THE BATTERY.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 3)
        Spacer(Modifier.height(8.dp))
        NeonButton("ANDROID BATTERY SAVER SETTINGS", actions.openBatterySaver, compact = true)
    }
    Group("ULTRA ESSENTIALS") {
        data.allApps.forEach { app ->
            val on = data.essentialApps.any { it.key == app.key }
            Row(Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { actions.toggleEssential(app.key) }.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                CText(if (on) "■" else "□", size = 14.sp, color = if (on) c.accent else c.textDim)
                Spacer(Modifier.width(10.dp))
                CText(app.label, size = 14.sp, color = if (on) c.text else c.textDim)
            }
        }
        Spacer(Modifier.height(6.dp))
        NeonButton("RESET TO DEFAULTS", actions.resetEssentials, compact = true)
    }
    Group("DIAGNOSTICS") { NeonButton("OPEN PERFORMANCE LAB", actions.openPerformanceLab, Modifier.fillMaxWidth(), compact = true) }
}

@Composable
private fun AiTab(settings: LauncherSettings, data: SettingsData, u: ((LauncherSettings) -> LauncherSettings) -> Unit) {
    val c = LocalCrimson.current
    val a = settings.ai
    fun ua(t: (AiSettings) -> AiSettings) = u { it.copy(ai = t(it.ai)) }
    Group("CRIMSON INTELLIGENCE") {
        CrimsonSwitch("AI FEATURES (MASTER SWITCH)", a.enabled, { v -> ua { it.copy(enabled = v) } })
        CText("OFF = NO AI BUTTON, NO VOICE, KEYWORD-ONLY COMMANDS. ORDINARY SEARCH NEVER USES AI.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 2)
    }
    if (a.enabled) {
        Group("PREFERRED ASSISTANT") {
            ChoiceRow(AssistantProvider.entries, a.assistant, { p -> p.title + if (p in data.assistants) "" else " ✕" }, { v -> ua { it.copy(assistant = v) } })
            CText("✕ = NOT INSTALLED ON THIS PHONE. EXTERNAL ASSISTANTS ARE OPENED WITH THEIR NORMAL LAUNCH INTENT; CRIMSON DOES NOT USE PRIVATE DEEP LINKS.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 3)
        }
        Group("VOICE") {
            CrimsonSwitch("PUSH-TO-TALK COMMANDS", a.voiceEnabled, { v -> ua { it.copy(voiceEnabled = v) } })
            CrimsonSwitch("PREFER OFFLINE RECOGNITION", a.preferOfflineRecognition, { v -> ua { it.copy(preferOfflineRecognition = v) } })
            CrimsonSwitch("SPEAK REPLIES", a.speakReplies, { v -> ua { it.copy(speakReplies = v) } })
            CrimsonSwitch("CONFIRM CALLS, MESSAGES & MODE CHANGES", a.confirmSensitive, { v -> ua { it.copy(confirmSensitive = v) } })
            CText("THE MICROPHONE IS USED ONLY WHILE YOU HOLD A VOICE SESSION OPEN. NO WAKE WORD, NO ALWAYS-LISTENING.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 2)
        }
        Group("ON-DEVICE MODEL") {
            CText("NOT INSTALLED. THIS BUILD SHIPS NO LANGUAGE MODEL OR INFERENCE RUNTIME, SO NOTHING RUNS IN THE BACKGROUND. COMMANDS ABOVE ARE PARSED DETERMINISTICALLY; FREE-FORM QUESTIONS GO TO YOUR CHOSEN ASSISTANT APP.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 5)
        }
        Group("CLOUD AI") {
            CText("NONE BUILT IN. CRIMSON HAS NO INTERNET PERMISSION AND HOLDS NO API KEYS.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 2)
        }
    }
}

@Composable
private fun SystemTab(actions: SettingsActions) {
    val c = LocalCrimson.current
    Group("MODULES") {
        NeonButton("UNIVERSAL SEARCH SOURCES", actions.openSearchSettings, Modifier.fillMaxWidth(), compact = true); Spacer(Modifier.height(8.dp))
        NeonButton("PROFILES", actions.openProfiles, Modifier.fillMaxWidth(), compact = true); Spacer(Modifier.height(8.dp))
        NeonButton("GLYPH MATRIX", actions.openGlyph, Modifier.fillMaxWidth(), compact = true); Spacer(Modifier.height(8.dp))
        NeonButton("PERFORMANCE LAB", actions.openPerformanceLab, Modifier.fillMaxWidth(), compact = true); Spacer(Modifier.height(8.dp))
        NeonButton("BACKUP & RESTORE", actions.openBackup, Modifier.fillMaxWidth(), compact = true)
    }
    Group("SYSTEM") {
        NeonButton("DEFAULT HOME APP / SWITCH BACK TO NOTHING LAUNCHER", actions.openHomeSettings, Modifier.fillMaxWidth(), compact = true)
        Spacer(Modifier.height(10.dp))
        CText(
            "CRIMSON AI 2.0 · NO ADS · NO ANALYTICS · NO INTERNET PERMISSION · DATA STAYS ON DEVICE\nFONTS: ORBITRON, RAJDHANI, DOTO — SIL OPEN FONT LICENSE 1.1",
            size = 10.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.sp, maxLines = 4,
        )
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalCrimson.current
    Column(
        Modifier
            .padding(vertical = 6.dp)
            .fillMaxWidth()
            .neonPlate(c.accent.copy(alpha = 0.4f), c.surface.copy(alpha = 0.8f), remember { ChamferShape(12.dp) }, glow = 0.2f)
            .padding(14.dp),
    ) {
        SectionLabel(title)
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
fun ThemeSwatches(current: ThemePreset, customHue: Float, onSelect: (ThemePreset) -> Unit) {
    val c = LocalCrimson.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        ThemePreset.entries.forEach { t ->
            val col = if (t == ThemePreset.CUSTOM) hsvColor(customHue) else Color(t.argb)
            Column(
                Modifier
                    .semantics { contentDescription = t.title; selected = t == current }
                    .clickable(role = Role.RadioButton) { onSelect(t) }
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Canvas(Modifier.size(38.dp)) {
                    val k = size.width * 0.28f
                    val p = androidx.compose.ui.graphics.Path().apply {
                        moveTo(k, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height - k); lineTo(size.width - k, size.height); lineTo(0f, size.height); lineTo(0f, k); close()
                    }
                    if (t == ThemePreset.CUSTOM) {
                        drawPath(p, Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
                    } else drawPath(p, col)
                    if (t == current) drawPath(p, c.text, style = Stroke(2.5.dp.toPx()))
                }
                Spacer(Modifier.height(4.dp))
                CText(t.title.substringBefore(' '), size = 8.sp, color = if (t == current) c.text else c.textDim, family = CrimsonFonts.orbitron, spacing = 0.5.sp)
            }
        }
    }
}

@Composable
private fun HueBar() {
    Canvas(Modifier.fillMaxWidth().height(6.dp).padding(top = 2.dp)) {
        val steps = 36
        val w = size.width / steps
        for (i in 0 until steps) drawRect(hsvColor(i * 10f), Offset(i * w, 0f), androidx.compose.ui.geometry.Size(w + 1f, size.height))
    }
}

@Composable
private fun Ctl(glyph: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = LocalCrimson.current
    CText(glyph, Modifier.clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick).padding(10.dp), size = 14.sp, color = if (enabled) c.accent else c.textDim.copy(alpha = 0.3f))
}
