package com.crimson.launcher.ui.control

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import com.crimson.launcher.control.ControlStates
import com.crimson.launcher.domain.CcBackground
import com.crimson.launcher.domain.ControlCentreSettings
import com.crimson.launcher.domain.ControlId
import com.crimson.launcher.domain.ControlKind
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.TileShape
import com.crimson.launcher.domain.TileSize
import com.crimson.launcher.notifications.MediaInfo
import com.crimson.launcher.photos.PhotoBackground
import com.crimson.launcher.photos.LocalPhotoUi
import com.crimson.launcher.ui.components.BottomSheetFrame
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.ChoiceRow
import com.crimson.launcher.ui.components.CrimsonSlider
import com.crimson.launcher.ui.components.CrimsonSwitch
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.components.neonPlate
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class ControlCentreActions(
    val refresh: () -> Unit,
    val tap: (ControlId) -> Unit,
    val longPress: (ControlId) -> Unit,
    val setBrightness: (Int) -> Unit,
    val setVolume: (Int) -> Unit,
    val grantWriteSettings: () -> Unit,
    val update: ((ControlCentreSettings) -> ControlCentreSettings) -> Unit,
    val media: MediaActions,
    val close: () -> Unit,
)

class MediaActions(val play: () -> Unit, val pause: () -> Unit, val next: () -> Unit, val prev: () -> Unit, val outputs: () -> Unit)

@Composable
fun ControlCentreScreen(
    settings: LauncherSettings,
    states: ControlStates?,
    now: LocalDateTime,
    batteryPercent: Int?,
    charging: Boolean,
    media: MediaInfo?,
    glyphAvailable: Boolean,
    a: ControlCentreActions,
    notifications: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalCrimson.current
    val cc = settings.controlCentre
    val ctx = LocalContext.current
    // Live state while open: content observers + re-read on resume. Nothing runs once closed.
    val refresh by rememberUpdatedState(a.refresh)
    DisposableEffect(Unit) {
        refresh()
        val obs = object : ContentObserver(Handler(Looper.getMainLooper())) { override fun onChange(selfChange: Boolean) = refresh() }
        val cr = ctx.contentResolver
        listOf(Settings.System.CONTENT_URI, Settings.Global.CONTENT_URI, Settings.Secure.CONTENT_URI).forEach { runCatching { cr.registerContentObserver(it, true, obs) } }
        onDispose { runCatching { cr.unregisterContentObserver(obs) } }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) refresh() }
        lifecycle.addObserver(o); onDispose { lifecycle.removeObserver(o) }
    }
    var editing by remember { mutableStateOf(false) }
    var configuring by remember { mutableStateOf(false) }
    val bg = when (cc.background) {
        CcBackground.AMOLED -> Color.Black
        CcBackground.GLASS -> c.surface.copy(alpha = 0.78f)
        else -> c.background.copy(alpha = 0.97f)
    }
    Box(Modifier.fillMaxSize().background(bg).semantics { contentDescription = "Crimson Control Centre" }) {
        val photo = settings.photos.homePhoto
        if ((cc.background == CcBackground.PHOTO || cc.background == CcBackground.GLASS) && photo != null && LocalPhotoUi.current?.store?.exists(photo) == true) {
            // Frosted glass = the cached, pre-blurred copy of the home photo (never a live blur).
            PhotoBackground(photo, settings.photos.homeTransform, if (cc.background == CcBackground.GLASS) 0.55f else settings.photos.dim,
                blur = if (cc.background == CcBackground.GLASS) 3 else 0, analysis = null, darkText = !settings.look.dark)
        }
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp),
            verticalArrangement = if (cc.oneHanded) Arrangement.Bottom else Arrangement.Top,
        ) {
            Header(cc, now, batteryPercent, charging, editing, { editing = it }, { configuring = true }, a.close)
            Column(Modifier.weight(1f, fill = !cc.oneHanded).verticalScroll(rememberScrollState())) {
                Section("CONTROLS", "controls", cc, a) {
                    TileGrid(cc, states, glyphAvailable, editing, a)
                    if (editing) AddTiles(cc, glyphAvailable, a)
                }
                if (cc.showSliders) Section("BRIGHTNESS & VOLUME", "sliders", cc, a) { Sliders(states, a) }
                if (cc.showMedia && media != null) Section("MEDIA", "media", cc, a) { MediaCard(media, a.media) }
                if (cc.showNotifications) notifications()
                Spacer(Modifier.height(18.dp))
            }
            CText("SWIPE UP OR PRESS BACK TO CLOSE · ANDROID'S OWN SHADE STAYS ON THE STATUS BAR", Modifier.fillMaxWidth().padding(vertical = 6.dp), size = 9.sp, color = c.textDim, spacing = 0.6.sp, align = TextAlign.Center, maxLines = 2)
        }
    }
    if (configuring) CcSettingsSheet(cc, a.update) { configuring = false }
}

