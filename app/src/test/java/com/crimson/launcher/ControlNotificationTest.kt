package com.crimson.launcher

import com.crimson.launcher.domain.AppCategory
import com.crimson.launcher.domain.ConfigCodec
import com.crimson.launcher.domain.ControlId
import com.crimson.launcher.domain.ControlKind
import com.crimson.launcher.domain.GestureAction
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.NotifCategory
import com.crimson.launcher.domain.NotifInput
import com.crimson.launcher.domain.NotificationRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlNotificationTest {
    private fun n(pkg: String = "com.example", title: String? = null, text: String? = null, cat: String? = null, imp: Int = 3, work: Boolean = false, app: AppCategory? = null) =
        NotifInput(pkg, title, text, cat, imp, work, app, false)

    @Test fun groupingCategories() {
        assertEquals(NotifCategory.CRITICAL, NotificationRules.classify(n(cat = "call")))
        assertEquals(NotifCategory.CRITICAL, NotificationRules.classify(n(cat = "alarm")))
        assertEquals(NotifCategory.FINANCE, NotificationRules.classify(n(text = "Rs 2,500 debited from A/c XX1234", app = AppCategory.COMMUNICATION)))
        assertEquals(NotifCategory.FINANCE, NotificationRules.classify(n(app = AppCategory.FINANCE, text = "Statement ready")))
        assertEquals(NotifCategory.WORK, NotificationRules.classify(n(work = true, text = "Standup in 5")))
        assertEquals(NotifCategory.PROMOTIONS, NotificationRules.classify(n(text = "Flat 50% off — today only")))
        assertEquals(NotifCategory.SOCIAL, NotificationRules.classify(n(app = AppCategory.SOCIAL, text = "Asha liked your photo")))
        assertEquals(NotifCategory.SILENT, NotificationRules.classify(n(imp = 2, text = "Sync complete")))
        assertEquals(NotifCategory.PERSONAL, NotificationRules.classify(n(app = AppCategory.COMMUNICATION, text = "See you at 7?")))
    }

    @Test fun userRulesWin() {
        assertEquals(NotifCategory.WORK, NotificationRules.classify(n(pkg = "com.slack", text = "50% off"), mapOf("com.slack" to NotifCategory.WORK)))
    }

    @Test fun otpsAreHiddenAndCritical() {
        val otp = n(title = "HDFC Bank", text = "482913 is your OTP for login. Do not share.")
        assertTrue(NotificationRules.isOtp(otp.title, otp.text))
        val cat = NotificationRules.classify(otp)
        assertEquals(NotifCategory.CRITICAL, cat)
        val shown = NotificationRules.displayText(otp, cat)!!
        assertFalse(shown.contains("482913"))
        // Numbers without an OTP keyword are not treated as codes.
        assertFalse(NotificationRules.isOtp("Order", "Your order 12345 has shipped"))
    }

    @Test fun financialTextIsNeverDisplayed() {
        val f = n(text = "INR 4,999.00 spent on card ending 4417")
        val cat = NotificationRules.classify(f)
        assertEquals(NotifCategory.FINANCE, cat)
        assertFalse(NotificationRules.displayText(f, cat)!!.contains("4417"))
    }

    @Test fun criticalNeverClearedByClearAll() {
        assertFalse(NotificationRules.clearable(NotifCategory.CRITICAL, true))
        assertTrue(NotificationRules.clearable(NotifCategory.PROMOTIONS, true))
        assertFalse(NotificationRules.clearable(NotifCategory.PROMOTIONS, false))
    }

    @Test fun restrictedTogglesAreNotDirect() {
        // Android does not let apps toggle these: the tile must open Android UI, never fake a state.
        for (id in listOf(ControlId.WIFI, ControlId.BLUETOOTH, ControlId.MOBILE_DATA, ControlId.AIRPLANE, ControlId.HOTSPOT, ControlId.NFC, ControlId.LOCATION, ControlId.BATTERY_SAVER))
            assertNotEquals(id.name, ControlKind.DIRECT, id.kind)
        assertEquals(ControlKind.DIRECT, ControlId.FLASHLIGHT.kind)
    }

    @Test fun swipeDownMigration() {
        // v2.0 default (search) moves to the Control Centre; a custom choice is kept.
        val old = ConfigCodec.decodeOrNull("""{"schema":3,"gestures":{"swipeDown":"SEARCH"}}""")!!
        assertEquals(GestureAction.CONTROL_CENTRE, old.gestures.swipeDown)
        val custom = ConfigCodec.decodeOrNull("""{"schema":3,"gestures":{"swipeDown":"WIDGETS"}}""")!!
        assertEquals(GestureAction.WIDGETS, custom.gestures.swipeDown)
        val current = ConfigCodec.decodeOrNull(ConfigCodec.encode(LauncherSettings(gestures = LauncherSettings().gestures.copy(swipeDown = GestureAction.SEARCH))))!!
        assertEquals("a v2.1 user's explicit choice survives", GestureAction.SEARCH, current.gestures.swipeDown)
    }

    @Test fun notificationContentNeverInBackups() {
        // The dashboard keeps contents in memory only; settings/backups hold preferences, not notifications.
        val s = LauncherSettings(notifications = LauncherSettings().notifications.copy(dashboard = true, rules = mapOf("com.x" to NotifCategory.WORK)))
        val backup = ConfigCodec.exportBackup(s)
        assertTrue(backup.contains("com.x"))
        assertFalse(backup.contains("activeNotifications"))
    }
}
