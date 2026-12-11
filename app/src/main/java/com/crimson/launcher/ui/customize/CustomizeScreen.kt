package com.crimson.launcher.ui.customize

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.BackgroundMode
import com.crimson.launcher.domain.ClockStyle
import com.crimson.launcher.domain.ControlCentreSettings
import com.crimson.launcher.domain.IconShape
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.PhotoTransform
import com.crimson.launcher.domain.WallpaperMode
import com.crimson.launcher.photos.WallpaperResult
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
import com.crimson.launcher.ui.control.CcLayoutControls
import com.crimson.launcher.ui.lock.Capability
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson

enum class CustomSection(val title: String, val summary: String) {
    HOME("HOME SCREEN", "CLOCK, GRID, BACKGROUND TEXTURE, WALLPAPER MODE"),
    DRAWER("APP DRAWER", "6 LAYOUTS, COLUMNS, ICON SIZE, BACKGROUND, CATEGORIES"),
    LOCK("LOCK SCREEN", "ANDROID LOCK WALLPAPER · COMPANION CLOCK · SYSTEM SETTINGS"),
    CONTROL("CONTROL CENTRE", "TILES, SHAPES, COLUMNS, BACKGROUND, SECTIONS"),
    ICONS("ICONS", "STYLE, SHAPE, SIZE, LABELS (HOME + DRAWER)"),
    WALLPAPERS("WALLPAPERS", "CRIMSON BACKGROUND · ANDROID HOME · ANDROID LOCK"),
    WIDGETS("WIDGETS", "CRIMSON + ANDROID WIDGETS, PHOTO WIDGETS"),
    THEMES("THEMES", "10 BUILT-IN THEMES, COLOURS, FONTS, CUSTOM THEMES"),
}

/** Applies only the fields a section owns, so applying one section never overwrites another. */
object SectionMerge {
    fun apply(section: CustomSection, cur: LauncherSettings, d: LauncherSettings): LauncherSettings = when (section) {
        CustomSection.HOME -> cur.copy(clockStyle = d.clockStyle, gridColumns = d.gridColumns, background = d.background, wallpaper = d.wallpaper, animatedHud = d.animatedHud, scanlines = d.scanlines)
        CustomSection.DRAWER -> cur.copy(drawer = d.drawer, iconStyle = d.iconStyle, icons = cur.icons.copy(labelSize = d.icons.labelSize, shape = d.icons.shape))
        CustomSection.CONTROL -> cur.copy(controlCentre = d.controlCentre)
        CustomSection.ICONS -> cur.copy(iconStyle = d.iconStyle, iconScale = d.iconScale, icons = d.icons)
        else -> cur
    }

    /** Back to defaults for the section's look — user data (categories, overrides, private apps, tiles chosen) is kept where it is data. */
    fun reset(section: CustomSection, d: LauncherSettings): LauncherSettings {
        val def = LauncherSettings()
        return when (section) {
            CustomSection.HOME -> d.copy(clockStyle = def.clockStyle, gridColumns = def.gridColumns, background = def.background, wallpaper = def.wallpaper, animatedHud = def.animatedHud, scanlines = def.scanlines)
            CustomSection.DRAWER -> d.copy(drawer = com.crimson.launcher.domain.DrawerSettings(
                categoryOrder = d.drawer.categoryOrder, renames = d.drawer.renames, custom = d.drawer.custom, deleted = d.drawer.deleted,
                overrides = d.drawer.overrides, privateApps = d.drawer.privateApps, privateRequiresAuth = d.drawer.privateRequiresAuth,
            ))
            CustomSection.CONTROL -> d.copy(controlCentre = ControlCentreSettings())
            CustomSection.ICONS -> d.copy(iconStyle = def.iconStyle, iconScale = def.iconScale, icons = def.icons.copy(iconPack = d.icons.iconPack))
            else -> d
        }
    }
}

class CustomizeActions(
    val update: ((LauncherSettings) -> LauncherSettings) -> Unit,
    val openPanel: (String) -> Unit,
    val setDefaultHome: () -> Unit,
    val applyWallpaper: (String, PhotoTransform, Boolean, Boolean) -> Unit,
    val openThemePhotos: () -> Unit,
    val toast: (String) -> Unit,
    val close: () -> Unit,
)

