package com.crimson.launcher

import com.crimson.launcher.domain.ConfigCodec
import com.crimson.launcher.domain.ControlCentreSettings
import com.crimson.launcher.domain.DrawerBackground
import com.crimson.launcher.domain.DrawerLayout
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.TileShape
import com.crimson.launcher.ui.customize.CustomSection
import com.crimson.launcher.ui.customize.SectionMerge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V211Test {
    @Test fun sixDistinctVisibleLayouts() {
        assertEquals(listOf("GRID", "LIST", "CATEGORIES", "COMPACT", "FOLDERS", "SEARCH_FIRST"), DrawerLayout.visible.map { it.name })
    }

    @Test fun drawerSettingsPersistThroughDataStoreJson() {
        val s = LauncherSettings().let { it.copy(drawer = it.drawer.copy(layout = DrawerLayout.COMPACT, columns = 6, iconScale = 1.2f, showLabels = false, background = DrawerBackground.PHOTO, photo = "abc")) }
        val back = ConfigCodec.decodeOrNull(ConfigCodec.encode(s))!!
        assertEquals(s.drawer, back.drawer)
    }

    @Test fun upgradeFromV210OneHanded() {
        // A config written by v2.1.0 (schema 4) that used the old ONE_HANDED layout.
        val v210 = """{"schema":4,"drawer":{"layout":"ONE_HANDED","overrides":{"com.x/A":"c:abc"},"custom":[{"id":"c:abc","name":"DAILY"}]}}"""
        val s = ConfigCodec.decodeOrNull(v210)!!
        assertEquals(DrawerLayout.COMPACT, s.drawer.layout)
        assertTrue(s.drawer.oneHanded)
        assertEquals("c:abc", s.drawer.overrides["com.x/A"])
        assertEquals(5, s.schema)
    }

    @Test fun v210BackupStillImports() {
        val backup = ConfigCodec.exportBackup(LauncherSettings().let { it.copy(drawer = it.drawer.copy(layout = DrawerLayout.LIST)) })
        val r = ConfigCodec.import(backup, LauncherSettings())
        assertTrue(r is ConfigCodec.ImportResult.Backup)
    }

    @Test fun applyingOneSectionNeverTouchesAnother() {
        val cur = LauncherSettings()
        val draft = cur.copy(drawer = cur.drawer.copy(layout = DrawerLayout.FOLDERS), controlCentre = ControlCentreSettings(shape = TileShape.CIRCLE), clockStyle = cur.clockStyle)
        val applied = SectionMerge.apply(CustomSection.DRAWER, cur, draft)
        assertEquals(DrawerLayout.FOLDERS, applied.drawer.layout)
        assertEquals("control centre untouched", cur.controlCentre, applied.controlCentre)
        val cc = SectionMerge.apply(CustomSection.CONTROL, cur, draft)
        assertEquals(TileShape.CIRCLE, cc.controlCentre.shape)
        assertEquals("drawer untouched", cur.drawer, cc.drawer)
    }

    @Test fun resetKeepsUserDataButRestoresLook() {
        val s = LauncherSettings().let { it.copy(drawer = it.drawer.copy(layout = DrawerLayout.LIST, columns = 6, overrides = mapOf("k" to "GAMES"), privateApps = listOf("p"))) }
        val r = SectionMerge.reset(CustomSection.DRAWER, s)
        assertEquals(DrawerLayout.CATEGORIES, r.drawer.layout)
        assertEquals(0, r.drawer.columns)
        assertEquals(mapOf("k" to "GAMES"), r.drawer.overrides)
        assertEquals(listOf("p"), r.drawer.privateApps)
    }

    @Test fun cancelIsJustNotApplying() {
        val cur = LauncherSettings()
        val draft = cur.copy(drawer = cur.drawer.copy(layout = DrawerLayout.LIST))
        assertFalse(SectionMerge.apply(CustomSection.DRAWER, cur, cur) != cur)
        assertTrue(SectionMerge.apply(CustomSection.DRAWER, cur, draft) != cur)
    }

    @Test fun ultraModeUnaffectedByDrawerLayout() {
        // Power policy is independent of the drawer layout: Ultra still disables decoration.
        val s = LauncherSettings().let { it.copy(drawer = it.drawer.copy(layout = DrawerLayout.COMPACT), power = it.power.copy(mode = com.crimson.launcher.domain.PowerMode.ULTRA)) }
        val st = com.crimson.launcher.domain.PowerRules.effective(s, systemSaver = false, thermalStatus = 0, charging = false)
        assertFalse(st.decorative)
    }
}
