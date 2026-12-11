package com.crimson.launcher.ui.glyph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.glyph.GlyphFrames
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.CrimsonSwitch
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.components.PanelHeader
import com.crimson.launcher.ui.components.PanelSurface
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.theme.LocalCrimson

class GlyphActions(val update: ((LauncherSettings) -> LauncherSettings) -> Unit, val openToys: () -> Unit, val test: () -> Unit)

@Composable
fun GlyphScreen(settings: LauncherSettings, sdkPresent: Boolean, available: Boolean, nothingDevice: Boolean, battery: Int?, a: GlyphActions, onClose: () -> Unit) {
    val c = LocalCrimson.current
    PanelSurface(alpha = 0.98f) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            PanelHeader("GLYPH MATRIX", "GLY//", onClose)
            val status = when {
                !sdkPresent -> "THIS BUILD DOES NOT INCLUDE NOTHING'S GLYPH SDK."
                !nothingDevice -> "NOT A NOTHING PHONE — GLYPH FEATURES ARE OFF AND NO NOTHING CODE IS LOADED."
                !available -> "GLYPH TOY SERVICE NOT FOUND (NEEDS PHONE (3) ON NOTHING OS 3.0 / ANDROID 13+)."
                else -> "PHONE (3) GLYPH MATRIX DETECTED."
            }
            CText(status, size = 12.sp, color = if (available) c.accent else c.warn, spacing = 0.6.sp, maxLines = 3)
            Spacer(Modifier.height(10.dp))
            CrimsonSwitch("CRIMSON GLYPH FEATURES", settings.glyph.enabled, { v -> a.update { it.copy(glyph = it.glyph.copy(enabled = v)) } })
            CrimsonSwitch("GLYPH BUTTON LONG-PRESS OPENS AI (EXPERIMENTAL)", settings.glyph.buttonOpensAssistant, { v -> a.update { it.copy(glyph = it.glyph.copy(buttonOpensAssistant = v)) } })
            CText("ANDROID MAY BLOCK APPS FROM OPENING SCREENS FROM THE BACKGROUND; IF SO, LONG-PRESS SWITCHES THE TOY TO A CLOCK INSTEAD.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 3)
            Spacer(Modifier.height(12.dp))
            SectionLabel("CRIMSON BATTERY TOY · PREVIEW")
            Spacer(Modifier.height(8.dp))
            Row {
                MatrixPreview(GlyphFrames.battery(battery ?: 72, false))
                Spacer(Modifier.width(16.dp))
                MatrixPreview(GlyphFrames.clock(13, 37))
            }
            CText("SHOWS BATTERY % AND CHARGING ON THE BACK. STATIC FRAMES THAT UPDATE ONLY ON BATTERY EVENTS — NO CONTINUOUS ANIMATION. OFF IN ULTRA MODE. GLYPH LEDS ARE WHITE ONLY.", Modifier.padding(vertical = 8.dp), size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 4)
            Row {
                NeonButton("ADD TO GLYPH TOYS", a.openToys, compact = true)
                Spacer(Modifier.width(8.dp))
                NeonButton("TEST ON MATRIX", a.test, compact = true)
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
private fun MatrixPreview(frame: IntArray) {
    val c = LocalCrimson.current
    Canvas(Modifier.size(130.dp)) {
        val n = GlyphFrames.SIZE
        val cell = size.width / n
        for (y in 0 until n) for (x in 0 until n) {
            if (!GlyphFrames.inCircle(x, y)) continue
            val v = frame[y * n + x]
            // Real LEDs are white; the preview mirrors that.
            drawCircle(if (v > 0) Color.White.copy(alpha = (v / 255f).coerceIn(0.15f, 1f)) else c.textDim.copy(alpha = 0.12f), cell * 0.36f, Offset((x + 0.5f) * cell, (y + 0.5f) * cell))
        }
    }
}
