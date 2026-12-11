package com.crimson.launcher.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson
import kotlin.math.min

/**
 * Theme-aware plate shape: chamfered (cyberpunk), rounded or square, following the active design
 * tokens unless [style] is given. Reads snapshot state, so cached outlines refresh on theme change.
 */
class ChamferShape(
    private val cut: Dp,
    private val tl: Boolean = true,
    private val tr: Boolean = false,
    private val br: Boolean = true,
    private val bl: Boolean = false,
    private val style: com.crimson.launcher.domain.CornerStyle? = null,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val st = style ?: com.crimson.launcher.ui.theme.ThemeRuntime.corner
        val scale = if (style != null) 1f else com.crimson.launcher.ui.theme.ThemeRuntime.cornerScale
        val c = (with(density) { cut.toPx() } * scale).coerceAtMost(min(size.width, size.height) / 2f)
        val w = size.width
        val h = size.height
        when (st) {
            com.crimson.launcher.domain.CornerStyle.SQUARE -> return Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f, 0f, w, h))
            com.crimson.launcher.domain.CornerStyle.ROUNDED -> return Outline.Rounded(
                androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, androidx.compose.ui.geometry.CornerRadius(c * 1.2f, c * 1.2f)))
            else -> Unit
        }
        val p = Path().apply {
            moveTo(if (tl) c else 0f, 0f)
            lineTo(w - if (tr) c else 0f, 0f)
            if (tr) lineTo(w, c)
            lineTo(w, h - if (br) c else 0f)
            if (br) lineTo(w - c, h)
            lineTo(if (bl) c else 0f, h)
            if (bl) lineTo(0f, h - c)
            lineTo(0f, if (tl) c else 0f)
            close()
        }
        return Outline.Generic(p)
    }
}

fun Outline.asPath(): Path = when (this) {
    is Outline.Generic -> path
    is Outline.Rectangle -> Path().apply { addRect(rect) }
    is Outline.Rounded -> Path().apply { addRoundRect(roundRect) }
}

/** Chamfered panel with a controlled neon edge: soft halo passes + crisp 1dp line. */
fun Modifier.neonPlate(
    color: Color,
    fill: Color,
    shape: Shape = ChamferShape(10.dp),
    glow: Float = 0.6f,
    strokeWidth: Dp = 1.dp,
): Modifier = drawWithCache {
    val path = shape.createOutline(size, layoutDirection, this).asPath()
    val s1 = Stroke(width = 7.dp.toPx())
    val s2 = Stroke(width = 3.dp.toPx())
    val s3 = Stroke(width = strokeWidth.toPx() * com.crimson.launcher.ui.theme.ThemeRuntime.border)
    val g = glow * com.crimson.launcher.ui.theme.ThemeRuntime.glow
    val shadow = com.crimson.launcher.ui.theme.ThemeRuntime.shadow && fill.alpha > 0.5f
    val sh = 2.dp.toPx()
    onDrawBehind {
        if (shadow) {
            translate(0f, sh) { drawPath(path, Color.Black.copy(alpha = 0.10f)) }
            translate(0f, sh / 2) { drawPath(path, Color.Black.copy(alpha = 0.06f)) }
        }
        drawPath(path, fill)
        if (g > 0f) {
            drawPath(path, color.copy(alpha = (0.05f * g).coerceAtMost(1f)), style = s1)
            drawPath(path, color.copy(alpha = (0.14f * g).coerceAtMost(1f)), style = s2)
        }
        drawPath(path, color.copy(alpha = 0.85f), style = s3)
    }
}

/** Static scanline + micro-grid texture on its own layer (recorded once). */
fun Modifier.scanlines(color: Color, spacing: Dp = 3.dp, alpha: Float = 0.05f): Modifier = graphicsLayer().drawWithCache {
    val step = spacing.toPx().coerceAtLeast(2f)
    val path = Path()
    var y = 0f
    while (y < size.height) { path.moveTo(0f, y); path.lineTo(size.width, y); y += step }
    val stroke = Stroke(width = 1f)
    onDrawWithContent {
        drawContent()
        drawPath(path, color.copy(alpha = alpha), style = stroke)
    }
}

