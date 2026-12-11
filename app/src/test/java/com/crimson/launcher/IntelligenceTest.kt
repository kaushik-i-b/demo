package com.crimson.launcher

import com.crimson.launcher.commands.CommandAction
import com.crimson.launcher.commands.IntentParser
import com.crimson.launcher.commands.SettingsPage
import com.crimson.launcher.commands.isSensitive
import com.crimson.launcher.domain.AssistantProvider
import com.crimson.launcher.domain.PowerMode
import com.crimson.launcher.domain.ProfileId
import com.crimson.launcher.domain.ThemePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The example commands from the v2 brief, parsed offline and deterministically. */
class IntelligenceTest {
    private fun p(s: String) = IntentParser.parse(s)

    @Test fun callNick() = assertEquals(CommandAction.CallContact("nick"), p("Call Nick"))
    @Test fun whatsappNick() = assertEquals(CommandAction.MessageContact("nick", whatsapp = true), p("Message Nick on WhatsApp"))
    @Test fun smsNick() = assertEquals(CommandAction.MessageContact("nick", whatsapp = false), p("text nick"))
    @Test fun resume() = assertEquals(CommandAction.FindDocuments("resume"), p("Find my resume"))
    @Test fun goaPhotos() = assertEquals(CommandAction.FindPhotos("goa"), p("Find photos from Goa"))
    @Test fun ultra() = assertEquals(CommandAction.SetPowerMode(PowerMode.ULTRA), p("Activate Ultra mode"))
    @Test fun exitUltra() = assertEquals(CommandAction.ExitUltra, p("exit ultra mode"))
    @Test fun gaming() = assertEquals(CommandAction.ApplyProfile(ProfileId.GAMING), p("Enable gaming profile"))
    @Test fun themeBlue() = assertEquals(CommandAction.SetTheme(ThemePreset.BLUE), p("Change my theme to blue"))
    @Test fun torchOn() = assertEquals(CommandAction.Flashlight(true), p("Turn on the flashlight"))
    @Test fun torchOff() = assertEquals(CommandAction.Flashlight(false), p("flashlight off"))
    @Test fun bluetoothSettings() = assertEquals(CommandAction.OpenSettingsPage(SettingsPage.BLUETOOTH), p("Open Bluetooth settings"))
    @Test fun chatgpt() = assertEquals(CommandAction.TalkToAssistant(AssistantProvider.CHATGPT, null), p("Talk to ChatGPT"))
    @Test fun askGemini() = assertEquals(CommandAction.TalkToAssistant(AssistantProvider.GEMINI, "what is lidar"), p("ask gemini what is lidar"))
    @Test fun timer() = assertEquals(CommandAction.StartTimer(300), p("Start a timer for 5 minutes"))
    @Test fun timerNoDuration() = assertEquals(CommandAction.StartTimer(null), p("Start a timer"))
    @Test fun plainAppLaunchNotHijacked() { assertNull(p("open whatsapp")); assertNull(p("launch camera")); assertNull(p("show battery")) }
    @Test fun sensitivity() {
        assertTrue(CommandAction.CallContact("x").isSensitive())
        assertTrue(CommandAction.SetPowerMode(PowerMode.ULTRA).isSensitive())
        assertTrue(!CommandAction.Flashlight(true).isSensitive())
    }
}
