package com.crimson.launcher.ui.theme_studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.BackgroundMode
import com.crimson.launcher.domain.BuiltInThemes
import com.crimson.launcher.domain.ClockStyle
import com.crimson.launcher.domain.ConfigCodec
import com.crimson.launcher.domain.CornerStyle
import com.crimson.launcher.domain.IconShape
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.SavedTheme
import com.crimson.launcher.domain.Typography
import com.crimson.launcher.domain.WallpaperMode
import com.crimson.launcher.photos.LocalPhotoUi
import com.crimson.launcher.photos.PhotoBackground
import com.crimson.launcher.photos.rememberPhotoAnalysis
import com.crimson.launcher.photos.rememberPhotoBitmap
import com.crimson.launcher.photos.rememberPhotoPicker
import com.crimson.launcher.ui.components.AppIcon
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.ChoiceRow
import com.crimson.launcher.ui.components.CrimsonSlider
import com.crimson.launcher.ui.components.CrimsonSwitch
import com.crimson.launcher.ui.components.CrimsonTextField
import com.crimson.launcher.ui.components.IconLook
import com.crimson.launcher.ui.components.LocalIconLook
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.components.PanelHeader
import com.crimson.launcher.ui.components.PanelSurface
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.components.neonPlate
import com.crimson.launcher.ui.settings.ThemeSwatches
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.CrimsonTheme
import com.crimson.launcher.ui.theme.LocalCrimson
import com.crimson.launcher.ui.theme.LocalPhotoAccent
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class ThemeActions(
    val update: ((LauncherSettings) -> LauncherSettings) -> Unit,
    val saveCustom: (String) -> Unit,
    val duplicateCustom: (String) -> Unit,
    val deleteCustom: (String) -> Unit,
    val toast: (String) -> Unit,
)