@Composable
fun CText(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 14.sp,
    color: Color = LocalCrimson.current.text,
    family: FontFamily = CrimsonFonts.rajdhani,
    weight: FontWeight = FontWeight.SemiBold,
    spacing: TextUnit = 0.8.sp,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = 1,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(color = color, fontSize = size, fontFamily = family, fontWeight = weight, letterSpacing = spacing, textAlign = align),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        softWrap = maxLines > 1,
    )
}

/** Section label: "// TITLE" with a hairline running to the edge. */
@Composable
fun SectionLabel(title: String, modifier: Modifier = Modifier, trailing: String? = null) {
    val c = LocalCrimson.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        CText("//", size = 11.sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black)
        Spacer(Modifier.width(6.dp))
        CText(title, size = 12.sp, color = c.textDim, family = CrimsonFonts.orbitron, weight = FontWeight.SemiBold, spacing = 2.sp)
        Spacer(Modifier.width(8.dp))
        Canvas(Modifier.weight(1f).height(8.dp)) {
            drawLine(c.accent.copy(alpha = 0.35f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1f)
            drawLine(c.accent, Offset(size.width - 10.dp.toPx(), size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx())
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            CText(trailing, size = 11.sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black)
        }
    }
}

@Composable
fun NeonButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    compact: Boolean = false,
) {
    val c = LocalCrimson.current
    val shape = remember { ChamferShape(if (compact) 6.dp else 9.dp) }
    Box(
        modifier
            .neonPlate(if (active) c.accent else c.accent.copy(alpha = 0.55f), if (active) c.accent.copy(alpha = 0.22f) else c.surface.copy(alpha = 0.85f), shape, glow = if (active) 1f else 0.3f)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = if (compact) 6.dp else 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        CText(label, size = if (compact) 12.sp else 14.sp, color = if (active) c.text else c.accent, weight = FontWeight.Bold, spacing = 1.5.sp)
    }
}

/** Discrete segmented bar (fraction 0..1). */
@Composable
fun SegmentedBar(fraction: Float, modifier: Modifier = Modifier, segments: Int = 24, color: Color = LocalCrimson.current.accent) {
    val dim = LocalCrimson.current.textDim.copy(alpha = 0.18f)
    Canvas(modifier.height(8.dp).semantics { contentDescription = "${(fraction * 100).toInt()} percent" }) {
        val gap = 2.dp.toPx()
        val w = (size.width - gap * (segments - 1)) / segments
        val lit = (fraction.coerceIn(0f, 1f) * segments)
        for (i in 0 until segments) {
            val x = i * (w + gap)
            val on = i < lit.toInt() || (i == lit.toInt() && lit - i > 0.5f)
            val skew = size.height * 0.35f
            val p = Path().apply {
                moveTo(x + skew, 0f); lineTo(x + w, 0f); lineTo(x + w - skew, size.height); lineTo(x, size.height); close()
            }
            drawPath(p, if (on) color else dim)
        }
    }
}

