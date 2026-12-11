package com.crimson.launcher.ui.theme_studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.ClockStyle
import com.crimson.launcher.domain.ConfigCodec
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.VisualStyle
import com.crimson.launcher.domain.VisualStyles
import com.crimson.launcher.ui.components.AppIcon
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.ChoiceRow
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
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Preview a style before applying it; import/export versioned theme JSON (no personal data). */
@Composable
fun ThemeStudioScreen(settings: LauncherSettings, sampleApps: List<AppEntry>, apply: ((LauncherSettings) -> LauncherSettings) -> Unit, toast: (String) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var candidate by remember(settings.visualStyle) { mutableStateOf(settings) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(ConfigCodec.exportTheme(candidate).toByteArray()) }
            toast("THEME EXPORTED")
        }.onFailure { toast("EXPORT FAILED") }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull().orEmpty()
            when (val r = ConfigCodec.import(text, settings)) {
                is ConfigCodec.ImportResult.Theme -> { candidate = r.apply(candidate); toast("THEME LOADED · REVIEW AND APPLY") }
                is ConfigCodec.ImportResult.Backup -> toast("THAT IS A FULL BACKUP · USE BACKUP & RESTORE")
                is ConfigCodec.ImportResult.Invalid -> toast(r.reason)
            }
        }
    }
    PanelSurface(alpha = 0.98f) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            PanelHeader("THEME STUDIO", "THM//", onClose)
            SectionLabel("PREVIEW")
            Spacer(Modifier.height(8.dp))
            // Live preview rendered with the candidate theme, not the active one.
            CrimsonTheme(candidate) {
                CompositionLocalProvider(LocalIconLook provides IconLook(settings = candidate.icons)) { Preview(candidate, sampleApps) }
            }
            Spacer(Modifier.height(12.dp))
            SectionLabel("STYLE")
            Spacer(Modifier.height(8.dp))
            ChoiceRow(VisualStyle.entries.filter { it != VisualStyle.CUSTOM }, candidate.visualStyle, { it.title }, { v -> candidate = VisualStyles.apply(v, candidate) })
            Spacer(Modifier.height(10.dp))
            ThemeSwatches(candidate.theme, candidate.customHue) { t -> candidate = candidate.copy(theme = t, visualStyle = VisualStyle.CUSTOM) }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton("APPLY", { val c = candidate; apply { cur -> cur.copy(visualStyle = c.visualStyle, theme = c.theme, customHue = c.customHue, typography = c.typography, clockStyle = c.clockStyle, wallpaper = c.wallpaper, scanlines = c.scanlines, glow = c.glow, iconStyle = c.iconStyle, iconScale = c.iconScale, gridColumns = c.gridColumns, icons = c.icons, background = c.background, animatedHud = c.animatedHud, animationIntensity = c.animationIntensity) }; toast("THEME APPLIED") }, active = true, compact = true)
                NeonButton("RESET", { candidate = settings }, compact = true)
            }
            Spacer(Modifier.height(14.dp))
            SectionLabel("SHARE")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton("EXPORT JSON", { exporter.launch("crimson-theme.json") }, compact = true)
                NeonButton("IMPORT JSON", { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }, compact = true)
            }
            CText("THEME FILES CONTAIN ONLY LOOK & FEEL (COLOURS, FONTS, ICON STYLE, CLOCK, BACKGROUND). NEVER APPS, CONTACTS, HISTORY OR CREDENTIALS. THE CRIMSON CYBERPUNK THEME IS FREE.", Modifier.padding(vertical = 10.dp), size = 10.sp, color = LocalCrimson.current.textDim, spacing = 0.6.sp, maxLines = 4)
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
private fun Preview(s: LauncherSettings, apps: List<AppEntry>) {
    val c = LocalCrimson.current
    val now = LocalDateTime.now()
    Box(Modifier.fillMaxWidth().height(230.dp).neonPlate(c.accent, c.background, remember { ChamferShape(16.dp) }, glow = 0.8f).padding(16.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CText("CRIMSON", size = 14.sp, color = c.accent, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 4.sp)
                Spacer(Modifier.weight(1f))
                CText(s.visualStyle.title, size = 10.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.sp)
            }
            Spacer(Modifier.height(10.dp))
            CText(now.format(DateTimeFormatter.ofPattern("HH:mm")), size = 52.sp, color = c.text, family = if (s.clockStyle == ClockStyle.DOT) CrimsonFonts.dots else CrimsonFonts.orbitron, weight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { apps.take(5).forEach { AppIcon(it, s.iconStyle, (44 * s.iconScale).dp) } }
        }
    }
}
