package com.crimson.launcher.ui.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.LockClock
import com.crimson.launcher.domain.LockColor
import com.crimson.launcher.domain.LockPlacement
import com.crimson.launcher.domain.LockSettings
import com.crimson.launcher.domain.Typography
import com.crimson.launcher.photos.LocalPhotoUi
import com.crimson.launcher.photos.PhotoBackground
import com.crimson.launcher.photos.rememberPhotoAnalysis
import com.crimson.launcher.photos.rememberPhotoPicker
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChoiceRow
import com.crimson.launcher.ui.components.CrimsonSwitch
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.components.PanelHeader
import com.crimson.launcher.ui.components.PanelSurface
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.theme.LocalCrimson
import com.crimson.launcher.ui.theme.fontSetFor
import java.time.LocalDateTime

class LockStudioActions(
    val update: ((LockSettings) -> LockSettings) -> Unit,
    val applyWallpaper: (photoId: String, t: com.crimson.launcher.domain.PhotoTransform, home: Boolean, lock: Boolean) -> Unit,
    val openCompanion: () -> Unit,
    val addTile: (() -> Unit)?,
    val openSystem: (android.content.Intent) -> Unit,
    val close: () -> Unit,
)

@Composable
fun lockColor(l: LockSettings, photoAccent: Long?): Color {
    val c = LocalCrimson.current
    return when (l.color) {
        LockColor.WHITE -> Color(0xFFF4F4F4)
        LockColor.PHOTO -> photoAccent?.let { Color(it.toInt()) } ?: c.accent
        LockColor.ACCENT -> c.accent
    }
}