@Composable
private fun Header(cc: ControlCentreSettings, now: LocalDateTime, battery: Int?, charging: Boolean, editing: Boolean, setEditing: (Boolean) -> Unit, configure: () -> Unit, close: () -> Unit) {
    val c = LocalCrimson.current
    // Swipe up on the header closes (the body scrolls normally).
    Row(Modifier.fillMaxWidth().pointerInput(Unit) {
        var drag = 0f
        detectVerticalDragGestures(onDragStart = { drag = 0f }, onDragEnd = { if (drag < -100f) close() }) { ch, dy -> drag += dy; ch.consume() }
    }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (cc.showClock) {
                CText(now.format(DateTimeFormatter.ofPattern("HH:mm")), size = 34.sp, color = c.text, family = CrimsonFonts.dots, weight = FontWeight.Black)
                CText(now.format(DateTimeFormatter.ofPattern("EEEE dd MMMM", Locale.ENGLISH)).uppercase(), size = 11.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 2.sp)
            } else CText("CONTROL CENTRE", size = 16.sp, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 3.sp)
        }
        if (cc.showBattery && battery != null) CText("$battery%" + if (charging) " ⚡" else "", Modifier.padding(end = 10.dp), size = 18.sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black)
        NeonButton(if (editing) "DONE" else "EDIT", { setEditing(!editing) }, active = editing, compact = true)
        Spacer(Modifier.width(6.dp))
        NeonButton("⚙", configure, compact = true)
        Box(Modifier.clickable(role = Role.Button, onClickLabel = "Close", onClick = close).padding(10.dp)) { CText("▲", size = 16.sp, color = c.accent) }
    }
}

@Composable
private fun Section(title: String, id: String, cc: ControlCentreSettings, a: ControlCentreActions, content: @Composable ColumnScope.() -> Unit) {
    val collapsed = id in cc.collapsed
    Column(Modifier.padding(top = 10.dp)) {
        Box(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (collapsed) "Expand" else "Collapse") {
            a.update { s -> s.copy(collapsed = if (collapsed) s.collapsed - id else s.collapsed + id) }
        }) { SectionLabel(title, trailing = if (collapsed) "+" else "−") }
        if (!collapsed) { Spacer(Modifier.height(8.dp)); content() }
    }
}

fun tileShape(s: TileShape): Shape = when (s) {
    TileShape.CHAMFER -> ChamferShape(12.dp, style = com.crimson.launcher.domain.CornerStyle.CHAMFER)
    TileShape.ROUNDED -> RoundedCornerShape(22.dp)
    TileShape.CIRCLE -> CircleShape
    TileShape.SQUARE -> RectangleShape
}

private fun stateText(id: ControlId, on: Boolean?): String = when {
    id.kind == ControlKind.LAUNCH -> "OPEN"
    on == null -> "OPEN SETTINGS"
    on -> "ON"
    else -> "OFF"
}