/** Tiny line chart of real samples. */
@Composable
fun Sparkline(values: FloatArray, modifier: Modifier = Modifier, color: Color = LocalCrimson.current.accent) {
    Canvas(modifier) {
        if (values.size < 2) {
            drawLine(color.copy(alpha = 0.25f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1f)
            return@Canvas
        }
        val minV = (values.minOrNull() ?: 0f)
        val maxV = (values.maxOrNull() ?: 1f)
        val range = (maxV - minV).takeIf { it > 0.01f } ?: 0.01f
        val p = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1)
            val y = size.height - (v - minV) / range * size.height * 0.85f - size.height * 0.075f
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        drawPath(p, color, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(color, 2.5.dp.toPx(), Offset(size.width, size.height - (values.last() - minV) / range * size.height * 0.85f - size.height * 0.075f))
    }
}

/** Circular arc gauge. */
@Composable
fun RingGauge(fraction: Float, modifier: Modifier = Modifier, color: Color = LocalCrimson.current.accent, thickness: Dp = 6.dp) {
    val track = LocalCrimson.current.textDim.copy(alpha = 0.15f)
    Canvas(modifier) {
        val t = thickness.toPx()
        val d = min(size.width, size.height) - t * 2
        val tl = Offset((size.width - d) / 2, (size.height - d) / 2)
        val sz = Size(d, d)
        val seg = 48
        val sweepTotal = 270f
        val per = sweepTotal / seg
        for (i in 0 until seg) {
            val on = i < (fraction.coerceIn(0f, 1f) * seg)
            drawArc(if (on) color else track, 135f + i * per, per * 0.72f, false, tl, sz, style = Stroke(t))
        }
    }
}

@Composable
fun CrimsonSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalCrimson.current
    Row(
        modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onChange(!checked) }
            .semantics { stateDescription = if (checked) "On" else "Off" }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CText(label, Modifier.weight(1f), size = 15.sp, color = c.text)
        Box(
            Modifier.size(48.dp, 22.dp).neonPlate(if (checked) c.accent else c.textDim, if (checked) c.accent.copy(alpha = 0.25f) else c.surface, ChamferShape(5.dp), glow = if (checked) 0.8f else 0f),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.padding(3.dp).size(18.dp, 16.dp).background(if (checked) c.accent else c.textDim, ChamferShape(3.dp)))
        }
    }
}

@Composable
fun CrimsonSlider(
    label: String,
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    display: (Float) -> String = { "${(it * 100).toInt()}%" },
) {
    val c = LocalCrimson.current
    // Local value while dragging; persisted once on release (avoids a DataStore write per frame).
    var local by remember(value) { mutableFloatStateOf(value) }
    val commit by rememberUpdatedState(onChange)
    val frac = ((local - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
    fun fromX(x: Float, w: Float) = (range.start + (x / w).coerceIn(0f, 1f) * (range.endInclusive - range.start))
    androidx.compose.foundation.layout.Column(modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CText(label, Modifier.weight(1f), size = 15.sp)
            CText(display(local), size = 13.sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black)
        }
        Spacer(Modifier.height(6.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .semantics {
                    contentDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(local, range)
                    setProgress { v -> val nv = v.coerceIn(range.start, range.endInclusive); local = nv; commit(nv); true }
                }
                .pointerInput(range) {
                    detectTapGestures { o -> val nv = fromX(o.x, size.width.toFloat()); local = nv; commit(nv) }
                }
                .pointerInput(range) {
                    detectHorizontalDragGestures(onDragEnd = { commit(local) }) { change, _ ->
                        change.consume(); local = fromX(change.position.x, size.width.toFloat())
                    }
                },
        ) {
            val cy = size.height / 2
            drawLine(c.textDim.copy(alpha = 0.3f), Offset(0f, cy), Offset(size.width, cy), 2.dp.toPx())
            drawLine(c.accent, Offset(0f, cy), Offset(size.width * frac, cy), 3.dp.toPx())
            val ticks = 20
            for (i in 0..ticks) {
                val x = size.width * i / ticks
                drawLine(c.textDim.copy(alpha = 0.35f), Offset(x, cy + 6.dp.toPx()), Offset(x, cy + (if (i % 5 == 0) 11 else 8).dp.toPx()), 1f)
            }
            val x = size.width * frac
            val k = 7.dp.toPx()
            val p = Path().apply { moveTo(x, cy - k); lineTo(x + k, cy); lineTo(x, cy + k); lineTo(x - k, cy); close() }
            drawPath(p, c.background)
            drawPath(p, c.accent, style = Stroke(2.dp.toPx()))
        }
    }
}

/** Wrapping row of choice chips: every option is visible (and reachable by accessibility). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { o -> NeonButton(label(o), { onSelect(o) }, active = o == selected, compact = true) }
    }
}
