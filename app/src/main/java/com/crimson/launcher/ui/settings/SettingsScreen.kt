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
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.BackgroundMode
import com.crimson.launcher.domain.GestureAction
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.MAX_DOCK
import com.crimson.launcher.domain.ThemePreset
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
    val openHomeSettings: () -> Unit,
)

@Composable
fun SettingsScreen(
    settings: LauncherSettings,
    dockApps: List<AppEntry>,
    powerSave: Boolean,
    actions: SettingsActions,
    onClose: () -> Unit,
) {
    val c = LocalCrimson.current
    val u = actions.update
    PanelSurface(alpha = 0.96f) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            PanelHeader("CONFIGURATION", "CFG//", onClose)

            Group("THEME") {
                ThemeSwatches(settings.theme, settings.customHue) { t -> u { it.copy(theme = t) } }
                if (settings.theme == ThemePreset.CUSTOM) {
                    HueBar()
                    CrimsonSlider("CUSTOM ACCENT HUE", settings.customHue, { h -> u { it.copy(customHue = h) } }, range = 0f..360f, display = { "${it.toInt()}°" })
                }
            }

            Group("ICONS") {
                ChoiceRow(IconStyle.entries, settings.iconStyle, { it.title }, { s -> u { it.copy(iconStyle = s) } })
                CrimsonSlider("ICON SIZE", settings.iconScale, { v -> u { it.copy(iconScale = v) } }, range = 0.75f..1.35f, display = { "${(it * 100).toInt()}%" })
                CText("GRID DENSITY", size = 15.sp)
                Spacer(Modifier.height(6.dp))
                ChoiceRow(listOf(4, 5), settings.gridColumns, { "$it COLUMNS" }, { n -> u { it.copy(gridColumns = n) } })
            }

            Group("MOTION & BACKGROUND") {
                ChoiceRow(BackgroundMode.entries, settings.background, { it.title }, { b -> u { it.copy(background = b) } })
                CrimsonSlider("ANIMATION INTENSITY", settings.animationIntensity, { v -> u { it.copy(animationIntensity = v) } })
                CrimsonSwitch("REDUCED MOTION", settings.reducedMotion, { v -> u { it.copy(reducedMotion = v) } })
                if (powerSave) CText("BATTERY SAVER IS ON — ANIMATIONS ARE PAUSED AUTOMATICALLY.", size = 11.sp, color = c.warn, spacing = 0.8.sp, maxLines = 2)
            }

            Group("DOCK  ${dockApps.size}/$MAX_DOCK") {
                if (dockApps.isEmpty()) CText("EMPTY. LONG-PRESS ANY APP → ADD TO DOCK.", size = 12.sp, color = c.textDim, spacing = 1.sp)
                dockApps.forEachIndexed { i, app ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(app, settings.iconStyle, 34.dp)
                        Spacer(Modifier.width(10.dp))
                        CText(app.label, Modifier.weight(1f), size = 15.sp)
                        Ctl("◀", "Move left", i > 0) { actions.moveDock(app.key, -1) }
                        Ctl("▶", "Move right", i < dockApps.size - 1) { actions.moveDock(app.key, 1) }
                        Ctl("✕", "Remove from dock", true) { actions.removeDock(app.key) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                NeonButton("RESTORE SUGGESTED DOCK", actions.resetDock, compact = true)
            }

            Group("GESTURES") {
                CText("SWIPE UP · DRAWER   SWIPE DOWN · COMMAND\nSWIPE LEFT · SYSTEM   SWIPE RIGHT · FAVOURITES\nLONG-PRESS EMPTY SPACE · CUSTOMIZE", size = 12.sp, color = c.textDim, spacing = 1.sp, maxLines = 3)
                Spacer(Modifier.height(10.dp))
                CText("DOUBLE TAP", size = 15.sp)
                Spacer(Modifier.height(6.dp))
                ChoiceRow(GestureAction.entries, settings.doubleTap, { it.title }, { g -> u { it.copy(doubleTap = g) } })
                CrimsonSwitch("HAPTIC FEEDBACK", settings.haptics, { v -> u { it.copy(haptics = v) } })
            }

            Group("SYSTEM") {
                NeonButton("DEFAULT HOME APP / SWITCH BACK TO NOTHING LAUNCHER", actions.openHomeSettings, Modifier.fillMaxWidth(), compact = true)
                Spacer(Modifier.height(10.dp))
                CText(
                    "CRIMSON AI 0.2.0 · NO INTERNET PERMISSION · NO DATA COLLECTED\nFONTS: ORBITRON, RAJDHANI, DOTO — SIL OPEN FONT LICENSE 1.1",
                    size = 10.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.sp, maxLines = 3,
                )
            }
            Spacer(Modifier.height(30.dp))
        }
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
