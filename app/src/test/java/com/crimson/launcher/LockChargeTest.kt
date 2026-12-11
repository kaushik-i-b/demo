package com.crimson.launcher

import com.crimson.launcher.domain.ChargeMath
import com.crimson.launcher.domain.ConfigCodec
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.LockClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class LockChargeTest {
    @Test fun eightClockStyles() = assertEquals(8, LockClock.entries.size)

    @Test fun chargeEstimateOnlyFromAndroid() {
        assertNull(ChargeMath.minutesToFull(null))
        assertNull(ChargeMath.minutesToFull(-1))
        assertEquals(2L, ChargeMath.minutesToFull(61_000))
        assertEquals("ANDROID HAS NO ESTIMATE YET", ChargeMath.format(null))
        assertEquals("FULL IN ~1 H 5 MIN", ChargeMath.format(65))
    }

    @Test fun experimentalFeaturesOffByDefault() {
        val s = LauncherSettings()
        assertFalse(s.lock.companion)
        assertFalse(s.charge.animation)
        assertFalse(s.charge.autoOpen)
        assertFalse(s.notifications.dashboard)
        assertFalse(s.photos.smartClock)
        assertFalse(s.drawer.useUsageAccess)
    }

    @Test fun lockAndEdgeSettingsRoundTrip() {
        val s = LauncherSettings().copy(lock = LauncherSettings().lock.copy(clock = LockClock.REACTOR), edge = LauncherSettings().edge.copy(side = com.crimson.launcher.domain.EdgeSide.LEFT))
        val back = ConfigCodec.decodeOrNull(ConfigCodec.encode(s))!!
        assertEquals(LockClock.REACTOR, back.lock.clock)
        assertEquals(com.crimson.launcher.domain.EdgeSide.LEFT, back.edge.side)
    }
}
