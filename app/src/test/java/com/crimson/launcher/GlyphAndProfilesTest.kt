package com.crimson.launcher

import com.crimson.launcher.domain.AppCategory
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.PowerMode
import com.crimson.launcher.domain.ProfileId
import com.crimson.launcher.domain.ProfileSettings
import com.crimson.launcher.domain.Profiles
import com.crimson.launcher.glyph.GlyphFrames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlyphAndProfilesTest {
    @Test fun batteryFrameSizeAndBrightness() {
        val f = GlyphFrames.battery(50, charging = false)
        assertEquals(625, f.size)
        assertTrue(f.all { it in 0..255 })
        assertTrue(f.count { it == GlyphFrames.ON } > 20)
    }

    @Test fun fullRingAt100MoreLitThanAt10() {
        assertTrue(GlyphFrames.battery(100, false).count { it == GlyphFrames.ON } > GlyphFrames.battery(10, false).count { it == GlyphFrames.ON })
    }

    @Test fun clockDigitsInsideMatrix() {
        val f = GlyphFrames.clock(23, 59)
        for (y in 0 until 25) for (x in 0 until 25) if (f[y * 25 + x] > 0) assertTrue(GlyphFrames.inCircle(x, y))
    }

    @Test fun profileAppliesAndClears() {
        val s = Profiles.apply(LauncherSettings(), ProfileId.SLEEP)
        assertEquals(ProfileId.SLEEP, s.profiles.active)
        assertEquals(PowerMode.SAVER, s.power.mode)
        assertTrue(AppCategory.GAMES in s.profiles.hiddenCategories)
        val cleared = Profiles.clear(s)
        assertNull(cleared.profiles.active); assertTrue(cleared.profiles.hiddenCategories.isEmpty())
    }

    @Test fun nightRuleWrapsMidnight() {
        val s = LauncherSettings(profiles = ProfileSettings(nightProfile = ProfileId.SLEEP, nightStartHour = 23, nightEndHour = 7, chargingProfile = ProfileId.PERFORMANCE))
        assertEquals(ProfileId.SLEEP, Profiles.desired(s, 2, charging = true))
        assertEquals(ProfileId.PERFORMANCE, Profiles.desired(s, 14, charging = true))
        assertNull(Profiles.desired(s, 14, charging = false))
    }

    @Test fun profileCannotEnableSearchWithoutPriorConsent() {
        val s = Profiles.apply(LauncherSettings(), ProfileId.TRAVEL) // TRAVEL wants media search
        assertEquals(false, s.search.media)
    }
}
