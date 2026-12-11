package com.crimson.launcher.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** WCAG relative luminance and contrast helpers (pure; unit-tested). */
object Contrast {
    private fun ch(c: Int): Double { val s = c / 255.0; return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4) }
    fun luminance(argb: Long): Double { val v = argb.toInt(); return 0.2126 * ch(v shr 16 and 255) + 0.7152 * ch(v shr 8 and 255) + 0.0722 * ch(v and 255) }
    fun ratio(a: Long, b: Long): Double { val la = luminance(a); val lb = luminance(b); return (max(la, lb) + 0.05) / (min(la, lb) + 0.05) }

    private fun mix(a: Long, b: Long, t: Double): Long {
        val x = a.toInt(); val y = b.toInt()
        fun m(s: Int) = (((x shr s) and 255) * (1 - t) + ((y shr s) and 255) * t).toInt().coerceIn(0, 255)
        return (0xFF000000L or (m(16).toLong() shl 16) or (m(8).toLong() shl 8) or m(0).toLong())
    }

    /** Moves [fg] toward black or white (whichever helps) until it reaches [min] contrast against [bg]. */
    fun ensure(fg: Long, bg: Long, min: Double): Long {
        if (ratio(fg, bg) >= min) return fg
        val target = if (luminance(bg) > 0.4) 0xFF000000L else 0xFFFFFFFFL
        var t = 0.0
        var c = fg
        while (t < 1.0 && ratio(c, bg) < min) { t += 0.05; c = mix(fg, target, t) }
        return c
    }

    /** Black scrim opacity so white text (≥ 4.5:1) is readable over a photo whose brightest relevant area has [lum]. */
    fun scrimForLightText(lum: Double, target: Double = 4.5): Float {
        val maxL = 1.05 / target - 0.05
        return if (lum <= maxL) 0f else (1.0 - maxL / lum).toFloat().coerceIn(0f, 0.9f)
    }

    /** White veil opacity so black text (≥ 4.5:1) is readable over a photo area of luminance [lum]. */
    fun veilForDarkText(lum: Double, target: Double = 4.5): Float {
        val minL = target * 0.05 - 0.05
        return if (lum >= minL) 0f else ((minL - lum) / (1.0 - lum)).toFloat().coerceIn(0f, 0.9f)
    }
}

/** Colour and detail analysis of a downsampled photo. Pure Kotlin so it runs in unit tests. */
data class PhotoAnalysis(
    val accent: Long,
    val monochrome: Boolean,
    val averageLum: Double,
    /** 95th-percentile luminance: the bright areas text must survive. */
    val brightLum: Double,
    /** 3 horizontal bands (top, middle, bottom): 95th-percentile luminance and edge detail. */
    val bandLum: List<Double>,
    val bandDetail: List<Double>,
) {
    /** Calmest band, preferring the top (clock's default) on near-ties. */
    val quietBand: Int get() {
        val best = bandDetail.indices.minByOrNull { bandDetail[it] } ?: 0
        return if (bandDetail[0] <= bandDetail[best] * 1.15) 0 else best
    }
}

object PhotoAnalyzer {
    private fun lum8(p: Int): Double = Contrast.luminance(0xFF000000L or (p.toLong() and 0xFFFFFF))

    fun analyze(pixels: IntArray, w: Int, h: Int): PhotoAnalysis {
        require(pixels.size >= w * h && w > 2 && h > 2)
        val lum = DoubleArray(w * h) { lum8(pixels[it]) }
        // Hue histogram weighted by saturation × value; near-greys are ignored.
        val bins = DoubleArray(36); val rs = DoubleArray(36); val gs = DoubleArray(36); val bs = DoubleArray(36)
        var coloured = 0
        for (p in pixels.take(w * h)) {
            val r = (p shr 16 and 255) / 255.0; val g = (p shr 8 and 255) / 255.0; val b = (p and 255) / 255.0
            val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val d = mx - mn
            val sat = if (mx == 0.0) 0.0 else d / mx
            if (sat < 0.25 || mx < 0.2) continue
            coloured++
            var hue = when (mx) { r -> 60 * (((g - b) / d) % 6); g -> 60 * ((b - r) / d + 2); else -> 60 * ((r - g) / d + 4) }
            if (hue < 0) hue += 360.0
            val i = (hue / 10).toInt().coerceIn(0, 35)
            val wgt = sat * mx
            bins[i] += wgt; rs[i] += r * wgt; gs[i] += g * wgt; bs[i] += b * wgt
        }
        val mono = coloured < (w * h) / 40
        val accent = if (mono) 0xFFE6E6E6L else {
            // Merge neighbours so a hue split across two bins still wins.
            val i = bins.indices.maxBy { bins[it] + 0.5 * bins[(it + 35) % 36] + 0.5 * bins[(it + 1) % 36] }
            val wsum = bins[i].coerceAtLeast(1e-9)
            var r = rs[i] / wsum; var g = gs[i] / wsum; var b = bs[i] / wsum
            // Lift to a vivid, usable accent while keeping the hue.
            val mx = max(r, max(g, b)).coerceAtLeast(1e-6); val k = 1.0 / mx
            r *= k; g *= k; b *= k
            0xFF000000L or ((r * 255).toLong().coerceIn(0, 255) shl 16) or ((g * 255).toLong().coerceIn(0, 255) shl 8) or (b * 255).toLong().coerceIn(0, 255)
        }
        fun p95(xs: List<Double>) = xs.sorted().let { it[((it.size - 1) * 0.95).toInt()] }
        val bandLum = ArrayList<Double>(); val bandDetail = ArrayList<Double>()
        for (band in 0 until 3) {
            val y0 = band * h / 3; val y1 = (band + 1) * h / 3
            val ls = ArrayList<Double>((y1 - y0) * w)
            var detail = 0.0; var n = 0
            for (y in y0 until y1) for (x in 0 until w) {
                val v = lum[y * w + x]; ls += v
                if (x + 1 < w) { detail += abs(v - lum[y * w + x + 1]); n++ }
                if (y + 1 < h) { detail += abs(v - lum[(y + 1) * w + x]); n++ }
            }
            bandLum += p95(ls); bandDetail += detail / n.coerceAtLeast(1)
        }
        return PhotoAnalysis(accent, mono, lum.average(), p95(lum.toList()), bandLum, bandDetail)
    }
}

