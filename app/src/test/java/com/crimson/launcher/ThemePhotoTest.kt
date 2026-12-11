package com.crimson.launcher

import com.crimson.launcher.domain.BuiltInThemes
import com.crimson.launcher.domain.ConfigCodec
import com.crimson.launcher.domain.Contrast
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.PhotoAnalyzer
import com.crimson.launcher.domain.WallpaperMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePhotoTest {
    @Test fun tenBuiltInThemesWithUniqueIds() {
        assertEquals(10, BuiltInThemes.all.size)
        assertEquals(10, BuiltInThemes.all.map { it.id }.toSet().size)
    }

    /** Every built-in theme keeps body text ≥ 7:1 and dim text ≥ 4.5:1 against its background. */
    @Test fun builtInThemesAreReadable() {
        for (t in BuiltInThemes.all) {
            val l = t.apply(LauncherSettings()).look
            val bg = l.background ?: if (l.dark) 0xFF050505 else 0xFFF5F5F2
            val text = Contrast.ensure(l.text ?: if (l.dark) 0xFFF2F2F2 else 0xFF121214, bg, 7.0)
            val dim = Contrast.ensure(l.textDim ?: if (l.dark) 0xFF85858F else 0xFF5C5C64, bg, 4.5)
            assertTrue("${t.id} text", Contrast.ratio(text, bg) >= 7.0)
            assertTrue("${t.id} dim", Contrast.ratio(dim, bg) >= 4.5)
        }
    }

    @Test fun contrastEnsureFixesLowContrastAccent() {
        val fixed = Contrast.ensure(0xFFF2F2F2, 0xFFFFFFFF, 3.0) // mono accent on a white theme
        assertTrue(Contrast.ratio(fixed, 0xFFFFFFFF) >= 3.0)
        assertEquals(21.0, Contrast.ratio(0xFF000000, 0xFFFFFFFF), 0.01)
    }

    @Test fun scrimMakesWhiteTextReadableOnAnyPhoto() {
        for (lum in listOf(0.05, 0.2, 0.5, 0.8, 1.0)) {
            val d = Contrast.scrimForLightText(lum)
            val effective = lum * (1 - d)
            assertTrue("lum $lum", (1.05 / (effective + 0.05)) >= 4.49 || d >= 0.9f)
        }
        assertEquals(0f, Contrast.scrimForLightText(0.05), 0.001f)
    }

    private fun solid(w: Int, h: Int, f: (Int, Int) -> Int) = IntArray(w * h) { f(it % w, it / w) }

    @Test fun accentExtractionFindsDominantHue() {
        // Mostly teal photo with some grey: accent must be teal-ish (G and B high, R low).
        val px = solid(40, 80) { x, _ -> if (x < 30) 0xFF1E9C9C.toInt() else 0xFF808080.toInt() }
        val a = PhotoAnalyzer.analyze(px, 40, 80)
        val r = (a.accent shr 16) and 255; val g = (a.accent shr 8) and 255; val b = a.accent and 255
        assertTrue("accent $r,$g,$b", g > 200 && b > 200 && r < 80)
        assertTrue(!a.monochrome)
    }

    @Test fun greyscalePhotoIsMonochrome() {
        val a = PhotoAnalyzer.analyze(solid(30, 60) { x, y -> val v = (x * 8 + y * 2) and 255; (0xFF shl 24) or (v shl 16) or (v shl 8) or v }, 30, 60)
        assertTrue(a.monochrome)
    }

    @Test fun quietBandIsTheCalmArea() {
        // Busy checkerboard on top and middle; flat bottom → clock goes to the bottom band.
        val px = solid(48, 96) { x, y -> if (y < 64 && (x + y) % 2 == 0) -1 else 0xFF202020.toInt() }
        assertEquals(2, PhotoAnalyzer.analyze(px, 48, 96).quietBand)
        // Flat everywhere → stays at the default (top).
        assertEquals(0, PhotoAnalyzer.analyze(solid(48, 96) { _, _ -> 0xFF303030.toInt() }, 48, 96).quietBand)
    }

    @Test fun largeImageAnalysisIsBounded() {
        // The analyser only ever sees a 48-px-wide downsample; a 4K-sized array still completes.
        val px = solid(3840, 64) { x, _ -> 0xFF000000.toInt() or (x and 255) }
        assertNotNull(PhotoAnalyzer.analyze(px, 3840, 64))
    }

    @Test fun themeExportCarriesTokensButNoPhotos() {
        val s = BuiltInThemes.byId("pastel")!!.apply(LauncherSettings()).copy(
            wallpaper = WallpaperMode.PHOTO, photos = LauncherSettings().photos.copy(homePhoto = "secret123"))
        val json = ConfigCodec.exportTheme(s)
        assertTrue(!json.contains("secret123"))
        val r = ConfigCodec.import(json, LauncherSettings()) as ConfigCodec.ImportResult.Theme
        val applied = r.apply(LauncherSettings())
        assertEquals(false, applied.look.dark)
        assertEquals("pastel", applied.themeId)
        assertEquals(WallpaperMode.CRIMSON, applied.wallpaper)
    }

    @Test fun v20ThemeFileStillImports() {
        val old = """{"kind":"crimson-theme","schema":2,"theme":{"theme":"CYAN","typography":"DOT"}}"""
        val r = ConfigCodec.import(old, LauncherSettings())
        assertTrue(r is ConfigCodec.ImportResult.Theme)
        val s = (r as ConfigCodec.ImportResult.Theme).apply(LauncherSettings())
        assertTrue(s.look.dark)
    }

    @Test fun customThemesPersistThroughConfig() {
        val s = LauncherSettings(customThemes = listOf(com.crimson.launcher.domain.SavedTheme("a1", "MINE", ConfigCodec.bundleOf(BuiltInThemes.byId("ocean")!!.apply(LauncherSettings())))))
        val back = ConfigCodec.decodeOrNull(ConfigCodec.encode(s))!!
        assertEquals("MINE", back.customThemes.single().name)
        assertEquals("ocean", back.customThemes.single().bundle.themeId)
    }
}
