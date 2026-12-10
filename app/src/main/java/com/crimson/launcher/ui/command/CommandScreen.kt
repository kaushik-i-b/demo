package com.crimson.launcher.ui.command

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.commands.CommandAction
import com.crimson.launcher.commands.CommandSuggestion
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.ui.components.AppIcon
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.PanelHeader
import com.crimson.launcher.ui.components.PanelSurface
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.components.neonPlate
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson

private val examples = listOf("open whatsapp", "launch camera", "show battery", "find banking apps", "open settings", "open calculator", "search ")

@Composable
fun CommandScreen(
    suggest: (String) -> List<CommandSuggestion>,
    appsVersion: Any,
    iconStyle: IconStyle,
    onExecute: (CommandAction) -> Unit,
    onClose: () -> Unit,
) {
    val c = LocalCrimson.current
    var input by rememberSaveable { mutableStateOf("") }
    val suggestions = remember(input, appsVersion) { suggest(input) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { runCatching { focus.requestFocus(); keyboard?.show() } }

    PanelSurface(alpha = 0.98f) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding().padding(horizontal = 16.dp)) {
            PanelHeader("COMMAND", "AI//", onClose, closeGlyph = "▲")
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .neonPlate(c.accent, c.surface, remember { ChamferShape(12.dp) }, glow = 1f)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CText(">", size = 22.sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black)
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (input.isEmpty()) CText("ENTER COMMAND...", size = 16.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 2.sp)
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        textStyle = TextStyle(color = c.text, fontSize = 19.sp, fontFamily = CrimsonFonts.rajdhani, fontWeight = FontWeight.SemiBold),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { suggestions.firstOrNull()?.let { onExecute(it.action) } }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            CText("OFFLINE ENGINE · NO DATA LEAVES THIS DEVICE", size = 10.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.5.sp)
            Spacer(Modifier.height(14.dp))
            if (input.isBlank()) {
                SectionLabel("TRY")
                Spacer(Modifier.height(6.dp))
                examples.forEach { ex ->
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { input = ex }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CText("›", size = 16.sp, color = c.accent)
                        Spacer(Modifier.width(10.dp))
                        CText(ex.uppercase().trim() + if (ex.endsWith(" ")) " …" else "", size = 15.sp, color = c.text.copy(alpha = 0.85f), spacing = 1.5.sp)
                    }
                }
            } else {
                SectionLabel("RESOLVED", trailing = String.format(java.util.Locale.US, "%02d", suggestions.size))
                Spacer(Modifier.height(6.dp))
                if (suggestions.isEmpty()) {
                    CText("NO MATCHING COMMAND OR APP", Modifier.padding(vertical = 16.dp), size = 13.sp, color = c.textDim, spacing = 1.sp)
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(suggestions, key = { it.action.hashCode().toString() + it.title }) { s ->
                        SuggestionRow(s, iconStyle, top = s == suggestions.first()) { onExecute(s.action) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionRow(s: CommandSuggestion, iconStyle: IconStyle, top: Boolean, onClick: () -> Unit) {
    val c = LocalCrimson.current
    Row(
        Modifier
            .fillMaxWidth()
            .neonPlate(if (top) c.accent else c.accent.copy(alpha = 0.35f), if (top) c.accent.copy(alpha = 0.12f) else c.surface.copy(alpha = 0.7f), remember { ChamferShape(8.dp) }, glow = if (top) 0.7f else 0f)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val a = s.action
        if (a is CommandAction.LaunchApp) {
            AppIcon(a.app, iconStyle, 36.dp)
        } else {
            Canvas(Modifier.size(36.dp)) {
                val p = Path().apply {
                    val k = size.width * 0.25f
                    moveTo(k, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height - k); lineTo(size.width - k, size.height); lineTo(0f, size.height); lineTo(0f, k); close()
                }
                drawPath(p, c.accent, style = Stroke(1.5.dp.toPx()))
                drawLine(c.accent, Offset(size.width * 0.3f, size.height * 0.5f), Offset(size.width * 0.7f, size.height * 0.5f), 2.dp.toPx())
                drawLine(c.accent, Offset(size.width * 0.55f, size.height * 0.35f), Offset(size.width * 0.7f, size.height * 0.5f), 2.dp.toPx())
                drawLine(c.accent, Offset(size.width * 0.55f, size.height * 0.65f), Offset(size.width * 0.7f, size.height * 0.5f), 2.dp.toPx())
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            CText(s.title, size = 15.sp, color = c.text, family = CrimsonFonts.orbitron, weight = FontWeight.SemiBold, spacing = 1.sp)
            CText(s.subtitle, size = 12.sp, color = c.textDim, spacing = 0.5.sp)
        }
        if (top) CText("GO", size = 12.sp, color = c.accent, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 2.sp)
    }
}