/** Everything a theme controls, taken from [c] and applied onto [cur] (layout and personal data untouched). */
private fun applyLook(cur: LauncherSettings, c: LauncherSettings): LauncherSettings =
    ConfigCodec.bundleOf(c).applyTo(cur).copy(wallpaper = c.wallpaper, photos = c.photos)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeStudioScreen(settings: LauncherSettings, sampleApps: List<AppEntry>, a: ThemeActions, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val photoUi = LocalPhotoUi.current
    val scope = rememberCoroutineScope()
    var candidate by remember { mutableStateOf(settings) }
    var dirty by remember { mutableStateOf(false) }
    fun edit(t: (LauncherSettings) -> LauncherSettings) { candidate = t(candidate).copy(themeId = candidate.themeId); dirty = true }
    var pendingPhotoTheme by remember { mutableStateOf(false) }
    val pickHome = rememberPhotoPicker { id ->
        candidate = candidate.copy(wallpaper = WallpaperMode.PHOTO, photos = candidate.photos.copy(homePhoto = id, homeTransform = com.crimson.launcher.domain.PhotoTransform()))
        if (pendingPhotoTheme) { candidate = BuiltInThemes.byId("photo")!!.apply(candidate); pendingPhotoTheme = false }
        dirty = true
    }
    val pickLock = rememberPhotoPicker { id ->
        scope.launch {
            val ok = photoUi?.store?.applySystemWallpaper(id, candidate.photos.lockTransform, home = false, lock = true) == true
            if (ok) a.update { it.copy(photos = it.photos.copy(lockPhoto = id)) }
            a.toast(if (ok) "LOCK SCREEN WALLPAPER SET (ANDROID)" else "ANDROID REFUSED THE LOCK SCREEN WALLPAPER")
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(ConfigCodec.exportTheme(candidate).toByteArray()) }
            a.toast("THEME EXPORTED")
        }.onFailure { a.toast("EXPORT FAILED") }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull().orEmpty()
            when (val r = ConfigCodec.import(text, settings)) {
                is ConfigCodec.ImportResult.Theme -> { candidate = r.apply(candidate); dirty = true; a.toast("THEME LOADED · REVIEW AND APPLY") }
                is ConfigCodec.ImportResult.Backup -> a.toast("THAT IS A FULL BACKUP · USE BACKUP & RESTORE")
                is ConfigCodec.ImportResult.Invalid -> a.toast(r.reason)
            }
        }
    }
    val cfg = LocalConfiguration.current
    val aspect = cfg.screenWidthDp.toFloat() / cfg.screenHeightDp.coerceAtLeast(1)
    val homePhoto = candidate.photos.homePhoto?.takeIf { photoUi?.store?.exists(it) == true }
    val analysis = rememberPhotoAnalysis(homePhoto, candidate.photos.homeTransform, aspect)

    PanelSurface(alpha = 0.98f) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp)) {
            PanelHeader("THEME STUDIO", "THM//", onClose)
            // Preview stays pinned while the controls scroll.
            CompositionLocalProvider(LocalPhotoAccent provides if (candidate.look.accentFromPhoto) analysis?.accent else null) {
                CrimsonTheme(candidate, global = false) {
                    CompositionLocalProvider(LocalIconLook provides IconLook(settings = candidate.icons)) { Preview(candidate, sampleApps, homePhoto, analysis) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                NeonButton("APPLY", { val c = candidate; a.update { cur -> applyLook(cur, c) }; dirty = false; a.toast("THEME APPLIED") }, active = dirty, compact = true)
                NeonButton("RESET", { candidate = settings; dirty = false }, compact = true)
                CText(if (dirty) "PREVIEW · NOT APPLIED" else "LIVE", size = 10.sp, color = LocalCrimson.current.textDim, spacing = 1.sp)
            }
            Spacer(Modifier.height(6.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                SectionLabel("BUILT-IN THEMES", trailing = "${BuiltInThemes.all.size}")
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BuiltInThemes.all.forEach { t ->
                        NeonButton(t.title, {
                            if (t.needsPhoto && homePhoto == null) { pendingPhotoTheme = true; pickHome() }
                            else { candidate = t.apply(candidate); dirty = true }
                        }, active = candidate.themeId == t.id, compact = true)
                    }
                }
                Spacer(Modifier.height(14.dp))
                MyThemes(settings.customThemes, a, onLoad = { s -> candidate = s.bundle.applyTo(candidate); dirty = true })
                Spacer(Modifier.height(14.dp))
                Tokens(candidate, ::edit)
                Spacer(Modifier.height(14.dp))
                Photos(candidate, homePhoto, analysis, ::edit, pickHome = { pendingPhotoTheme = false; pickHome() }, pickLock = pickLock,
                    applyAndroid = { home, lock ->
                        val id = homePhoto ?: return@Photos a.toast("CHOOSE A PHOTO FIRST")
                        scope.launch {
                            val ok = photoUi?.store?.applySystemWallpaper(id, candidate.photos.homeTransform, home, lock) == true
                            if (ok && lock) a.update { it.copy(photos = it.photos.copy(lockPhoto = id)) }
                            a.toast(if (ok) "ANDROID WALLPAPER UPDATED" else "ANDROID REFUSED THE WALLPAPER")
                        }
                    })
                Spacer(Modifier.height(14.dp))
                SectionLabel("SHARE")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeonButton("EXPORT JSON", { exporter.launch("crimson-theme.json") }, compact = true)
                    NeonButton("IMPORT JSON", { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }, compact = true)
                }
                CText("THEME FILES CONTAIN ONLY LOOK & FEEL. NEVER PHOTOS, APPS, CONTACTS, HISTORY OR CREDENTIALS. ALL FONTS ARE OPEN-LICENSED OR BUILT INTO ANDROID.", Modifier.padding(vertical = 10.dp), size = 10.sp, color = LocalCrimson.current.textDim, spacing = 0.6.sp, maxLines = 4)
                Spacer(Modifier.height(30.dp))
            }
        }
    }
}

@Composable
private fun MyThemes(list: List<SavedTheme>, a: ThemeActions, onLoad: (SavedTheme) -> Unit) {
    val c = LocalCrimson.current
    var name by remember { mutableStateOf("") }
    SectionLabel("MY THEMES", trailing = "${list.size}")
    Spacer(Modifier.height(6.dp))
    list.forEach { t ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            CText(t.name, Modifier.weight(1f), size = 14.sp, family = CrimsonFonts.orbitron, spacing = 1.sp)
            NeonButton("LOAD", { onLoad(t) }, compact = true)
            Spacer(Modifier.width(4.dp))
            NeonButton("COPY", { a.duplicateCustom(t.id) }, compact = true)
            Spacer(Modifier.width(4.dp))
            NeonButton("✕", { a.deleteCustom(t.id) }, compact = true)
        }
    }
    CText("SAVES THE APPLIED LOOK (APPLY FIRST).", size = 10.sp, color = c.textDim, spacing = 0.6.sp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { CrimsonTextField(name, { name = it }, "THEME NAME", onDone = { a.saveCustom(name); name = ""; a.toast("THEME SAVED") }) }
        Spacer(Modifier.width(8.dp))
        NeonButton("SAVE THEME", { a.saveCustom(name); name = ""; a.toast("THEME SAVED") }, compact = true)
    }
}

