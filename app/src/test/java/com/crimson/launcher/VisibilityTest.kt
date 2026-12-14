package com.crimson.launcher

import com.crimson.launcher.domain.AppCategory
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.AppOverride
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.ProfileId
import com.crimson.launcher.domain.Profiles
import com.crimson.launcher.domain.Visibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VisibilityTest {
    private val reddit = AppEntry("com.reddit.frontpage/.Main", "Reddit", "com.reddit.frontpage", ".Main", AppCategory.SOCIAL)
    private val maps = AppEntry("com.google.android.apps.maps/.M", "Maps", "com.google.android.apps.maps", ".M", AppCategory.TRAVEL)
    private val game = AppEntry("com.supercell.clashofclans/.G", "Clash", "com.supercell.clashofclans", ".G", AppCategory.GAMES)

    @Test fun everyMissingAppHasAReason() {
        val s = Profiles.apply(LauncherSettings(), ProfileId.SLEEP)
        val r = Visibility.report(listOf(reddit, maps, game), s)
        assertEquals(3, r.total); assertEquals(1, r.shown)
        assertEquals(listOf(reddit, game).toSet(), r.hidden[Visibility.Reason.PROFILE]!!.toSet())
        assertNull(Visibility.reasonOf(maps, s))
    }

    @Test fun profileWithoutHiddenListNoLongerInheritsOne() {
        // v2.1.0 bug: Sleep (hides Social) → Endurance kept Reddit hidden.
        val s = Profiles.apply(Profiles.apply(LauncherSettings(), ProfileId.SLEEP), ProfileId.ENDURANCE)
        assertNull(Visibility.reasonOf(reddit, s))
    }

    @Test fun reasonsHaveAFixedPriority() {
        val s = LauncherSettings(appOverrides = mapOf(reddit.key to AppOverride(hidden = true))).let { it.copy(drawer = it.drawer.copy(privateApps = listOf(maps.key))) }
        assertEquals(Visibility.Reason.HIDDEN_BY_YOU, Visibility.reasonOf(reddit, s))
        assertEquals(Visibility.Reason.PRIVATE, Visibility.reasonOf(maps, s))
    }
}