/** The ten built-in themes. Each applies a complete, readable look on top of the current settings. */
data class BuiltInTheme(val id: String, val title: String, val needsPhoto: Boolean = false, val apply: (LauncherSettings) -> LauncherSettings)

object BuiltInThemes {
    private fun base(s: LauncherSettings, id: String) = s.copy(themeId = id, visualStyle = VisualStyle.CUSTOM, look = LookTokens(), animatedHud = false)

    val all: List<BuiltInTheme> = listOf(
        BuiltInTheme("crimson", "CRIMSON CYBERPUNK") { s -> VisualStyles.apply(VisualStyle.CRIMSON_CYBERPUNK, s).copy(themeId = "crimson", look = LookTokens(), wallpaper = WallpaperMode.CRIMSON) },
        BuiltInTheme("amoled", "PURE AMOLED") { s ->
            base(s, "amoled").copy(theme = ThemePreset.CRIMSON, typography = Typography.TECH, clockStyle = ClockStyle.MINIMAL, iconStyle = IconStyle.STEALTH,
                background = BackgroundMode.STATIC, wallpaper = WallpaperMode.CRIMSON, scanlines = false, glow = 0f,
                icons = s.icons.copy(shape = IconShape.NONE, background = IconBackground.NONE),
                look = LookTokens(background = 0xFF000000, surface = 0xFF000000, surfaceAlpha = 1f, textDim = 0xFF8A8A8A))
        },
        BuiltInTheme("monochrome", "MONOCHROME DOT") { s ->
            base(s, "monochrome").copy(theme = ThemePreset.MONO, typography = Typography.DOT, clockStyle = ClockStyle.DOT, iconStyle = IconStyle.GLYPH,
                background = BackgroundMode.STATIC, wallpaper = WallpaperMode.CRIMSON, scanlines = false, glow = 0.15f,
                icons = s.icons.copy(shape = IconShape.CIRCLE, background = IconBackground.BLACK),
                look = LookTokens(background = 0xFF000000, surface = 0xFF0C0C0C, secondary = 0xFFD71921, corner = CornerStyle.ROUNDED, cornerScale = 1.4f))
        },
        BuiltInTheme("white", "MINIMAL WHITE") { s ->
            base(s, "white").copy(theme = ThemePreset.MONO, typography = Typography.CLEAN, clockStyle = ClockStyle.MINIMAL, iconStyle = IconStyle.ORIGINAL,
                background = BackgroundMode.STATIC, wallpaper = WallpaperMode.CRIMSON, scanlines = false, glow = 0f,
                icons = s.icons.copy(shape = IconShape.NONE, background = IconBackground.NONE),
                look = LookTokens(dark = false, accent = 0xFF1A1A1A, background = 0xFFF6F6F3, surface = 0xFFFFFFFF, text = 0xFF111114, textDim = 0xFF5E5E66,
                    corner = CornerStyle.ROUNDED, cornerScale = 1.6f, surfaceAlpha = 1f, shadow = true))
        },
        BuiltInTheme("ocean", "OCEAN") { s ->
            base(s, "ocean").copy(theme = ThemePreset.CUSTOM, customHue = 192f, typography = Typography.CLEAN, clockStyle = ClockStyle.MINIMAL, iconStyle = IconStyle.NEON,
                background = BackgroundMode.GRID, wallpaper = WallpaperMode.CRIMSON, scanlines = false, glow = 0.5f,
                icons = s.icons.copy(shape = IconShape.ROUNDED, background = IconBackground.TILE),
                look = LookTokens(accent = 0xFF3FD0FF, secondary = 0xFF2BE0B5, background = 0xFF03121C, surface = 0xFF082233, textDim = 0xFF84A4B6, corner = CornerStyle.ROUNDED, cornerScale = 1.4f))
        },
        BuiltInTheme("pastel", "PASTEL") { s ->
            base(s, "pastel").copy(theme = ThemePreset.CUSTOM, customHue = 330f, typography = Typography.CLEAN, clockStyle = ClockStyle.MINIMAL, iconStyle = IconStyle.ORIGINAL,
                background = BackgroundMode.STATIC, wallpaper = WallpaperMode.CRIMSON, scanlines = false, glow = 0f,
                icons = s.icons.copy(shape = IconShape.CIRCLE, background = IconBackground.NONE),
                look = LookTokens(dark = false, accent = 0xFFC2588C, secondary = 0xFF6F8FD8, background = 0xFFFBF3F7, surface = 0xFFFFFFFF,
                    text = 0xFF2B2230, textDim = 0xFF6E6272, corner = CornerStyle.ROUNDED, cornerScale = 2f, surfaceAlpha = 0.96f, shadow = true))
        },
        BuiltInTheme("nature", "NATURE") { s ->
            base(s, "nature").copy(theme = ThemePreset.CUSTOM, customHue = 110f, typography = Typography.CLEAN, clockStyle = ClockStyle.MINIMAL, iconStyle = IconStyle.ORIGINAL,
                background = BackgroundMode.STATIC, wallpaper = WallpaperMode.CRIMSON, scanlines = false, glow = 0.1f,
                icons = s.icons.copy(shape = IconShape.ROUNDED, background = IconBackground.NONE),
                look = LookTokens(accent = 0xFF8CCB6E, secondary = 0xFFD4B276, background = 0xFF081009, surface = 0xFF112015, text = 0xFFEDF2E8, textDim = 0xFF93A58C,
                    corner = CornerStyle.ROUNDED, cornerScale = 1.5f))
        },
        BuiltInTheme("elegant", "ELEGANT") { s ->
            base(s, "elegant").copy(theme = ThemePreset.CUSTOM, customHue = 40f, typography = Typography.SERIF, clockStyle = ClockStyle.MINIMAL, iconStyle = IconStyle.STEALTH,
                background = BackgroundMode.STATIC, wallpaper = WallpaperMode.CRIMSON, scanlines = false, glow = 0.15f,
                icons = s.icons.copy(shape = IconShape.CIRCLE, background = IconBackground.NONE),
                look = LookTokens(accent = 0xFFD6B46F, secondary = 0xFFF1E6D0, background = 0xFF0B0A09, surface = 0xFF17140F, text = 0xFFF3EEE4, textDim = 0xFF9C9284,
                    corner = CornerStyle.SQUARE, borderScale = 0.8f))
        },
        BuiltInTheme("glass", "ADAPTIVE GLASS") { s ->
            val hasPhoto = s.photos.homePhoto != null
            base(s, "glass").copy(theme = ThemePreset.CUSTOM, typography = Typography.CLEAN, clockStyle = ClockStyle.MINIMAL, iconStyle = IconStyle.ORIGINAL,
                background = BackgroundMode.STATIC, wallpaper = if (hasPhoto) WallpaperMode.PHOTO else WallpaperMode.SYSTEM, scanlines = false, glow = 0.3f,
                icons = s.icons.copy(shape = IconShape.ROUNDED, background = IconBackground.NONE),
                photos = s.photos.copy(blur = if (hasPhoto) 2 else s.photos.blur),
                look = LookTokens(accent = 0xFFFFFFFF, surface = 0xFF1C1F26, surfaceAlpha = 0.55f, corner = CornerStyle.ROUNDED, cornerScale = 1.8f, accentFromPhoto = hasPhoto))
        },
        BuiltInTheme("photo", "PERSONAL PHOTO", needsPhoto = true) { s ->
            base(s, "photo").copy(theme = ThemePreset.CUSTOM, typography = Typography.CLEAN, clockStyle = ClockStyle.MINIMAL, iconStyle = IconStyle.ORIGINAL,
                background = BackgroundMode.STATIC, wallpaper = WallpaperMode.PHOTO, scanlines = false, glow = 0.25f,
                icons = s.icons.copy(shape = IconShape.ROUNDED, background = IconBackground.NONE),
                photos = s.photos.copy(blur = 0),
                look = LookTokens(surface = 0xFF14161B, surfaceAlpha = 0.72f, corner = CornerStyle.ROUNDED, cornerScale = 1.5f, accentFromPhoto = true))
        },
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }
}