@Composable
private fun Tokens(s: LauncherSettings, edit: ((LauncherSettings) -> LauncherSettings) -> Unit) {
    val c = LocalCrimson.current
    SectionLabel("DESIGN TOKENS")
    Spacer(Modifier.height(8.dp))
    ThemeSwatches(s.theme, s.customHue) { t -> edit { it.copy(theme = t, look = it.look.copy(accent = null, accentFromPhoto = false)) } }
    CrimsonSlider("CUSTOM HUE", s.customHue, { v -> edit { it.copy(theme = com.crimson.launcher.domain.ThemePreset.CUSTOM, customHue = v, look = it.look.copy(accent = null, accentFromPhoto = false)) } }, range = 0f..359f, display = { "${it.toInt()}°" })
    CrimsonSlider("SECONDARY HUE", s.look.secondary?.let { hueOf(it) } ?: -1f, { v -> edit { it.copy(look = it.look.copy(secondary = if (v < 0f) null else com.crimson.launcher.ui.theme.hsvArgb(v))) } }, range = -1f..359f, display = { if (it < 0f) "SAME AS ACCENT" else "${it.toInt()}°" })
    CText("MODE", size = 13.sp, color = c.textDim); Spacer(Modifier.height(6.dp))
    ChoiceRow(listOf(true, false), s.look.dark, { if (it) "DARK" else "LIGHT" }, { v ->
        edit { it.copy(look = it.look.copy(dark = v, background = null, surface = null, text = null, textDim = null)) }
    })
    Spacer(Modifier.height(10.dp))
    CText("TYPOGRAPHY", size = 13.sp, color = c.textDim); Spacer(Modifier.height(6.dp))
    ChoiceRow(Typography.entries, s.typography, { it.title }, { v -> edit { it.copy(typography = v) } })
    Spacer(Modifier.height(10.dp))
    CText("CORNERS", size = 13.sp, color = c.textDim); Spacer(Modifier.height(6.dp))
    ChoiceRow(CornerStyle.entries, s.look.corner, { it.title }, { v -> edit { it.copy(look = it.look.copy(corner = v)) } })
    CrimsonSlider("CORNER SIZE", s.look.cornerScale, { v -> edit { it.copy(look = it.look.copy(cornerScale = v)) } }, range = 0.4f..2f, display = { "×%.1f".format(it) })
    CrimsonSlider("PANEL OPACITY", s.look.surfaceAlpha, { v -> edit { it.copy(look = it.look.copy(surfaceAlpha = v)) } }, range = 0.4f..1f)
    CrimsonSlider("BORDER WIDTH", s.look.borderScale, { v -> edit { it.copy(look = it.look.copy(borderScale = v)) } }, range = 0f..2.5f, display = { "×%.1f".format(it) })
    CrimsonSlider("GLOW", s.glow, { v -> edit { it.copy(glow = v) } })
    CrimsonSwitch("SOFT SHADOWS", s.look.shadow, { v -> edit { it.copy(look = it.look.copy(shadow = v)) } })
    Spacer(Modifier.height(6.dp))
    CText("ICONS", size = 13.sp, color = c.textDim); Spacer(Modifier.height(6.dp))
    ChoiceRow(IconStyle.entries, s.iconStyle, { it.title }, { v -> edit { it.copy(iconStyle = v) } })
    Spacer(Modifier.height(6.dp))
    ChoiceRow(IconShape.entries, s.icons.shape, { it.title }, { v -> edit { it.copy(icons = it.icons.copy(shape = v)) } })
    CrimsonSlider("ICON SIZE", s.iconScale, { v -> edit { it.copy(iconScale = v) } }, range = 0.8f..1.3f, display = { "${(it * 100).toInt()}%" })
    CrimsonSlider("SPACING / DENSITY", s.icons.rowSpacingDp.toFloat(), { v -> edit { it.copy(icons = it.icons.copy(rowSpacingDp = v.toInt())) } }, range = 2f..16f, display = { "${it.toInt()} DP" })
    Spacer(Modifier.height(6.dp))
    CText("CLOCK", size = 13.sp, color = c.textDim); Spacer(Modifier.height(6.dp))
    ChoiceRow(ClockStyle.entries, s.clockStyle, { it.title }, { v -> edit { it.copy(clockStyle = v) } })
    Spacer(Modifier.height(6.dp))
    CText("BACKGROUND TEXTURE", size = 13.sp, color = c.textDim); Spacer(Modifier.height(6.dp))
    ChoiceRow(BackgroundMode.entries, s.background, { it.title }, { v -> edit { it.copy(background = v) } })
    CrimsonSlider("ANIMATION INTENSITY", s.animationIntensity, { v -> edit { it.copy(animationIntensity = v) } })
}

