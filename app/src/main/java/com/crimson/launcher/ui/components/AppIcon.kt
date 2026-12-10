@file:OptIn(ExperimentalFoundationApi::class)

package com.crimson.launcher.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.data.IconCache
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson

val LocalIconCache = staticCompositionLocalOf<IconCache?> { null }

/** Luminance → accent: keeps the glyph's shape and shading, recolours it to the theme. */
fun neonMatrix(accent: Color): ColorMatrix {
    val k = 0.75f
    val base = 0.25f * 255f
    fun row(a: Float) = floatArrayOf(a * k * 0.299f, a * k * 0.587f, a * k * 0.114f, 0f, a * base)
    return ColorMatrix(row(accent.red) + row(accent.green) + row(accent.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f))
}

@Composable
fun AppIcon(app: AppEntry, style: IconStyle, size: Dp, modifier: Modifier = Modifier) {
    val cache = LocalIconCache.current
    val c = LocalCrimson.current
    // Generation bumps when packages update, so changed icons are re-rendered.
    val generation = cache?.generation?.collectAsState()?.value ?: 0
    // Always re-resolve for the *current* key/style: produceState keeps the previous value
    // across key changes, which would otherwise show the old style's bitmap.
    val icon by produceState(cache?.peek(app.key, style), app.key, style, generation) {
        value = cache?.peek(app.key, style)
        value = cache?.get(app.key, style)
    }
    val filter = remember(c.accent, style, icon?.isAlphaMask) {
        when {
            style == IconStyle.ORIGINAL -> null
            icon?.isAlphaMask == true -> ColorFilter.tint(c.accent)
            else -> ColorFilter.colorMatrix(neonMatrix(c.accent))
        }
    }
    val plate = remember(size) { ChamferShape(size * 0.2f) }
    Box(
        modifier
            .size(size)
            .then(if (style == IconStyle.TINTED) Modifier.neonPlate(c.accent.copy(alpha = 0.45f), c.tile, plate, glow = 0.25f) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = icon?.bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                modifier = Modifier.size(size * if (style == IconStyle.ORIGINAL) 1f else 0.74f),
                colorFilter = filter,
                filterQuality = FilterQuality.Medium,
            )
        } else {
            CText(app.label.take(2).uppercase(), size = (size.value * 0.3f).sp, color = c.accent, family = CrimsonFonts.orbitron, weight = FontWeight.Bold)
        }
    }
}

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
) {
    val c = LocalCrimson.current
    Column(
        modifier
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "App options", role = Role.Button)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            AppIcon(app, style, iconSize)
            if (pinned) {
                Box(Modifier.align(Alignment.TopEnd).padding(2.dp).size(5.dp).neonPlate(c.accent, c.accent, ChamferShape(1.dp), glow = 0f))
            }
        }
        if (showLabel) {
            Spacer(Modifier.height(5.dp))
            CText(
                app.label, Modifier.fillMaxWidth().padding(horizontal = 2.dp), size = 11.5.sp, color = c.text.copy(alpha = 0.85f),
                weight = FontWeight.SemiBold, spacing = 0.3.sp, align = TextAlign.Center,
            )
        }
    }
}
