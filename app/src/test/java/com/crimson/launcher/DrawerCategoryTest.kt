package com.crimson.launcher

import com.crimson.launcher.domain.AppCategory
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.Categorizer
import com.crimson.launcher.domain.CategoryHint
import com.crimson.launcher.domain.ConfigCodec
import com.crimson.launcher.domain.DrawerModel
import com.crimson.launcher.domain.DrawerSettings
import com.crimson.launcher.domain.LauncherSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerCategoryTest {
    private fun cat(pkg: String, label: String = pkg, hint: CategoryHint = CategoryHint.NONE, system: Boolean = false) = Categorizer.categorize(label, pkg, hint, system)

    /** Accuracy over a labelled sample of real packages (no app-name guessing). */
    @Test fun classificationAccuracy() {
        val expected = mapOf(
            "com.whatsapp" to AppCategory.COMMUNICATION, "com.google.android.gm" to AppCategory.COMMUNICATION, "com.instagram.android" to AppCategory.SOCIAL,
            "com.phonepe.app" to AppCategory.FINANCE, "com.snapwork.hdfc" to AppCategory.FINANCE, "com.flipkart.android" to AppCategory.SHOPPING,
            "in.swiggy.android" to AppCategory.SHOPPING, "com.openai.chatgpt" to AppCategory.AI, "com.anthropic.claude" to AppCategory.AI,
            "com.github.android" to AppCategory.DEVELOPMENT, "com.spotify.music" to AppCategory.ENTERTAINMENT, "com.netflix.mediaclient" to AppCategory.ENTERTAINMENT,
            "com.google.android.apps.photos" to AppCategory.PHOTOGRAPHY, "com.nothing.camera" to AppCategory.PHOTOGRAPHY, "com.google.android.apps.maps" to AppCategory.TRAVEL,
            "com.ubercab" to AppCategory.TRAVEL, "com.strava" to AppCategory.HEALTH, "com.google.android.calculator" to AppCategory.UTILITIES,
            "com.android.chrome" to AppCategory.UTILITIES, "com.supercell.clashofclans" to AppCategory.GAMES, "com.android.settings" to AppCategory.SYSTEM,
            "notion.id" to AppCategory.PRODUCTIVITY, "com.microsoft.office.word" to AppCategory.PRODUCTIVITY, "com.google.android.apps.youtube.kids" to AppCategory.ENTERTAINMENT,
        )
        val correct = expected.count { (pkg, want) -> cat(pkg) == want }
        assertEquals("all labelled packages classified correctly", expected.size, correct)
    }

    @Test fun unknownAppsAreUncategorizedNotGuessed() {
        // v2.0 guessed FINANCE for any label containing "pay"/"card" — v2.1 does not.
        assertEquals(AppCategory.UNCATEGORIZED, cat("com.example.cardiogame", "Cardio Payday"))
        assertEquals(AppCategory.UNCATEGORIZED, cat("org.someone.notes", "Banking Notes"))
    }

    @Test fun androidMetadataUsedWhenNotInDatabase() {
        assertEquals(AppCategory.GAMES, cat("com.indie.puzzle", hint = CategoryHint.GAME))
        assertEquals(AppCategory.PHOTOGRAPHY, cat("com.indie.cam", hint = CategoryHint.IMAGE))
        assertEquals(AppCategory.TRAVEL, cat("com.indie.maps", hint = CategoryHint.MAPS))
    }

    @Test fun bankPackagesByStrictTokens() {
        assertEquals(AppCategory.FINANCE, cat("com.idfcfirstbank.mobile"))
        assertEquals(AppCategory.SYSTEM, cat("com.vendor.oem.tool", system = true))
    }

    private fun app(key: String, c: AppCategory) = AppEntry(key, key, key.substringBefore('/'), "X", c)

    @Test fun userOverrideWinsAndPersists() {
        var d = DrawerSettings()
        val a = app("com.x/A", AppCategory.UNCATEGORIZED)
        d = DrawerModel.create(d, "daily", "abc")
        d = DrawerModel.assign(d, a.key, "c:abc")
        assertEquals("c:abc", DrawerModel.categoryOf(a, d))
        val s = LauncherSettings(drawer = d)
        val restored = ConfigCodec.decodeOrNull(ConfigCodec.encode(s))!!
        assertEquals("c:abc", DrawerModel.categoryOf(a, restored.drawer))
        assertEquals("DAILY", DrawerModel.title("c:abc", restored.drawer))
    }

    @Test fun deleteRenameReorder() {
        var d = DrawerSettings()
        val g = app("com.g/A", AppCategory.GAMES)
        d = DrawerModel.rename(d, "GAMES", "play")
        assertEquals("PLAY", DrawerModel.title("GAMES", d))
        d = DrawerModel.delete(d, "GAMES")
        assertEquals(AppCategory.UNCATEGORIZED.name, DrawerModel.categoryOf(g, d))
        val before = DrawerModel.order(d)
        d = DrawerModel.move(d, before[1], -1)
        assertEquals(before[1], DrawerModel.order(d)[0])
        d = DrawerModel.restoreBuiltIns(d)
        assertEquals("GAMES", DrawerModel.categoryOf(g, d))
    }

    @Test fun legacyCategoriesStillDecode() {
        // A v2.0 config with old category names must still load (backward compatibility).
        val v2 = """{"schema":2,"profiles":{"hiddenCategories":["MEDIA","TOOLS","OTHER"]}}"""
        val s = ConfigCodec.decodeOrNull(v2)
        assertNotNull(s)
        assertEquals(listOf(AppCategory.ENTERTAINMENT, AppCategory.UTILITIES, AppCategory.UNCATEGORIZED), s!!.profiles.hiddenCategories.map { it.canonical })
        assertTrue(AppCategory.visible.none { it.legacy })
    }

    @Test fun recentInstallsAndLetters() {
        val now = 1_000_000_000_000L
        val apps = listOf(AppEntry("a/A", "Zed", "a", "A", AppCategory.OTHER, installTime = now - 86_400_000L), AppEntry("b/B", "9gag", "b", "B", AppCategory.OTHER, installTime = now - 40 * 86_400_000L))
        assertEquals(listOf("a/A"), DrawerModel.recentlyInstalled(apps, now).map { it.key })
        assertEquals('#', DrawerModel.letterOf("9gag")); assertEquals('Z', DrawerModel.letterOf("zed"))
    }
}
