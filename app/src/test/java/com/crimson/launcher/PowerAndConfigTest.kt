package com.crimson.launcher

import com.crimson.launcher.domain.AppCategory
import com.crimson.launcher.domain.ConfigCodec
import com.crimson.launcher.domain.CrimsonWidget
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.PowerMode
import com.crimson.launcher.domain.PowerRules
import com.crimson.launcher.domain.PowerSettings
import com.crimson.launcher.domain.ThemePreset
import com.crimson.launcher.domain.VisualStyle
import com.crimson.launcher.domain.VisualStyles
import com.crimson.launcher.domain.WidgetPage
import com.crimson.launcher.domain.WidgetSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerAndConfigTest {

    @Test fun balancedIndexesOnlyWhileCharging() {
        val s = LauncherSettings()
        assertFalse(PowerRules.effective(s, false, 0, charging = false).indexing)
        assertTrue(PowerRules.effective(s, false, 0, charging = true).indexing)
    }

    @Test fun systemSaverDowngradesToSaver() {
        val st = PowerRules.effective(LauncherSettings(), systemSaver = true, thermalStatus = 0, charging = false)
        assertEquals(PowerMode.SAVER, st.mode)
        assertFalse(st.animations)
    }

    @Test fun thermalKillsAnimation() {
        val s = LauncherSettings(power = PowerSettings(mode = PowerMode.PERFORMANCE))
        assertFalse(PowerRules.effective(s, false, PowerRules.THERMAL_SEVERE, false).animations)
    }

    @Test fun ultraDisablesAiWidgetsGlyphIndexing() {
        val st = PowerRules.effective(LauncherSettings(power = PowerSettings(mode = PowerMode.ULTRA)), false, 0, true)
        assertTrue(st.ultra); assertFalse(st.ai); assertFalse(st.widgetsLive); assertFalse(st.glyph); assertFalse(st.indexing)
        assertEquals(0L, st.sampleMs)
    }

    @Test fun autoUltraAndRestore() {
        val s = LauncherSettings(power = PowerSettings(mode = PowerMode.BALANCED, autoUltraAt = 15))
        assertNull(PowerRules.autoTransition(s, 40, charging = false))
        val ultra = PowerRules.autoTransition(s, 15, charging = false)!!
        assertEquals(PowerMode.ULTRA, ultra.power.mode)
        val restored = PowerRules.autoTransition(ultra, 16, charging = true)!!
        assertEquals(PowerMode.BALANCED, restored.power.mode)
    }

    @Test fun manualExitSuppressesReentryUntilCharging() {
        val s = LauncherSettings(power = PowerSettings(mode = PowerMode.SAVER, autoUltraAt = 20))
        val ultra = PowerRules.autoTransition(s, 10, false)!!
        val exited = PowerRules.setMode(ultra, PowerMode.SAVER, 10)
        assertTrue(exited.power.autoSuppressed)
        assertNull(PowerRules.autoTransition(exited, 9, false))
        val charged = PowerRules.autoTransition(exited, 9, true)!!
        assertFalse(charged.power.autoSuppressed)
    }

    @Test fun toggleUltraReturnsToPreviousMode() {
        val s = LauncherSettings(power = PowerSettings(mode = PowerMode.PERFORMANCE))
        val on = PowerRules.toggleUltra(s, 50)
        assertEquals(PowerMode.ULTRA, on.power.mode)
        assertEquals(PowerMode.PERFORMANCE, PowerRules.toggleUltra(on, 50).power.mode)
    }

    @Test fun configRoundTrip() {
        val s = LauncherSettings(theme = ThemePreset.CYAN, favorites = listOf("a/b"), recents = listOf("x/y"))
        assertEquals(s, ConfigCodec.decodeOrNull(ConfigCodec.encode(s)))
    }

    @Test fun unknownFieldsAndMissingFieldsTolerated() {
        val d = ConfigCodec.decodeOrNull("""{"schema":2,"theme":"MATRIX","futureField":42}""")
        assertNotNull(d); assertEquals(ThemePreset.MATRIX, d!!.theme)
    }

    @Test fun backupStripsPersonalDataAndNativeWidgets() {
        val s = LauncherSettings(
            recents = listOf("x/y"), launchCounts = mapOf("x/y" to 3),
            widgetPages = listOf(WidgetPage(listOf(WidgetSlot("n", appWidgetId = 7), WidgetSlot("c", crimson = CrimsonWidget.CLOCK)))),
        )
        val json = ConfigCodec.exportBackup(s)
        assertFalse(json.contains("x/y"))
        val r = ConfigCodec.import(json, LauncherSettings()) as ConfigCodec.ImportResult.Backup
        assertEquals(listOf(CrimsonWidget.CLOCK), r.settings.widgetPages.first().slots.mapNotNull { it.crimson })
    }

    @Test fun themeExportHasNoLayout() {
        val s = LauncherSettings(favorites = listOf("secret/app"), profiles = com.crimson.launcher.domain.ProfileSettings(hiddenCategories = listOf(AppCategory.FINANCE)))
        val json = ConfigCodec.exportTheme(VisualStyles.apply(VisualStyle.GLYPH_MATRIX, s))
        assertFalse(json.contains("secret/app"))
        val r = ConfigCodec.import(json, LauncherSettings()) as ConfigCodec.ImportResult.Theme
        assertEquals(IconStyle.GLYPH, r.apply(LauncherSettings()).iconStyle)
    }

    @Test fun rejectsNewerSchemaAndJunk() {
        assertTrue(ConfigCodec.import("""{"kind":"crimson-backup","schema":99,"config":{}}""", LauncherSettings()) is ConfigCodec.ImportResult.Invalid)
        assertTrue(ConfigCodec.import("not json", LauncherSettings()) is ConfigCodec.ImportResult.Invalid)
    }
}