@Composable
private fun TileGrid(cc: ControlCentreSettings, states: ControlStates?, glyph: Boolean, editing: Boolean, a: ControlCentreActions) {
    val tiles = cc.tiles.filter { it != ControlId.GLYPH || glyph }
    val bounds = remember { mutableStateMapOf<ControlId, Rect>() }
    var dragging by remember { mutableStateOf<ControlId?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(cc.columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { id ->
                    val on = states?.on?.get(id)
                    Box(
                        Modifier.weight(1f)
                            .onGloballyPositioned { bounds[id] = it.boundsInWindow() }
                            .alpha(if (dragging == id) 0.4f else 1f)
                            .then(if (editing) Modifier.pointerInput(id, tiles) {
                                var origin = Offset.Zero
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { p -> dragging = id; origin = (bounds[id]?.topLeft ?: Offset.Zero) + p },
                                    onDrag = { ch, d -> ch.consume(); origin += d },
                                    onDragEnd = {
                                        val target = bounds.entries.firstOrNull { it.value.contains(origin) }?.key
                                        if (target != null && target != id) a.update { s ->
                                            val l = s.tiles.toMutableList(); val from = l.indexOf(id); val to = l.indexOf(target)
                                            if (from >= 0 && to >= 0) { l.removeAt(from); l.add(to, id) }; s.copy(tiles = l)
                                        }
                                        dragging = null
                                    },
                                    onDragCancel = { dragging = null },
                                )
                            } else Modifier),
                    ) { Tile(id, on, cc, editing, a) }
                }
                repeat(cc.columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Tile(id: ControlId, on: Boolean?, cc: ControlCentreSettings, editing: Boolean, a: ControlCentreActions) {
    val c = LocalCrimson.current
    val shape = remember(cc.shape) { tileShape(cc.shape) }
    val active = on == true && id.kind != ControlKind.LAUNCH
    Column(
        Modifier.fillMaxWidth()
            .semantics { contentDescription = id.title + " " + stateText(id, on); stateDescription = stateText(id, on) }
            .clickable(role = Role.Button, onClickLabel = if (editing) "Remove" else "Toggle") { if (editing) a.update { it.copy(tiles = it.tiles - id) } else a.tap(id) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(cc.size.dp.dp).neonPlate(if (active) c.accent else c.accent.copy(alpha = 0.4f), if (active) c.accent.copy(alpha = 0.85f) else c.surface.copy(alpha = 0.85f), shape, glow = if (active) 0.8f else 0.15f),
            contentAlignment = Alignment.Center,
        ) {
            CText(glyphFor(id), size = (cc.size.dp * 0.32f).sp, color = if (active) c.background else c.text, weight = FontWeight.Bold)
            if (editing) CText("✕", Modifier.align(Alignment.TopEnd).padding(4.dp), size = 11.sp, color = c.accent)
            else if (id.kind == ControlKind.PANEL || id.kind == ControlKind.SETTINGS) CText("↗", Modifier.align(Alignment.TopEnd).padding(5.dp), size = 10.sp, color = if (active) c.background else c.textDim)
        }
        Spacer(Modifier.height(4.dp))
        CText(id.title, size = 9.5.sp, color = c.text, spacing = 0.5.sp, align = TextAlign.Center)
        CText(stateText(id, on), size = 8.5.sp, color = if (active) c.accent else c.textDim, spacing = 0.5.sp, align = TextAlign.Center)
    }
}

private fun glyphFor(id: ControlId) = when (id) {
    ControlId.WIFI -> "≋"; ControlId.BLUETOOTH -> "ᛒ"; ControlId.MOBILE_DATA -> "⇅"; ControlId.AIRPLANE -> "✈"
    ControlId.FLASHLIGHT -> "ϟ"; ControlId.DND -> "☾"; ControlId.BATTERY_SAVER -> "▭"; ControlId.ULTRA -> "U"
    ControlId.ROTATION -> "⟳"; ControlId.HOTSPOT -> "◎"; ControlId.NFC -> "N"; ControlId.LOCATION -> "⌖"
    ControlId.CAMERA -> "◉"; ControlId.CALCULATOR -> "±"; ControlId.ASSISTANT -> "AI"; ControlId.GLYPH -> "⁘"
    ControlId.SETTINGS -> "⚙"; ControlId.MEDIA_OUTPUT -> "♪"
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AddTiles(cc: ControlCentreSettings, glyph: Boolean, a: ControlCentreActions) {
    val missing = ControlId.entries.filter { it !in cc.tiles && (it != ControlId.GLYPH || glyph) }
    Spacer(Modifier.height(8.dp))
    CText("TAP A TILE TO REMOVE IT · LONG-PRESS AND DRAG TO REORDER", size = 9.sp, color = LocalCrimson.current.textDim, spacing = 0.6.sp)
    if (missing.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            missing.forEach { id -> NeonButton("+ " + id.title, { a.update { it.copy(tiles = it.tiles + id) } }, compact = true) }
        }
    }
}

@Composable
private fun Sliders(st: ControlStates?, a: ControlCentreActions) {
    val c = LocalCrimson.current
    if (st == null) return
    if (st.canWriteSettings && st.brightness != null) {
        CrimsonSlider("BRIGHTNESS" + if (st.autoBrightness == true) " (AUTO — MOVING SETS MANUAL)" else "", st.brightness.toFloat(), { a.setBrightness(it.toInt()) }, range = 1f..255f, display = { "${(it / 255f * 100).toInt()}%" })
    } else Row(verticalAlignment = Alignment.CenterVertically) {
        CText("BRIGHTNESS NEEDS 'MODIFY SYSTEM SETTINGS'", Modifier.weight(1f), size = 11.sp, color = c.textDim, maxLines = 2)
        NeonButton("ALLOW", a.grantWriteSettings, compact = true)
    }
    CrimsonSlider("MEDIA VOLUME", st.volume.toFloat(), { a.setVolume(it.toInt()) }, range = 0f..st.volumeMax.toFloat().coerceAtLeast(1f), display = { "${it.toInt()}/${st.volumeMax}" })
}

@Composable
private fun MediaCard(m: MediaInfo, a: MediaActions) {
    val c = LocalCrimson.current
    Column(Modifier.fillMaxWidth().neonPlate(c.accent.copy(alpha = 0.5f), c.surface.copy(alpha = 0.85f), remember { ChamferShape(10.dp) }, glow = 0.2f).padding(12.dp)) {
        CText(m.title ?: "PLAYING", size = 15.sp, weight = FontWeight.Bold)
        m.artist?.let { CText(it, size = 12.sp, color = c.textDim) }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonButton("⏮", a.prev, compact = true)
            NeonButton(if (m.playing) "⏸" else "▶", if (m.playing) a.pause else a.play, active = true, compact = true)
            NeonButton("⏭", a.next, compact = true)
            NeonButton("OUTPUT ↗", a.outputs, compact = true)
        }
    }
}

@Composable
private fun CcSettingsSheet(cc: ControlCentreSettings, update: ((ControlCentreSettings) -> ControlCentreSettings) -> Unit, dismiss: () -> Unit) {
    BottomSheetFrame(dismiss) {
        Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState())) { CcLayoutControls(cc, update) }
    }
}

