package com.crimson.launcher.ui.widgets

import android.appwidget.AppWidgetProviderInfo
import android.widget.TextView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.crimson.launcher.domain.CrimsonWidget
import com.crimson.launcher.domain.WidgetPage
import com.crimson.launcher.domain.WidgetSlot
import com.crimson.launcher.ui.components.BottomSheetFrame
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.components.PanelHeader
import com.crimson.launcher.ui.components.PanelSurface
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson
import com.crimson.launcher.widgets.Placed
import com.crimson.launcher.widgets.WidgetGrid
import com.crimson.launcher.widgets.WidgetHostManager
import kotlin.math.hypot

class WidgetEditActions(
    val addCrimson: (page: Int, type: CrimsonWidget) -> Unit,
    val addNative: (page: Int, info: AppWidgetProviderInfo) -> Unit,
    val remove: (page: Int, slotId: String) -> Unit,
    val resize: (page: Int, slotId: String, dx: Int, dy: Int) -> Unit,
    val move: (page: Int, slotId: String, toIndex: Int) -> Unit,
    val addPage: () -> Unit,
    val removePage: (Int) -> Unit,
)

@Composable
fun WidgetsScreen(
    pages: List<WidgetPage>,
    host: WidgetHostManager,
    data: WidgetData,
    callbacks: WidgetCallbacks,
    edit: WidgetEditActions,
    live: Boolean,
    onClose: () -> Unit,
) {
    val c = LocalCrimson.current
    var editing by rememberSaveable { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    val pager = rememberPagerState { pages.size.coerceAtLeast(1) }
    PanelSurface {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 12.dp)) {
            PanelHeader("WIDGETS", "WGT//", onClose, closeGlyph = "▶")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton(if (editing) "DONE" else "EDIT", { editing = !editing }, active = editing, compact = true)
                if (editing) {
                    NeonButton("+ WIDGET", { picker = true }, compact = true)
                    NeonButton("+ PAGE", edit.addPage, compact = true)
                    if (pages.size > 1 && pages.getOrNull(pager.currentPage)?.slots.isNullOrEmpty()) NeonButton("− PAGE", { edit.removePage(pager.currentPage) }, compact = true)
                }
                Spacer(Modifier.weight(1f))
                CText("${pager.currentPage + 1}/${pages.size.coerceAtLeast(1)}", size = 13.sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black)
            }
            if (!live) CText("WIDGETS ARE PAUSED IN ULTRA MODE.", Modifier.padding(vertical = 6.dp), size = 11.sp, color = c.warn)
            if (editing) CText("LONG-PRESS AND DRAG A WIDGET TO REORDER. GRID SNAPS TO 4 COLUMNS.", Modifier.padding(vertical = 6.dp), size = 10.sp, color = c.textDim, spacing = 0.6.sp)
            Spacer(Modifier.height(6.dp))
            HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 0, key = { it }) { pageIndex ->
                val page = pages.getOrNull(pageIndex) ?: WidgetPage()
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    if (page.slots.isEmpty()) {
                        CText("EMPTY PAGE · TAP EDIT › + WIDGET", Modifier.padding(vertical = 30.dp), size = 13.sp, color = c.textDim, spacing = 1.sp)
                    } else {
                        WidgetCanvas(pageIndex, page, host, data, callbacks, edit, editing, live)
                    }
                    Spacer(Modifier.height(40.dp))
                }
            }
        }
    }
    if (picker) WidgetPicker(host, onCrimson = { t -> edit.addCrimson(pager.currentPage, t); picker = false }, onNative = { i -> edit.addNative(pager.currentPage, i); picker = false }, onDismiss = { picker = false })
}

