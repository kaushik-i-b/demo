package com.crimson.launcher.ui.edge

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.EdgeSide
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.PowerMode
import com.crimson.launcher.ui.components.AppIcon
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.components.neonPlate
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson

data class EdgeContact(val name: String, val number: String)

class EdgeActions(
    val launch: (AppEntry) -> Unit,
    val call: (EdgeContact) -> Unit,
    val allowContacts: (() -> Unit)?,
    val torch: () -> Unit,
    val calculator: () -> Unit,
    val camera: () -> Unit,
    val search: () -> Unit,
    val controlCentre: () -> Unit,
    val command: (String) -> Unit,
    val power: (PowerMode) -> Unit,
    val close: () -> Unit,
)

/** Crimson Edge: an in-launcher side panel (no system overlay; only exists while Crimson is open). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EdgeScreen(s: LauncherSettings, apps: List<AppEntry>, contacts: List<EdgeContact>, torchOn: Boolean, a: EdgeActions) {
    val c = LocalCrimson.current
    val right = s.edge.side == EdgeSide.RIGHT
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable(remember { MutableInteractionSource() }, null, onClick = a.close)) {
        Column(
            Modifier.align(if (right) Alignment.CenterEnd else Alignment.CenterStart).fillMaxHeight().width(124.dp)
                .clickable(remember { MutableInteractionSource() }, null) { }
                .pointerInput(right) {
                    var drag = 0f
                    detectHorizontalDragGestures(onDragStart = { drag = 0f }, onDragEnd = { if ((right && drag > 80f) || (!right && drag < -80f)) a.close() }) { ch, dx -> drag += dx; ch.consume() }
                }
                .neonPlate(c.accent.copy(alpha = 0.6f), c.surface.copy(alpha = 0.96f), remember(right) { ChamferShape(16.dp, tl = right, tr = !right, br = !right, bl = right) }, glow = 0.4f)
                .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 8.dp, vertical = 10.dp)
                .semantics { contentDescription = "Crimson Edge" }
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CText("EDGE", size = 12.sp, color = c.accent, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 3.sp)
            Spacer(Modifier.height(8.dp))
            apps.take(8).forEach { app ->
                Column(Modifier.clickable(role = Role.Button, onClickLabel = "Open ${app.label}") { a.launch(app) }.padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    AppIcon(app, s.iconStyle, 44.dp)
                    CText(app.label, size = 9.sp, color = c.textDim, maxLines = 1)
                }
            }
            if (s.edge.showContacts && !com.crimson.launcher.launcher.Edition.lite) {
                Spacer(Modifier.height(6.dp)); SectionLabel("PEOPLE")
                if (a.allowContacts != null) CText("ALLOW CONTACTS", Modifier.clickable(role = Role.Button, onClick = a.allowContacts).padding(6.dp), size = 10.sp, color = c.accent)
                contacts.take(5).forEach { p ->
                    CText(p.name, Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Call ${p.name}") { a.call(p) }.padding(vertical = 6.dp), size = 12.sp, maxLines = 1)
                }
            }
            Spacer(Modifier.height(6.dp)); SectionLabel("TOOLS")
            Spacer(Modifier.height(4.dp))
            listOf((if (torchOn) "TORCH ✓" else "TORCH") to a.torch, "CALC" to a.calculator, "CAMERA" to a.camera, "SEARCH" to a.search, "CONTROL" to a.controlCentre)
                .forEach { (t, f) -> NeonButton(t, f, Modifier.fillMaxWidth().padding(vertical = 3.dp), active = t == "TORCH ✓", compact = true) }
            Spacer(Modifier.height(6.dp)); SectionLabel("POWER")
            listOf(PowerMode.BALANCED, PowerMode.SAVER, PowerMode.ULTRA).forEach { m ->
                NeonButton(m.title, { a.power(m) }, Modifier.fillMaxWidth().padding(vertical = 3.dp), active = s.power.mode == m, compact = true)
            }
            Spacer(Modifier.height(6.dp)); SectionLabel("AI")
            s.edge.commands.forEach { cmd ->
                CText("› " + cmd.uppercase(), Modifier.fillMaxWidth().clickable(role = Role.Button) { a.command(cmd) }.padding(vertical = 5.dp), size = 9.5.sp, color = c.text, maxLines = 2)
            }
        }
    }
}

/** Thin handle on the home screen edge; tap or swipe inward to open Edge. */
@Composable
fun EdgeHandle(side: EdgeSide, open: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalCrimson.current
    val right = side == EdgeSide.RIGHT
    Box(
        modifier.width(18.dp).height(96.dp)
            .semantics { contentDescription = "Open Crimson Edge" }
            .clickable(role = Role.Button, onClick = open)
            .pointerInput(right) { detectHorizontalDragGestures { ch, dx -> if ((right && dx < -6f) || (!right && dx > 6f)) { ch.consume(); open() } } },
        contentAlignment = if (right) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.width(4.dp).height(64.dp).background(c.accent.copy(alpha = 0.7f))) }
}