private fun hueOf(argb: Long): Float {
    val hsv = FloatArray(3); android.graphics.Color.colorToHSV(argb.toInt(), hsv); return hsv[0]
}

@Composable
private fun Photos(
    s: LauncherSettings, homePhoto: String?, analysis: com.crimson.launcher.domain.PhotoAnalysis?,
    edit: ((LauncherSettings) -> LauncherSettings) -> Unit, pickHome: () -> Unit, pickLock: () -> Unit,
    applyAndroid: (home: Boolean, lock: Boolean) -> Unit,
) {
    val c = LocalCrimson.current
    val p = s.photos
    SectionLabel("PERSONAL PHOTOS")
    CText("PICKED WITH THE ANDROID PHOTO PICKER (NO GALLERY PERMISSION). CRIMSON KEEPS A RESIZED PRIVATE COPY; ORIGINALS ARE NEVER CHANGED OR UPLOADED.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 3)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NeonButton(if (homePhoto == null) "CHOOSE HOME PHOTO" else "CHANGE HOME PHOTO", pickHome, active = homePhoto == null, compact = true)
        if (homePhoto != null) NeonButton(if (s.wallpaper == WallpaperMode.PHOTO) "PHOTO ON" else "USE PHOTO", { edit { it.copy(wallpaper = if (it.wallpaper == WallpaperMode.PHOTO) WallpaperMode.CRIMSON else WallpaperMode.PHOTO) } }, active = s.wallpaper == WallpaperMode.PHOTO, compact = true)
    }
    if (homePhoto != null) {
        CrimsonSlider("DIMMING", p.dim, { v -> edit { it.copy(photos = it.photos.copy(dim = v)) } }, range = 0f..0.85f)
        CText("BLUR (STATIC, COMPUTED ONCE)", size = 13.sp, color = c.textDim); Spacer(Modifier.height(6.dp))
        ChoiceRow(listOf(0, 1, 2, 3), p.blur, { if (it == 0) "OFF" else "LEVEL $it" }, { v -> edit { it.copy(photos = it.photos.copy(blur = v)) } })
        CrimsonSlider("ZOOM", p.homeTransform.scale, { v -> edit { it.copy(photos = it.photos.copy(homeTransform = it.photos.homeTransform.copy(scale = v))) } }, range = 1f..3f, display = { "×%.1f".format(it) })
        CrimsonSlider("POSITION ←→", p.homeTransform.offsetX, { v -> edit { it.copy(photos = it.photos.copy(homeTransform = it.photos.homeTransform.copy(offsetX = v))) } }, range = -1f..1f, display = { "%+.1f".format(it) })
        CrimsonSlider("POSITION ↑↓", p.homeTransform.offsetY, { v -> edit { it.copy(photos = it.photos.copy(homeTransform = it.photos.homeTransform.copy(offsetY = v))) } }, range = -1f..1f, display = { "%+.1f".format(it) })
        CrimsonSwitch("ACCENT FROM PHOTO", s.look.accentFromPhoto, { v -> edit { it.copy(look = it.look.copy(accentFromPhoto = v)) } })
        analysis?.let { an ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(18.dp).neonPlate(androidx.compose.ui.graphics.Color(an.accent.toInt()), androidx.compose.ui.graphics.Color(an.accent.toInt()), remember { ChamferShape(3.dp) }, glow = 0f))
                Spacer(Modifier.width(8.dp))
                CText("EXTRACTED ACCENT" + if (an.monochrome) " · MONOCHROME PHOTO" else "" + " · AUTO SCRIM ${(com.crimson.launcher.domain.Contrast.scrimForLightText(an.brightLum) * 100).toInt()}%", size = 10.sp, color = c.textDim, spacing = 0.6.sp)
            }
        }
        CrimsonSwitch("SMART CLOCK POSITION (OPTIONAL)", p.smartClock, { v -> edit { it.copy(photos = it.photos.copy(smartClock = v, clockZone = if (v) analysis?.quietBand ?: 0 else it.photos.clockZone)) } })
        CText("ON-DEVICE HEURISTIC, RUN ONLY WHEN YOU TURN IT ON: PLACES THE CLOCK IN THE PHOTO'S CALMEST BAND (" +
            listOf("TOP", "MIDDLE", "BOTTOM")[(if (p.smartClock) p.clockZone else analysis?.quietBand ?: 0).coerceIn(0, 2)] + "). NOT SUBJECT RECOGNITION.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 3)
        Spacer(Modifier.height(10.dp))
        CText("ANDROID WALLPAPER (OFFICIAL API)", size = 13.sp, color = c.textDim); Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonButton("SET HOME", { applyAndroid(true, false) }, compact = true)
            NeonButton("SET LOCK", { applyAndroid(false, true) }, compact = true)
            NeonButton("SET BOTH", { applyAndroid(true, true) }, compact = true)
        }
    }
    Spacer(Modifier.height(8.dp))
    NeonButton("CHOOSE A DIFFERENT LOCK SCREEN PHOTO", pickLock, compact = true)
    Spacer(Modifier.height(10.dp))
    PhotoLibrary(onUse = { id -> edit { it.copy(wallpaper = WallpaperMode.PHOTO, photos = it.photos.copy(homePhoto = id)) } })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoLibrary(onUse: (String) -> Unit) {
    val ui = LocalPhotoUi.current ?: return
    var version by remember { mutableStateOf(0) }
    val ids = remember(version) { ui.store.ids() }
    if (ids.isEmpty()) return
    val c = LocalCrimson.current
    SectionLabel("PHOTO CACHE", trailing = "${ids.size} · ${ui.store.cacheBytes() / 1024} KB")
    Spacer(Modifier.height(6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ids.forEach { id ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val bmp = rememberPhotoBitmap(id, 160, 160)
                Box(Modifier.size(64.dp).clip(remember { ChamferShape(6.dp) }).clickable(role = Role.Button, onClickLabel = "Use photo") { onUse(id) }) {
                    if (bmp != null) Image(remember(bmp) { bmp.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                CText("DELETE", Modifier.clickable(role = Role.Button) { ui.store.delete(id); version++ }.padding(4.dp), size = 9.sp, color = c.textDim)
            }
        }
    }
}

@Composable
private fun Preview(s: LauncherSettings, apps: List<AppEntry>, photo: String?, analysis: com.crimson.launcher.domain.PhotoAnalysis?) {
    val c = LocalCrimson.current
    val now = LocalDateTime.now()
    val shape = remember(s.look.corner) { ChamferShape(16.dp, style = s.look.corner) }
    Box(Modifier.fillMaxWidth().height(210.dp).clip(shape).neonPlate(c.accent, c.background, shape, glow = 0.8f)) {
        if (s.wallpaper == WallpaperMode.PHOTO && photo != null) PhotoBackground(photo, s.photos.homeTransform, s.photos.dim, s.photos.blur, analysis, darkText = !s.look.dark)
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CText("CRIMSON", size = 14.sp, color = c.accent, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 4.sp)
                Spacer(Modifier.weight(1f))
                CText(BuiltInThemes.byId(s.themeId ?: "")?.title ?: "CUSTOM", size = 10.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.sp)
            }
            Spacer(Modifier.height(6.dp))
            CText(now.format(DateTimeFormatter.ofPattern("HH:mm")), size = 48.sp, color = c.text, family = if (s.clockStyle == ClockStyle.DOT) CrimsonFonts.dots else CrimsonFonts.orbitron, weight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { apps.take(5).forEach { AppIcon(it, s.iconStyle, (40 * s.iconScale).dp) } }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.neonPlate(c.secondary, c.surface, remember(s.look.corner) { ChamferShape(8.dp, style = s.look.corner) }, glow = 0.4f).padding(horizontal = 12.dp, vertical = 6.dp)) {
                CText("SEARCH OR COMMAND", size = 11.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.sp)
            }
        }
    }
}
