package com.crimson.launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson

/** Full-screen overlay surface that blocks touches from reaching the home screen beneath. */
@Composable
fun PanelSurface(alpha: Float = 0.975f, color: androidx.compose.ui.graphics.Color? = null, content: @Composable BoxScope.() -> Unit) {
    val c = LocalCrimson.current
    Box(
        Modifier
            .fillMaxSize()
            .background(color ?: c.background.copy(alpha = alpha))
            .pointerInput(Unit) { /* hit target only: stops taps falling through */ }
            .scanlines(c.accent, alpha = 0.025f),
        content = content,
    )
}

@Composable
fun PanelHeader(title: String, code: String, onClose: () -> Unit, closeGlyph: String = "✕") {
    val c = LocalCrimson.current
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        CText(code, size = 12.sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black)
        Spacer(Modifier.width(10.dp))
        CText(title, Modifier.weight(1f), size = 16.sp, color = c.text, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 3.sp)
        Box(
            Modifier.clickable(role = Role.Button, onClickLabel = "Close", onClick = onClose).padding(10.dp),
            contentAlignment = Alignment.Center,
        ) { CText(closeGlyph, size = 16.sp, color = c.accent) }
    }
}
