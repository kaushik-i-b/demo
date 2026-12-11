package com.crimson.launcher

import com.crimson.launcher.commands.CommandAction
import com.crimson.launcher.commands.IntentParser
import com.crimson.launcher.commands.SettingsPage
import com.crimson.launcher.domain.AppCategory
import com.crimson.launcher.domain.AssistantProvider
import com.crimson.launcher.domain.NotifCategory
import com.crimson.launcher.domain.PowerMode
import com.crimson.launcher.search.Ranking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchCommandsV21Test {
    @Test fun briefCommands() {
        assertEquals(CommandAction.OpenPanel("CONTROL"), IntentParser.parse("open control centre"))
        assertEquals(CommandAction.OpenPanel("CONTROL"), IntentParser.parse("open control center"))
        assertEquals(CommandAction.SetPowerMode(PowerMode.ULTRA), IntentParser.parse("enable ultra"))
        assertEquals(CommandAction.ApplyTheme("ocean", "OCEAN"), IntentParser.parse("change theme to ocean"))
        assertEquals(CommandAction.ShowNotifications(NotifCategory.WORK), IntentParser.parse("show work notifications"))
        assertEquals(CommandAction.SearchApps("", AppCategory.FINANCE), IntentParser.parse("open finance apps"))
        assertEquals(CommandAction.OpenPanel("WIDGETS"), IntentParser.parse("open my photo widgets"))
        assertEquals(CommandAction.AdjustBrightness(1), IntentParser.parse("increase brightness"))
        assertEquals(CommandAction.AdjustBrightness(-1), IntentParser.parse("lower the brightness"))
        assertEquals(CommandAction.OpenSettingsPage(SettingsPage.WIFI), IntentParser.parse("open wifi settings"))
        // Opens the ChatGPT app; Crimson does not claim to drive ChatGPT's voice mode.
        assertEquals(CommandAction.TalkToAssistant(AssistantProvider.CHATGPT, null), IntentParser.parse("talk to chatgpt"))
    }

    @Test fun moreThemesAndPanels() {
        assertEquals(CommandAction.ApplyTheme("white", "MINIMAL WHITE"), IntentParser.parse("minimal white theme"))
        assertEquals(CommandAction.ApplyTheme("crimson", "CRIMSON CYBERPUNK"), IntentParser.parse("cyberpunk theme"))
        assertEquals(CommandAction.OpenPanel("LOCK_STUDIO"), IntentParser.parse("lock screen studio"))
        assertEquals(CommandAction.ShowNotifications(null), IntentParser.parse("show notifications"))
        assertEquals(CommandAction.SearchApps("", AppCategory.GAMES), IntentParser.parse("show games"))
        // v2.0 colour commands keep working.
        assertTrue(IntentParser.parse("change my theme to blue") is CommandAction.SetTheme)
    }

    @Test fun typoTolerance() {
        assertTrue(Ranking.score("whatsap", "WhatsApp") > 0f)
        assertTrue(Ranking.score("spotfiy", "Spotify") > 0f)     // transposition
        assertTrue(Ranking.score("calculater", "Calculator") > 0f)
        assertTrue(Ranking.score("blutooth", "Bluetooth") > 0f)
        assertEquals(0f, Ranking.score("xyzq", "Calendar"), 0f)
        assertEquals(1, Ranking.damerau("spotfiy", "spotify"))
        assertTrue("exact beats typo", Ranking.score("spotify", "Spotify") > Ranking.score("spotfiy", "Spotify"))
    }
}