@Composable
fun CustomizeScreen(
    settings: LauncherSettings,
    apps: List<AppEntry>,
    isDefaultHome: Boolean,
    wallpaperResult: WallpaperResult?,
    homePreview: @Composable (LauncherSettings) -> Unit,
    controlPreview: @Composable (LauncherSettings) -> Unit,
    a: CustomizeActions,
) {
    val c = LocalCrimson.current
    var section by rememberSaveable { mutableStateOf<CustomSection?>(null) }
    var draft by remember { mutableStateOf(settings) }
    fun open(s: CustomSection) = when (s) {
        CustomSection.LOCK -> a.openPanel("LOCK_STUDIO")
        CustomSection.WIDGETS -> a.openPanel("WIDGETS")
        CustomSection.THEMES -> a.openPanel("THEME")
        else -> { draft = settings; section = s }
    }
    BackHandler(enabled = section != null) { section = null }
    PanelSurface(alpha = 0.985f) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp).semantics { contentDescription = "Customise ${section?.name ?: "dashboard"}" }) {
            val sec = section
            PanelHeader(sec?.title ?: "CUSTOMISE", "CST//", { if (sec != null) section = null else a.close() })
            if (sec == null) Dashboard(settings, isDefaultHome, a, ::open)
            else if (sec == CustomSection.WALLPAPERS) Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                SectionLabel("CRIMSON HOME BACKGROUND", trailing = "CRIMSON")
                CText("THE PHOTO BEHIND CRIMSON'S OWN HOME SCREEN (DIM, BLUR, ACCENT FROM PHOTO).", size = 10.sp, color = c.textDim, maxLines = 2)
                NeonButton("OPEN IN THEME STUDIO", a.openThemePhotos, compact = true)
                Spacer(Modifier.height(16.dp))
                SectionLabel("ANDROID HOME SCREEN WALLPAPER", trailing = "NATIVE")
                CText("WHAT OTHER LAUNCHERS AND 'SYSTEM WALLPAPER' MODE SHOW. INDEPENDENT FROM THE LOCK SCREEN.", size = 10.sp, color = c.textDim, maxLines = 2)
                Spacer(Modifier.height(6.dp))
                WallpaperEditor(WallpaperTarget.HOME, settings.photos.androidHomePhoto ?: settings.photos.homePhoto, settings.photos.androidHomeTransform, wallpaperResult) { id, t -> a.applyWallpaper(id, t, true, false) }
                Spacer(Modifier.height(16.dp))
                SectionLabel("ANDROID LOCK SCREEN WALLPAPER", trailing = "NATIVE")
                Spacer(Modifier.height(6.dp))
                WallpaperEditor(WallpaperTarget.LOCK, settings.photos.lockPhoto ?: settings.photos.homePhoto, settings.photos.lockTransform, wallpaperResult) { id, t -> a.applyWallpaper(id, t, false, true) }
                Spacer(Modifier.height(30.dp))
            } else {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    when (sec) {
                        CustomSection.HOME -> {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { homePreview(draft) }
                            Spacer(Modifier.height(10.dp))
                            CText("CLOCK", size = 12.sp, color = c.textDim); ChoiceRow(ClockStyle.entries, draft.clockStyle, { it.title }, { v -> draft = draft.copy(clockStyle = v) })
                            Spacer(Modifier.height(8.dp))
                            CText("HOME GRID COLUMNS", size = 12.sp, color = c.textDim); ChoiceRow(listOf(3, 4, 5, 6), draft.gridColumns, { "$it" }, { v -> draft = draft.copy(gridColumns = v) })
                            Spacer(Modifier.height(8.dp))
                            CText("BACKGROUND TEXTURE", size = 12.sp, color = c.textDim); ChoiceRow(BackgroundMode.entries, draft.background, { it.title }, { v -> draft = draft.copy(background = v) })
                            Spacer(Modifier.height(8.dp))
                            CText("WALLPAPER", size = 12.sp, color = c.textDim); ChoiceRow(WallpaperMode.entries, draft.wallpaper, { it.title }, { v -> draft = draft.copy(wallpaper = v) })
                            CrimsonSwitch("ANIMATED HUD", draft.animatedHud, { v -> draft = draft.copy(animatedHud = v) })
                            CrimsonSwitch("SCANLINES", draft.scanlines, { v -> draft = draft.copy(scanlines = v) })
                        }
                        CustomSection.DRAWER -> DrawerEditor(draft, apps, { t -> draft = t(draft) })
                        CustomSection.CONTROL -> {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { controlPreview(draft) }
                            Spacer(Modifier.height(10.dp))
                            CcLayoutControls(draft.controlCentre) { t -> draft = draft.copy(controlCentre = t(draft.controlCentre)) }
                        }
                        CustomSection.ICONS -> {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { DrawerPreview(draft.copy(drawer = draft.drawer.copy(layout = com.crimson.launcher.domain.DrawerLayout.GRID)), apps) }
                            Spacer(Modifier.height(10.dp))
                            CText("STYLE", size = 12.sp, color = c.textDim); ChoiceRow(IconStyle.entries, draft.iconStyle, { it.title }, { v -> draft = draft.copy(iconStyle = v) })
                            Spacer(Modifier.height(6.dp))
                            CText("SHAPE", size = 12.sp, color = c.textDim); ChoiceRow(IconShape.entries, draft.icons.shape, { it.title }, { v -> draft = draft.copy(icons = draft.icons.copy(shape = v)) })
                            CrimsonSlider("ICON SIZE (HOME + DRAWER)", draft.iconScale, { v -> draft = draft.copy(iconScale = v) }, range = 0.8f..1.3f, display = { "${(it * 100).toInt()}%" })
                            CrimsonSwitch("APP NAMES", draft.icons.showLabels, { v -> draft = draft.copy(icons = draft.icons.copy(showLabels = v)) })
                            CrimsonSlider("LABEL SIZE", draft.icons.labelSize, { v -> draft = draft.copy(icons = draft.icons.copy(labelSize = v)) }, range = 9f..15f, display = { "${it.toInt()} SP" })
                        }
                        else -> Unit
                    }
                    Spacer(Modifier.height(20.dp))
                }
                val changed = SectionMerge.apply(sec, settings, draft) != settings
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    NeonButton("APPLY", { val d = draft; a.update { cur -> SectionMerge.apply(sec, cur, d) }; a.toast("${sec.title} APPLIED"); section = null }, active = changed, compact = true)
                    NeonButton("CANCEL", { section = null }, compact = true)
                    NeonButton("RESET", { draft = SectionMerge.reset(sec, draft) }, compact = true)
                    CText(if (changed) "PREVIEW · NOT APPLIED" else "NO CHANGES", size = 9.sp, color = c.textDim, spacing = 1.sp)
                }
            }
        }
    }
}