/** Control Centre layout controls, shared by the in-panel sheet and Customise › Control Centre. */
@Composable
fun CcLayoutControls(cc: ControlCentreSettings, update: ((ControlCentreSettings) -> ControlCentreSettings) -> Unit) {
    val c = LocalCrimson.current
    SectionLabel("CONTROL CENTRE LAYOUT")
    Spacer(Modifier.height(8.dp))
    CText("COLUMNS", size = 12.sp, color = c.textDim); ChoiceRow(listOf(3, 4, 5), cc.columns, { "$it" }, { v -> update { it.copy(columns = v) } })
    Spacer(Modifier.height(8.dp))
    CText("TILE SHAPE", size = 12.sp, color = c.textDim); ChoiceRow(TileShape.entries, cc.shape, { it.title }, { v -> update { it.copy(shape = v) } })
    Spacer(Modifier.height(8.dp))
    CText("TILE SIZE", size = 12.sp, color = c.textDim); ChoiceRow(TileSize.entries, cc.size, { it.title }, { v -> update { it.copy(size = v) } })
    Spacer(Modifier.height(8.dp))
    CText("BACKGROUND", size = 12.sp, color = c.textDim); ChoiceRow(CcBackground.entries, cc.background, { it.title }, { v -> update { it.copy(background = v) } })
    CText("FROSTED AND PHOTO USE YOUR HOME PHOTO'S CACHED, PRE-BLURRED COPY — NO LIVE BLUR.", size = 9.sp, color = c.textDim, maxLines = 2)
    CrimsonSwitch("CLOCK & DATE", cc.showClock, { v -> update { it.copy(showClock = v) } })
    CrimsonSwitch("BATTERY %", cc.showBattery, { v -> update { it.copy(showBattery = v) } })
    CrimsonSwitch("BRIGHTNESS & VOLUME", cc.showSliders, { v -> update { it.copy(showSliders = v) } })
    CrimsonSwitch("MEDIA", cc.showMedia, { v -> update { it.copy(showMedia = v) } })
    CrimsonSwitch("NOTIFICATIONS", cc.showNotifications, { v -> update { it.copy(showNotifications = v) } })
    CrimsonSwitch("ONE-HANDED (CONTENT AT THE BOTTOM)", cc.oneHanded, { v -> update { it.copy(oneHanded = v) } })
}
