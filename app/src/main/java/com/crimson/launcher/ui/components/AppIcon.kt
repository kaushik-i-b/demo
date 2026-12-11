@file:OptIn(ExperimentalFoundationApi::class)

package com.crimson.launcher.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.data.IconCache
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.IconBackground
import com.crimson.launcher.domain.IconSettings
import com.crimson.launcher.domain.IconShape
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson
import com.crimson.launcher.ui.theme.hsvColor
import kotlin.math.abs

val LocalIconCache = staticCompositionLocalOf<IconCache?> { null }

/** Icon appearance + live context (notification counts etc.), provided once at the root. */
@Immutable
data class IconLook(
    val settings: IconSettings = IconSettings(),
    val counts: Map<String, Int> = emptyMap(),
    val calendarPackage: String? = null,
    val playingPackage: String? = null,
    val dayOfMonth: Int = 1,
)

val LocalIconLook = staticCompositionLocalOf { IconLook() }

/** Luminance → accent: keeps the glyph's shape and shading, recolours it to the theme. */
fun neonMatrix(accent: Color): ColorMatrix {
    val k = 0.75f
    val base = 0.25f * 255f
    fun row(a: Float) = floatArrayOf(a * k * 0.299f, a * k * 0.587f, a * k * 0.114f, 0f, a * base)
    return ColorMatrix(row(accent.red) + row(accent.green) + row(accent.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f))
}

private fun shapeFor(s: IconSettings, size: Dp): Shape? = when (s.shape) {
    IconShape.CHAMFER -> ChamferShape(size * (s.cornerPercent.coerceIn(0, 50) / 100f))
    IconShape.SQUARE -> RectangleShape
    IconShape.ROUNDED -> RoundedCornerShape(s.cornerPercent.coerceIn(0, 50))
    IconShape.CIRCLE -> CircleShape
    IconShape.NONE -> null
}

@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue") // assigned unconditionally; lint false positive
@Composable
fun AppIcon(app: AppEntry, style: IconStyle, size: Dp, modifier: Modifier = Modifier) {
    val cache = LocalIconCache.current
    val c = LocalCrimson.current
    val look = LocalIconLook.current
    val s = look.settings
    val generation = cache?.generation?.collectAsState()?.value ?: 0
    // Always re-resolve for the current key/style (produceState keeps old values across key changes).
    val icon by produceState(cache?.peek(app.key, style), app.key, style, generation) {
        value = cache?.peek(app.key, style)
        value = cache?.get(app.key, style)
    }
    val accent = s.accentHue?.let { hsvColor(it) } ?: c.accent
    val tint = when (style) {
        IconStyle.STEALTH -> Color(0xFFB4B4BC)
        IconStyle.ORIGINAL -> Color.Unspecified
        else -> accent
    }
    val filter = remember(tint, style, icon?.isAlphaMask) {
        when {
            style == IconStyle.ORIGINAL -> null
            icon?.isAlphaMask == true -> ColorFilter.tint(tint)
            else -> ColorFilter.colorMatrix(neonMatrix(tint))
        }
    }
    val shape = remember(s.shape, s.cornerPercent, size) { shapeFor(s, size) }
    val fill = when (s.background) {
        IconBackground.TILE -> c.tile
        IconBackground.BLACK -> Color.Black
        IconBackground.ACCENT -> accent.copy(alpha = 0.16f)
        IconBackground.NONE -> Color.Transparent
    }
    val plate: Modifier = when {
        style == IconStyle.ORIGINAL || shape == null -> Modifier
        style == IconStyle.HUD -> Modifier.background(fill, shape)
        style == IconStyle.STEALTH -> Modifier.neonPlate(c.textDim.copy(alpha = 0.5f), fill, shape, glow = 0f, strokeWidth = s.outlineDp.dp)
        else -> Modifier.neonPlate(accent.copy(alpha = if (s.outlineDp > 0f) 0.5f else 0f), fill, shape, glow = 0.25f, strokeWidth = s.outlineDp.coerceAtLeast(0.01f).dp)
    }
    Box(modifier.size(size).then(plate), contentAlignment = Alignment.Center) {
        if (style == IconStyle.HUD) HudBrackets(accent, s.outlineDp.coerceAtLeast(1f))
        val bmp = icon?.bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                modifier = Modifier.size(size * if (style == IconStyle.ORIGINAL || shape == null) 0.96f else 0.74f),
                colorFilter = filter,
                filterQuality = if (style == IconStyle.GLYPH) FilterQuality.None else FilterQuality.Medium,
            )
        } else {
            CText(app.label.take(2).uppercase(), size = (size.value * 0.3f).sp, color = accent, family = CrimsonFonts.orbitron, weight = FontWeight.Bold)
        }
        Badges(app, look, size, accent)
    }
}