@Composable
private fun Dashboard(s: LauncherSettings, isDefaultHome: Boolean, a: CustomizeActions, open: (CustomSection) -> Unit) {
    val c = LocalCrimson.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (!isDefaultHome) {
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).neonPlate(c.warn, c.surface, remember { ChamferShape(10.dp) }, glow = 0.4f).padding(12.dp)) {
                CText("CRIMSON IS NOT YOUR HOME APP", size = 13.sp, color = c.warn, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 1.sp)
                CText("YOUR CHANGES ARE SAVED, BUT THE HOME BUTTON STILL OPENS ANOTHER LAUNCHER, SO YOU WON'T SEE THEM THERE.", size = 10.sp, color = c.textDim, maxLines = 3)
                Spacer(Modifier.height(6.dp))
                NeonButton("SET CRIMSON AS HOME APP", a.setDefaultHome, active = true, compact = true)
            }
        }
        CText("EDITION: CRIMSON AI ${com.crimson.launcher.launcher.Edition.name} · THEME: ${s.themeId?.uppercase() ?: "CUSTOM"} · DRAWER: ${s.drawer.layout.title}", Modifier.padding(vertical = 6.dp), size = 9.sp, color = c.textDim, spacing = 1.sp, maxLines = 2)
        CustomSection.entries.forEach { sec ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    .neonPlate(c.accent.copy(alpha = 0.5f), c.surface.copy(alpha = 0.9f), remember { ChamferShape(10.dp) }, glow = 0.15f)
                    .clickable(role = Role.Button, onClickLabel = "Customise ${sec.title}") { open(sec) }
                    .semantics { contentDescription = "Customise card ${sec.name}" }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    CText(sec.title, size = 14.sp, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 1.sp)
                    CText(sec.summary, size = 9.5.sp, color = c.textDim, spacing = 0.5.sp, maxLines = 2)
                }
                CText("›", size = 22.sp, color = c.accent)
            }
        }
        Spacer(Modifier.height(14.dp))
        SectionLabel("WHAT CAN AND CAN'T BE CUSTOMISED")
        Spacer(Modifier.height(6.dp))
        Capability("CRIMSON HOME, DRAWER, ICONS, WIDGETS, CONTROL CENTRE, THEMES", "FULLY CUSTOMISABLE IN CRIMSON", true)
        Capability("ANDROID HOME & LOCK SCREEN WALLPAPER", "SET BY CRIMSON THROUGH ANDROID'S WALLPAPER API", true)
        Capability("COMPANION CLOCK OVER THE LOCK SCREEN", "EXPERIMENTAL · YOU OPEN IT", true)
        Capability("ANDROID'S QUICK SETTINGS SHADE", "CANNOT BE REPLACED · CRIMSON ADDS TILES TO IT", false)
        Capability("SYSTEM LOCK SCREEN CLOCK, PIN & FINGERPRINT SCREENS", "ANDROID / NOTHING OS ONLY", false)
        Capability("OTHER APPS' ICONS OUTSIDE CRIMSON, STATUS BAR, NAVIGATION BAR", "ANDROID / NOTHING OS ONLY", false)
        Spacer(Modifier.height(30.dp))
    }
}
