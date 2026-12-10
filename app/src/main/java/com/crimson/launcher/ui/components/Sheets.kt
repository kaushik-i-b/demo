package com.crimson.launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.BackgroundMode
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.ui.settings.ThemeSwatches
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson

/** Scrim + bottom plate. Tapping the scrim dismisses. */
@Composable
fun BottomSheetFrame(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val c = LocalCrimson.current
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Dismiss", onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .neonPlate(c.accent, c.surface, remember { ChamferShape(18.dp, tl = true, tr = true, br = false, bl = false) }, glow = 1f)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(18.dp),
        ) { content() }
    }
}

class AppMenuState(val pinned: Boolean, val inDock: Boolean, val pinIndex: Int, val pinCount: Int)

@Composable
fun AppActionSheet(
    app: AppEntry,
    style: IconStyle,
    state: AppMenuState,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onMovePin: (Int) -> Unit,
    onToggleDock: () -> Unit,
    onAppInfo: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LocalCrimson.current
    BottomSheetFrame(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(app, style, 52.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                CText(app.label.uppercase(), size = 17.sp, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 1.5.sp)
                CText("${app.category.title} · ${app.packageName}", size = 11.sp, color = c.textDim, spacing = 0.3.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        SheetAction("OPEN", onOpen)
        SheetAction(if (state.pinned) "UNPIN FROM HOME" else "PIN TO HOME", onTogglePin)
        if (state.pinned && state.pinCount > 1) {
            Row {
                if (state.pinIndex > 0) SheetAction("◀ MOVE EARLIER", { onMovePin(-1) }, Modifier.weight(1f))
                if (state.pinIndex < state.pinCount - 1) SheetAction("MOVE LATER ▶", { onMovePin(1) }, Modifier.weight(1f))
            }
        }
        SheetAction(if (state.inDock) "REMOVE FROM DOCK" else "ADD TO DOCK", onToggleDock)
        SheetAction("APP INFO", onAppInfo)
    }
}

@Composable
private fun SheetAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalCrimson.current
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CText("›", size = 16.sp, color = c.accent)
        Spacer(Modifier.width(10.dp))
        CText(label, size = 15.sp, color = c.text, family = CrimsonFonts.orbitron, weight = FontWeight.SemiBold, spacing = 1.5.sp)
    }
}

@Composable
fun CustomizeSheet(
    settings: LauncherSettings,
    update: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onAllSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    BottomSheetFrame(onDismiss) {
        SectionLabel("CUSTOMIZE")
        Spacer(Modifier.height(12.dp))
        ThemeSwatches(settings.theme, settings.customHue) { t -> update { it.copy(theme = t) } }
        Spacer(Modifier.height(14.dp))
        ChoiceRow(BackgroundMode.entries, settings.background, { it.title }, { b -> update { it.copy(background = b) } })
        Spacer(Modifier.height(10.dp))
        ChoiceRow(IconStyle.entries, settings.iconStyle, { it.title }, { s -> update { it.copy(iconStyle = s) } })
        Spacer(Modifier.height(16.dp))
        NeonButton("ALL SETTINGS", onAllSettings, Modifier.fillMaxWidth())
    }
}