@Composable
private fun HudBrackets(color: Color, stroke: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val l = size.minDimension * 0.24f
        val w = stroke * density
        val pts = listOf(Offset(0f, 0f) to Offset(1f, 1f), Offset(size.width, 0f) to Offset(-1f, 1f), Offset(0f, size.height) to Offset(1f, -1f), Offset(size.width, size.height) to Offset(-1f, -1f))
        for ((p, d) in pts) {
            drawLine(color, p, Offset(p.x + d.x * l, p.y), w)
            drawLine(color, p, Offset(p.x, p.y + d.y * l), w)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Badges(app: AppEntry, look: IconLook, size: Dp, accent: Color) {
    val c = LocalCrimson.current
    val s = look.settings
    val count = if (s.notificationDots) look.counts[app.packageName] ?: 0 else 0
    if (count > 0) {
        Box(
            Modifier.align(Alignment.TopEnd).size(size * 0.3f).background(accent, CircleShape).semantics { contentDescription = "$count notifications" },
            contentAlignment = Alignment.Center,
        ) { CText(if (count > 9) "9+" else "$count", size = (size.value * 0.15f).sp, color = Color.Black, family = CrimsonFonts.dots, weight = FontWeight.Black) }
    }
    if (s.contextBadges && app.packageName == look.calendarPackage) {
        Box(Modifier.align(Alignment.BottomEnd).background(Color.Black.copy(alpha = 0.85f), RectangleShape).padding(horizontal = 3.dp)) {
            CText("${look.dayOfMonth}", size = (size.value * 0.2f).sp, color = c.text, family = CrimsonFonts.dots, weight = FontWeight.Black)
        }
    }
    if (s.contextBadges && app.packageName == look.playingPackage) {
        Box(Modifier.align(Alignment.BottomStart).background(Color.Black.copy(alpha = 0.85f)).padding(horizontal = 3.dp)) {
            CText("▶", size = (size.value * 0.18f).sp, color = accent)
        }
    }
}

/** Optional per-icon gestures. A null handler leaves that direction to the home screen. */
@Immutable
class IconGestureHandlers(
    val onSwipeUp: (() -> Unit)? = null,
    val onSwipeDown: (() -> Unit)? = null,
    val onDoubleTap: (() -> Unit)? = null,
)

@Composable
fun AppTile(
    app: AppEntry,
    style: IconStyle,
    iconSize: Dp,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
    pinned: Boolean = false,
    gestures: IconGestureHandlers? = null,
) {
    val c = LocalCrimson.current
    val look = LocalIconLook.current
    val g by rememberUpdatedState(gestures)
    val swipeMod = if (gestures?.onSwipeUp != null || gestures?.onSwipeDown != null) {
        Modifier.pointerInput(app.key) {
            val threshold = 26.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var dx = 0f
                var dy = 0f
                while (true) {
                    val e = awaitPointerEvent()
                    val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed || ch.isConsumed) break
                    val d = ch.positionChange(); dx += d.x; dy += d.y
                    if (abs(dy) > threshold && abs(dy) > abs(dx) * 1.5f) {
                        val h = if (dy < 0) g?.onSwipeUp else g?.onSwipeDown
                        if (h != null) {
                            ch.consume(); h()
                            while (true) { val r = awaitPointerEvent(); r.changes.forEach { it.consume() }; if (r.changes.none { it.pressed }) break }
                        }
                        break
                    }
                    if (abs(dx) > threshold * 2) break
                }
            }
        }
    } else Modifier
    Column(
        modifier
            .then(swipeMod)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "App options", onDoubleClick = gestures?.onDoubleTap, role = Role.Button)
            .padding(vertical = look.settings.rowSpacingDp.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            AppIcon(app, style, iconSize)
            if (pinned) {
                Box(Modifier.align(Alignment.TopStart).padding(2.dp).size(5.dp).neonPlate(c.accent, c.accent, ChamferShape(1.dp), glow = 0f))
            }
        }
        if (showLabel && look.settings.showLabels) {
            Spacer(Modifier.height(5.dp))
            CText(
                app.label, Modifier.fillMaxWidth().padding(horizontal = 2.dp), size = look.settings.labelSize.sp, color = c.text.copy(alpha = 0.85f),
                weight = FontWeight.SemiBold, spacing = 0.3.sp, align = TextAlign.Center,
            )
        }
    }
}
