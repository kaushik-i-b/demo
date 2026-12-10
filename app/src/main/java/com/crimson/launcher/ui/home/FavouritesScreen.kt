package com.crimson.launcher.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.ui.components.AppIcon
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.PanelHeader
import com.crimson.launcher.ui.components.PanelSurface
import com.crimson.launcher.ui.components.neonPlate
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson

/** Ordered favourites with explicit, accessible reorder controls. */
@Composable
fun FavouritesScreen(
    favourites: List<AppEntry>,
    iconStyle: IconStyle,
    onLaunch: (AppEntry) -> Unit,
    onMove: (AppEntry, Int) -> Unit,
    onUnpin: (AppEntry) -> Unit,
    onClose: () -> Unit,
) {
    val c = LocalCrimson.current
    PanelSurface {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp)) {
            PanelHeader("FAVOURITES", "FAV//", onClose, closeGlyph = "◀")
            if (favourites.isEmpty()) {
                CText("NO PINNED APPS YET. LONG-PRESS AN APP AND CHOOSE PIN.", Modifier.padding(vertical = 24.dp), size = 13.sp, color = c.textDim, spacing = 1.sp, maxLines = 2)
            }
            LazyColumn {
                itemsIndexed(favourites, key = { _, a -> a.key }) { i, app ->
                    Row(
                        Modifier
                            .padding(vertical = 4.dp)
                            .fillMaxWidth()
                            .neonPlate(c.accent.copy(alpha = 0.35f), c.surface.copy(alpha = 0.8f), remember { ChamferShape(8.dp) }, glow = 0f)
                            .clickable(role = Role.Button) { onLaunch(app) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CText(String.format(java.util.Locale.US, "%02d", i + 1), size = 13.sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black)
                        Spacer(Modifier.width(10.dp))
                        AppIcon(app, iconStyle, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        CText(app.label, Modifier.weight(1f), size = 16.sp)
                        Ctl("▲", "Move up", i > 0) { onMove(app, -1) }
                        Ctl("▼", "Move down", i < favourites.size - 1) { onMove(app, 1) }
                        Ctl("✕", "Unpin", true) { onUnpin(app) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Ctl(glyph: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = LocalCrimson.current
    CText(
        glyph,
        Modifier.clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick).padding(10.dp),
        size = 15.sp, color = if (enabled) c.accent else c.textDim.copy(alpha = 0.3f),
    )
}