@Composable
private fun WidgetCanvas(
    pageIndex: Int, page: WidgetPage, host: WidgetHostManager, data: WidgetData, cb: WidgetCallbacks,
    edit: WidgetEditActions, editing: Boolean, live: Boolean,
) {
    val placed = remember(page.slots) { WidgetGrid.pack(page.slots) }
    val rows = WidgetGrid.rows(placed)
    val cellH = 84.dp
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().height(cellH * rows)) {
        val cellW = maxWidth / WidgetGrid.COLUMNS
        placed.forEachIndexed { index, p ->
            key(p.slot.id) {
                var drag by remember { mutableStateOf(Offset.Zero) }
                val w = cellW * p.slot.spanX
                val h = cellH * p.slot.spanY
                Box(
                    Modifier
                        .offset(cellW * p.x, cellH * p.y)
                        .size(w, h)
                        .padding(4.dp)
                        .graphicsLayer { translationX = drag.x; translationY = drag.y; alpha = if (drag != Offset.Zero) 0.8f else 1f }
                        .then(
                            if (editing) Modifier.pointerInput(p.slot.id, placed) {
                                detectDragGesturesAfterLongPress(
                                    onDrag = { ch, d -> ch.consume(); drag += d },
                                    onDragEnd = {
                                        val cx = with(density) { (cellW * p.x + w / 2).toPx() } + drag.x
                                        val cy = with(density) { (cellH * p.y + h / 2).toPx() } + drag.y
                                        val target = placed.withIndex().minByOrNull { (_, o) ->
                                            val ox = with(density) { (cellW * o.x + cellW * o.slot.spanX / 2).toPx() }
                                            val oy = with(density) { (cellH * o.y + cellH * o.slot.spanY / 2).toPx() }
                                            hypot(ox - cx, oy - cy)
                                        }?.index ?: index
                                        drag = Offset.Zero
                                        if (target != index) edit.move(pageIndex, p.slot.id, target)
                                    },
                                    onDragCancel = { drag = Offset.Zero },
                                )
                            } else Modifier,
                        ),
                ) {
                    SlotContent(p, host, data, cb, w, h, live)
                    if (editing) EditBar(pageIndex, p.slot, edit)
                }
            }
        }
    }
}

@Composable
private fun SlotContent(p: Placed, host: WidgetHostManager, data: WidgetData, cb: WidgetCallbacks, w: Dp, h: Dp, live: Boolean) {
    val c = LocalCrimson.current
    val s = p.slot
    when {
        s.crimson == com.crimson.launcher.domain.CrimsonWidget.PHOTO -> com.crimson.launcher.photos.PhotoWidgetView(s.id, s.photoId)
        s.crimson != null -> CrimsonWidgetView(s.crimson, data, cb)
        s.appWidgetId != null && live -> {
            val id = s.appWidgetId
            AndroidView(
                factory = { ctx -> host.createView(ctx, id) ?: TextView(ctx).apply { text = "WIDGET UNAVAILABLE"; setTextColor(android.graphics.Color.GRAY) } },
                update = { host.updateSize(id, (w.value - 8).toInt(), (h.value - 8).toInt()) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        else -> Box(Modifier.fillMaxSize().background(c.surface), contentAlignment = Alignment.Center) { CText("PAUSED", size = 12.sp, color = c.textDim) }
    }
}

@Composable
private fun EditBar(page: Int, s: WidgetSlot, edit: WidgetEditActions) {
    Row(
        Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.75f)).padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Mini("W−") { edit.resize(page, s.id, -1, 0) }
        Mini("W+") { edit.resize(page, s.id, 1, 0) }
        Mini("H−") { edit.resize(page, s.id, 0, -1) }
        Mini("H+") { edit.resize(page, s.id, 0, 1) }
        Spacer(Modifier.weight(1f))
        Mini("✕") { edit.remove(page, s.id) }
    }
}

@Composable
private fun Mini(t: String, onClick: () -> Unit) {
    val c = LocalCrimson.current
    Box(Modifier.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp)) { CText(t, size = 12.sp, color = c.accent, weight = FontWeight.Bold) }
}

@Composable
private fun WidgetPicker(host: WidgetHostManager, onCrimson: (CrimsonWidget) -> Unit, onNative: (AppWidgetProviderInfo) -> Unit, onDismiss: () -> Unit) {
    val c = LocalCrimson.current
    val providers = remember { host.providers() }
    BottomSheetFrame(onDismiss) {
        Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState())) {
            SectionLabel("CRIMSON WIDGETS")
            CrimsonWidget.entries.forEach { t ->
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onCrimson(t) }.padding(vertical = 10.dp)) {
                    CText("› " + t.title, size = 15.sp, family = CrimsonFonts.orbitron, spacing = 1.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            SectionLabel("INSTALLED APP WIDGETS", trailing = "${providers.size}")
            CText("THIRD-PARTY WIDGETS MAY RUN THEIR OWN BACKGROUND UPDATES, INDEPENDENT OF CRIMSON. SOME NOTHING-EXCLUSIVE WIDGETS ONLY ALLOW THE NOTHING LAUNCHER TO HOST THEM.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 3)
            providers.forEach { p ->
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onNative(p) }.padding(vertical = 9.dp)) {
                    Column {
                        CText(host.label(p), size = 15.sp)
                        CText(host.appLabel(p).uppercase() + " · ${p.minWidth}×${p.minHeight}", size = 10.sp, color = c.textDim)
                    }
                }
            }
        }
    }
}
