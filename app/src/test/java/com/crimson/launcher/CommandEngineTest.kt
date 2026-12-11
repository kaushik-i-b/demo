package com.crimson.launcher

import com.crimson.launcher.commands.CommandAction
import com.crimson.launcher.commands.CommandContext
import com.crimson.launcher.commands.LocalCommandEngine
import com.crimson.launcher.domain.AppCategory
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.Categorizer
import com.crimson.launcher.domain.CategoryHint
import com.crimson.launcher.domain.move
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandEngineTest {
    private fun app(label: String, pkg: String, cat: AppCategory = AppCategory.OTHER) =
        AppEntry("$pkg/$pkg.Main", label, pkg, "$pkg.Main", cat)

    private val apps = listOf(
        app("WhatsApp", "com.whatsapp", AppCategory.SOCIAL),
        app("Instagram", "com.instagram.android", AppCategory.SOCIAL),
        app("Spotify", "com.spotify.music", AppCategory.ENTERTAINMENT),
        app("HDFC Bank", "com.snapwork.hdfc", AppCategory.FINANCE),
        app("Camera", "com.nothing.camera", AppCategory.PHOTOGRAPHY),
        app("Calculator", "com.nothing.calculator", AppCategory.UTILITIES),
    )
    private val engine = LocalCommandEngine()
    private fun top(input: String) = engine.suggest(input, CommandContext(apps)).first().action

    @Test fun opensWhatsApp() {
        val a = top("Open WhatsApp")
        assertTrue(a is CommandAction.LaunchApp && a.app.packageName == "com.whatsapp")
    }

    @Test fun naturalVariationAndAlias() {
        val a = top("hey can you please launch wa")
        assertTrue(a is CommandAction.LaunchApp && a.app.packageName == "com.whatsapp")
        val b = top("insta")
        assertTrue(b is CommandAction.LaunchApp && b.app.packageName == "com.instagram.android")
    }

    @Test fun camera() = assertEquals(CommandAction.OpenCamera, top("launch the camera"))

    @Test fun settings() = assertEquals(CommandAction.OpenSystemSettings, top("open settings"))

    @Test fun battery() = assertEquals(CommandAction.ShowBattery, top("show battery"))

    @Test fun calculator() = assertEquals(CommandAction.OpenCalculator, top("open calculator"))

    @Test fun banking() = assertEquals(CommandAction.SearchApps("", AppCategory.FINANCE), top("find banking apps"))

    @Test fun search() {
        val a = top("search spot")
        assertTrue(a is CommandAction.SearchApps || (a is CommandAction.LaunchApp && a.app.label == "Spotify"))
        assertTrue(engine.suggest("search spot", CommandContext(apps)).any { it.action == CommandAction.SearchApps("spot") })
    }

    @Test fun blankGivesNothing() = assertTrue(engine.suggest("   ", CommandContext(apps)).isEmpty())

    @Test fun categorizerFinance() {
        assertEquals(AppCategory.FINANCE, Categorizer.categorize("HDFC Bank", "com.snapwork.hdfc", CategoryHint.NONE, false))
        assertEquals(AppCategory.FINANCE, Categorizer.categorize("Google Pay", "com.google.android.apps.nbu.paisa.user", CategoryHint.NONE, false))
        assertEquals(AppCategory.GAMES, Categorizer.categorize("Chess", "com.chess.app", CategoryHint.GAME, false))
    }

    @Test fun reorder() {
        assertEquals(listOf("b", "a", "c"), listOf("a", "b", "c").move("a", 1))
        assertEquals(listOf("a", "b", "c"), listOf("a", "b", "c").move("a", -1))
    }
}
