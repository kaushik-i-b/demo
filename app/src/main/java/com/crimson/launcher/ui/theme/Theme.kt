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
    val secondary: Color = accent,
    val dark: Boolean = true,
    val shadow: Boolean = false,
) {
    val accentFaint: Color get() = accent.copy(alpha = 0.14f)
    val tile: Color get() = lerp(surface, accentDeep, 0.18f)
}

val LocalCrimson = staticCompositionLocalOf { colorsFor(LauncherSettings()) }

/**
 * Global decoration tokens read while drawing (neonPlate, ChamferShape). Snapshot state, so cached
 * drawings (drawWithCache) are invalidated automatically when the theme changes.
 */
object ThemeRuntime {
    private val glowState = androidx.compose.runtime.mutableFloatStateOf(1f)
    var glow: Float get() = glowState.floatValue; set(v) { glowState.floatValue = v }
    private val cornerState = androidx.compose.runtime.mutableStateOf(com.crimson.launcher.domain.CornerStyle.CHAMFER)
    var corner: com.crimson.launcher.domain.CornerStyle get() = cornerState.value; set(v) { cornerState.value = v }
    private val cornerScaleState = androidx.compose.runtime.mutableFloatStateOf(1f)
    var cornerScale: Float get() = cornerScaleState.floatValue; set(v) { cornerScaleState.floatValue = v }
    private val shadowState = androidx.compose.runtime.mutableStateOf(false)
    var shadow: Boolean get() = shadowState.value; set(v) { shadowState.value = v }
    private val borderState = androidx.compose.runtime.mutableFloatStateOf(1f)
    var border: Float get() = borderState.floatValue; set(v) { borderState.floatValue = v }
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
    // Platform families only: no bundled or unlicensed fonts.
    Typography.SERIF -> FontSet(FontFamily.Serif, FontFamily.Serif, FontFamily.Serif)
    Typography.MONO -> FontSet(FontFamily.Monospace, FontFamily.Monospace, Families.dots)
}

val LocalFontSet = staticCompositionLocalOf { fontSetFor(Typography.TECH) }

/** Kept as the v0.2 name so existing screens follow the selected typography automatically. */
object CrimsonFonts {
    val orbitron: FontFamily @Composable @ReadOnlyComposable get() = LocalFontSet.current.display
    val rajdhani: FontFamily @Composable @ReadOnlyComposable get() = LocalFontSet.current.body
    val dots: FontFamily @Composable @ReadOnlyComposable get() = LocalFontSet.current.dots
}

fun hsvColor(hue: Float, s: Float = 1f, v: Float = 1f): Color = Color.hsv(((hue % 360f) + 360f) % 360f, s, v)

fun colorsFor(s: LauncherSettings, photoAccent: Long? = null): CrimsonColors {
    val l = s.look
    val bg = l.background ?: if (l.dark) 0xFF050505 else 0xFFF5F5F2
    val text = l.text ?: if (l.dark) 0xFFF2F2F2 else 0xFF121214
    val dim = l.textDim ?: if (l.dark) 0xFF85858F else 0xFF5C5C64
    val surface = l.surface ?: if (l.dark) 0xFF101014 else 0xFFFFFFFF
    val rawAccent: Long = when {
        l.accentFromPhoto && photoAccent != null -> photoAccent
        l.accent != null -> l.accent
        s.theme == ThemePreset.CUSTOM -> hsvArgb(s.customHue)
        else -> s.theme.argb
    }
    // Accents double as label colours: keep them at least 3:1 against the background.
    val accentL = com.crimson.launcher.domain.Contrast.ensure(rawAccent, bg, 3.0)
    val accent = Color(accentL.toInt())
    val deep = if (s.theme == ThemePreset.CRIMSON && l.accent == null && !l.accentFromPhoto) Color(0xFFB30032) else lerp(accent, if (l.dark) Color.Black else Color.White, 0.35f)
    val secondary = l.secondary?.let { Color(com.crimson.launcher.domain.Contrast.ensure(it, bg, 3.0).toInt()) } ?: accent
    return CrimsonColors(
        accent = accent, accentDeep = deep,
        background = Color(bg.toInt()),
        surface = Color(surface.toInt()).copy(alpha = l.surfaceAlpha.coerceIn(0.3f, 1f)),
        text = Color(com.crimson.launcher.domain.Contrast.ensure(text, bg, 7.0).toInt()),
        textDim = Color(com.crimson.launcher.domain.Contrast.ensure(dim, bg, 4.5).toInt()),
        secondary = secondary, dark = l.dark, shadow = l.shadow,
    )
}

fun hsvArgb(hue: Float): Long { val c = hsvColor(hue); return 0xFF000000L or ((c.red * 255).toLong() shl 16) or ((c.green * 255).toLong() shl 8) or (c.blue * 255).toLong() }

/** Accent extracted from the current home photo (set by the photo module; null = none). */
val LocalPhotoAccent = staticCompositionLocalOf<Long?> { null }

@Composable
fun CrimsonTheme(settings: LauncherSettings, decorative: Boolean = true, global: Boolean = true, content: @Composable () -> Unit) {
    val photoAccent = LocalPhotoAccent.current
    val colors = remember(settings.theme, settings.customHue, settings.look, photoAccent) { colorsFor(settings, photoAccent) }
    val fonts = remember(settings.typography) { fontSetFor(settings.typography) }
    if (global) {
        ThemeRuntime.glow = if (decorative) settings.glow else 0f
        ThemeRuntime.corner = settings.look.corner
        ThemeRuntime.cornerScale = settings.look.cornerScale
        ThemeRuntime.border = settings.look.borderScale
        ThemeRuntime.shadow = settings.look.shadow
        val view = androidx.compose.ui.platform.LocalView.current
        val dark = settings.look.dark
        androidx.compose.runtime.SideEffect {
            (view.context as? android.app.Activity)?.window?.let { w ->
                androidx.core.view.WindowCompat.getInsetsController(w, view).run {
                    isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark
                }
            }
        }
    }
    CompositionLocalProvider(LocalCrimson provides colors, LocalFontSet provides fonts, content = content)
}