/** Lock-screen-style layout used by the studio preview, the companion clock and Crimson Charge. */
@Composable
fun LockLayout(s: LauncherSettings, l: LockSettings, photoId: String?, now: LocalDateTime, battery: Int?, charging: Boolean, notifCount: Int?, media: String?, scale: Float = 1f) {
    val analysis = rememberPhotoAnalysis(photoId, s.photos.lockTransform, 9f / 19.5f)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (photoId != null) PhotoBackground(photoId, s.photos.lockTransform, 0.25f, 0, analysis, darkText = false)
        val align = when (l.placement) { LockPlacement.TOP -> Alignment.TopCenter; LockPlacement.CENTER -> Alignment.Center; LockPlacement.BOTTOM -> Alignment.BottomCenter }
        Column(Modifier.align(align).padding(vertical = (36 * scale).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ClockFace(l.clock, now, lockColor(l, analysis?.accent), scale = scale, family = fontSetFor(l.typography).display)
            Spacer(Modifier.height((8 * scale).dp))
            ClockInfoRow(now, battery, charging, if (l.showNotificationCount) notifCount else null, if (l.showMedia) media else null, l.showDate, l.showBattery, scale)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LockStudioScreen(
    s: LauncherSettings, now: LocalDateTime, battery: Int?, charging: Boolean, notifCount: Int?, media: String?,
    wallpaperResult: com.crimson.launcher.photos.WallpaperResult?, a: LockStudioActions,
) {
    val c = LocalCrimson.current
    val l = s.lock
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val store = LocalPhotoUi.current?.store
    val companionPhoto = when (l.companionBackground) {
        com.crimson.launcher.domain.CompanionBackground.LOCK_PHOTO -> s.photos.lockPhoto ?: s.photos.homePhoto
        com.crimson.launcher.domain.CompanionBackground.HOME_PHOTO -> s.photos.homePhoto
        com.crimson.launcher.domain.CompanionBackground.PLAIN -> null
    }?.takeIf { store?.exists(it) == true }
    val wallpaperStyle = androidx.compose.runtime.remember { com.crimson.launcher.launcher.SystemActions.wallpaperAndStyle(ctx) }
    val lockSettings = androidx.compose.runtime.remember { com.crimson.launcher.launcher.SystemActions.lockScreenSettings(ctx) }
    PanelSurface(alpha = 0.985f) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp)) {
            PanelHeader("LOCK SCREEN STUDIO", "LCK//", a.close)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                // ---------------------------------------------------------------- 1
                SectionLabel("1 · NATIVE ANDROID LOCK SCREEN WALLPAPER", trailing = "WORKS")
                CText("SETS THE WALLPAPER ANDROID SHOWS ON ITS OWN SECURE LOCK SCREEN (WallpaperManager, LOCK ONLY — YOUR HOME WALLPAPER IS NOT CHANGED).", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 3)
                Spacer(Modifier.height(8.dp))
                com.crimson.launcher.ui.customize.WallpaperEditor(
                    com.crimson.launcher.ui.customize.WallpaperTarget.LOCK, s.photos.lockPhoto ?: s.photos.homePhoto, s.photos.lockTransform, wallpaperResult,
                ) { id, t -> a.applyWallpaper(id, t, false, true) }
                Spacer(Modifier.height(18.dp))
                // ---------------------------------------------------------------- 2
                SectionLabel("2 · CRIMSON COMPANION CLOCK", trailing = "EXPERIMENTAL")
                CText("A CRIMSON SCREEN THAT CAN APPEAR ON TOP OF THE LOCK SCREEN WHEN YOU OPEN IT. IT DOES NOT REPLACE ANDROID'S LOCK SCREEN OR CLOCK: THE PHONE STAYS LOCKED, PIN/FINGERPRINT AND EMERGENCY CALL STAY ANDROID'S, AND A TAP CLOSES IT.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 5)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Box(Modifier.width(170.dp).aspectRatio(9f / 19.5f).clip(RoundedCornerShape(22.dp)).border(1.dp, c.accent.copy(alpha = 0.6f), RoundedCornerShape(22.dp))) {
                        LockLayout(s, l, companionPhoto, now, battery, charging, notifCount, media, scale = 0.42f)
                    }
                }
                CText("LIVE PREVIEW OF THE COMPANION CLOCK", Modifier.fillMaxWidth().padding(vertical = 4.dp), size = 9.sp, color = c.textDim, align = androidx.compose.ui.text.style.TextAlign.Center)
                SectionLabel("CLOCK", trailing = "${LockClock.entries.size} STYLES")
                Spacer(Modifier.height(6.dp))
                ChoiceRow(LockClock.entries, l.clock, { it.title }, { v -> a.update { it.copy(clock = v) } })
                Spacer(Modifier.height(8.dp))
                ChoiceRow(LockPlacement.entries, l.placement, { it.title }, { v -> a.update { it.copy(placement = v) } })
                Spacer(Modifier.height(8.dp))
                ChoiceRow(Typography.entries, l.typography, { it.title }, { v -> a.update { it.copy(typography = v) } })
                Spacer(Modifier.height(8.dp))
                ChoiceRow(LockColor.entries, l.color, { it.title }, { v -> a.update { it.copy(color = v) } })
                Spacer(Modifier.height(8.dp))
                CText("BACKGROUND", size = 12.sp, color = c.textDim)
                ChoiceRow(com.crimson.launcher.domain.CompanionBackground.entries, l.companionBackground, { it.title }, { v -> a.update { it.copy(companionBackground = v) } })
                CrimsonSwitch("DATE", l.showDate, { v -> a.update { it.copy(showDate = v) } })
                CrimsonSwitch("BATTERY", l.showBattery, { v -> a.update { it.copy(showBattery = v) } })
                CrimsonSwitch("MEDIA TITLE", l.showMedia, { v -> a.update { it.copy(showMedia = v) } })
                CrimsonSwitch("NOTIFICATION COUNT (NEVER CONTENT)", l.showNotificationCount, { v -> a.update { it.copy(showNotificationCount = v) } })
                CrimsonSwitch("ALLOW OVER THE LOCK SCREEN", l.companion, { v -> a.update { it.copy(companion = v) } })
                Spacer(Modifier.height(6.dp))
                NeonButton("OPEN COMPANION CLOCK NOW", a.openCompanion, Modifier.fillMaxWidth(), active = true, compact = true)
                CText("HOW TO USE IT ON THE LOCK SCREEN: TURN ON 'ALLOW OVER THE LOCK SCREEN', ADD THE 'CRIMSON CLOCK' TILE TO QUICK SETTINGS, THEN PULL DOWN QUICK SETTINGS ON THE LOCK SCREEN AND TAP IT. ANDROID DOES NOT LET APPS SHOW IT AUTOMATICALLY.", Modifier.padding(top = 4.dp), size = 9.5.sp, color = c.textDim, spacing = 0.5.sp, maxLines = 5)
                if (a.addTile != null) { Spacer(Modifier.height(6.dp)); NeonButton("ADD 'CRIMSON CLOCK' TILE TO QUICK SETTINGS", a.addTile, Modifier.fillMaxWidth(), compact = true) }
                Spacer(Modifier.height(18.dp))
                // ---------------------------------------------------------------- 3
                SectionLabel("3 · NATIVE ANDROID LOCK SCREEN SETTINGS", trailing = "SYSTEM")
                CText("THE SYSTEM LOCK SCREEN CLOCK, SHORTCUTS AND NOTIFICATION PRIVACY CAN ONLY BE CHANGED IN ANDROID / NOTHING OS. CRIMSON OPENS THOSE SCREENS FOR YOU:", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 3)
                Spacer(Modifier.height(6.dp))
                if (wallpaperStyle != null) NeonButton("WALLPAPER & STYLE → ${wallpaperStyle.appLabel.uppercase()}", { a.openSystem(wallpaperStyle.intent) }, Modifier.fillMaxWidth(), compact = true)
                else CText("NO SYSTEM WALLPAPER & STYLE EDITOR FOUND ON THIS PHONE.", size = 10.sp, color = c.warn)
                Spacer(Modifier.height(6.dp))
                if (lockSettings != null) NeonButton("LOCK SCREEN SETTINGS → ${lockSettings.appLabel.uppercase()}", { a.openSystem(lockSettings.intent) }, Modifier.fillMaxWidth(), compact = true)
                Spacer(Modifier.height(10.dp))
                Capability("LOCK SCREEN WALLPAPER", "CRIMSON CAN SET IT (SECTION 1)", true)
                Capability("COMPANION CLOCK OVER LOCK SCREEN", "EXPERIMENTAL, ON REQUEST ONLY", true)
                Capability("SYSTEM LOCK SCREEN CLOCK STYLE", "ANDROID / NOTHING OS ONLY", false)
                Capability("LOCK SCREEN SHORTCUTS & NOTIFICATIONS", "ANDROID / NOTHING OS ONLY", false)
                Capability("PIN, FINGERPRINT, EMERGENCY CALL", "ALWAYS ANDROID'S — NEVER TOUCHED", false)
                Spacer(Modifier.height(30.dp))
            }
        }
    }
}

@Composable
fun Capability(what: String, how: String, crimson: Boolean) {
    val c = LocalCrimson.current
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        CText(if (crimson) "✓" else "✕", Modifier.width(20.dp), size = 12.sp, color = if (crimson) c.accent else c.textDim)
        Column(Modifier.weight(1f)) {
            CText(what, size = 11.sp, color = c.text, spacing = 0.5.sp)
            CText(how, size = 9.sp, color = c.textDim, spacing = 0.5.sp)
        }
    }
}
