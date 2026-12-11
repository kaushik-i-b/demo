@file:OptIn(ExperimentalTextApi::class)

package com.crimson.launcher.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.crimson.launcher.R
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.ThemePreset
import com.crimson.launcher.domain.Typography

@Immutable
data class CrimsonColors(
    val accent: Color,
    val accentDeep: Color,
    val background: Color = Color(0xFF050505),
    val surface: Color = Color(0xFF101014),
    val text: Color = Color(0xFFF2F2F2),
    val textDim: Color = Color(0xFF85858F),
    val warn: Color = Color(0xFFFFB020),
) {
    val accentFaint: Color get() = accent.copy(alpha = 0.14f)
    val tile: Color get() = lerp(surface, accentDeep, 0.18f)
}

val LocalCrimson = staticCompositionLocalOf { colorsFor(LauncherSettings()) }

/** Global decoration multiplier (0 = no glow). Written by CrimsonTheme; read by neonPlate. */
object ThemeRuntime {
    @Volatile var glow: Float = 1f
}

@Immutable
data class FontSet(val display: FontFamily, val body: FontFamily, val dots: FontFamily)

private object Families {
    val orbitron = FontFamily(
        Font(R.font.orbitron, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
        Font(R.font.orbitron, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
        Font(R.font.orbitron, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(800))),
    )
    val rajdhani = FontFamily(
        Font(R.font.rajdhani_medium, FontWeight.Medium),
        Font(R.font.rajdhani_semibold, FontWeight.SemiBold),
        Font(R.font.rajdhani_bold, FontWeight.Bold),
    )
    val dots = FontFamily(
        Font(R.font.doto, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
        Font(R.font.doto, FontWeight.Black, variationSettings = FontVariation.Settings(FontVariation.weight(900))),
    )
}

fun fontSetFor(t: Typography) = when (t) {
    Typography.TECH -> FontSet(Families.orbitron, Families.rajdhani, Families.dots)
    Typography.DOT -> FontSet(Families.dots, Families.rajdhani, Families.dots)
    Typography.CLEAN -> FontSet(FontFamily.SansSerif, FontFamily.SansSerif, Families.dots)
}

val LocalFontSet = staticCompositionLocalOf { fontSetFor(Typography.TECH) }

/** Kept as the v0.2 name so existing screens follow the selected typography automatically. */
object CrimsonFonts {
    val orbitron: FontFamily @Composable @ReadOnlyComposable get() = LocalFontSet.current.display
    val rajdhani: FontFamily @Composable @ReadOnlyComposable get() = LocalFontSet.current.body
    val dots: FontFamily @Composable @ReadOnlyComposable get() = LocalFontSet.current.dots
}

fun hsvColor(hue: Float, s: Float = 1f, v: Float = 1f): Color = Color.hsv(((hue % 360f) + 360f) % 360f, s, v)

fun colorsFor(s: LauncherSettings): CrimsonColors {
    val accent = if (s.theme == ThemePreset.CUSTOM) hsvColor(s.customHue) else Color(s.theme.argb)
    val deep = if (s.theme == ThemePreset.CRIMSON) Color(0xFFB30032) else lerp(accent, Color.Black, 0.35f)
    return CrimsonColors(accent = accent, accentDeep = deep)
}

@Composable
fun CrimsonTheme(settings: LauncherSettings, decorative: Boolean = true, content: @Composable () -> Unit) {
    val colors = remember(settings.theme, settings.customHue) { colorsFor(settings) }
    val fonts = remember(settings.typography) { fontSetFor(settings.typography) }
    ThemeRuntime.glow = if (decorative) settings.glow else 0f
    CompositionLocalProvider(LocalCrimson provides colors, LocalFontSet provides fonts, content = content)
}
