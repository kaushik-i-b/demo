package com.crimson.launcher.ui.customize

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.DrawerBackground
import com.crimson.launcher.domain.DrawerLayout
import com.crimson.launcher.domain.DrawerSettings
import com.crimson.launcher.domain.IconShape
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.launcher.Edition
import com.crimson.launcher.launcher.UsageAccess
import com.crimson.launcher.photos.rememberPhotoPicker
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChoiceRow
import com.crimson.launcher.ui.components.CrimsonSlider
import com.crimson.launcher.ui.components.CrimsonSwitch
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.theme.LocalCrimson

/**
 * Every drawer control in one place, with a live preview of the real drawer. [update] either writes
 * immediately (Settings) or edits a draft (Customise → Apply / Cancel / Reset).
 */
@Composable
fun DrawerEditor(s: LauncherSettings, apps: List<AppEntry>, update: ((LauncherSettings) -> LauncherSettings) -> Unit, showPreview: Boolean = true) {
    val c = LocalCrimson.current
    val ctx = LocalContext.current
    val d = s.drawer
    fun ud(t: (DrawerSettings) -> DrawerSettings) = update { it.copy(drawer = t(it.drawer)) }
    val pickPhoto = rememberPhotoPicker { id -> ud { it.copy(background = DrawerBackground.PHOTO, photo = id) } }
    if (showPreview) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { DrawerPreview(s, apps) }
        CText("LIVE PREVIEW · ${d.layout.title}", Modifier.fillMaxWidth(), size = 9.sp, color = c.textDim, spacing = 1.sp, align = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(10.dp))
    }
    SectionLabel("LAYOUT")
    Spacer(Modifier.height(6.dp))
    ChoiceRow(DrawerLayout.visible, d.layout, { it.title }, { v -> ud { it.copy(layout = v) } })
    CText(when (d.layout) {
        DrawerLayout.GRID -> "EVERY APP A–Z IN ONE GRID, WITH FREQUENT AND NEW APPS ON TOP."
        DrawerLayout.LIST -> "ONE APP PER ROW WITH ITS CATEGORY, GROUPED BY LETTER."
        DrawerLayout.CATEGORIES -> "APPS GROUPED UNDER CATEGORY HEADERS. EDIT TO RENAME, REORDER OR DRAG APPS."
        DrawerLayout.COMPACT -> "DENSE ICON-ONLY GRID (TWO EXTRA COLUMNS, SMALLER ICONS, NO LABELS)."
        DrawerLayout.FOLDERS -> "ONE FOLDER PER CATEGORY; TAP A FOLDER TO OPEN IT."
        DrawerLayout.SEARCH_FIRST -> "KEYBOARD OPENS IMMEDIATELY; RECENT APPS AND CATEGORY CHIPS ONLY."
        else -> ""
    }, size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 2)
    CrimsonSwitch("ONE-HANDED (SEARCH AT THE BOTTOM)", d.oneHanded, { v -> ud { it.copy(oneHanded = v) } })
    Spacer(Modifier.height(10.dp))
    SectionLabel("ICONS IN THE DRAWER")
    Spacer(Modifier.height(6.dp))
    CText("COLUMNS", size = 12.sp, color = c.textDim)
    ChoiceRow(listOf(0, 3, 4, 5, 6), d.columns, { if (it == 0) "LIKE HOME (${s.gridColumns})" else "$it" }, { v -> ud { it.copy(columns = v) } })
    CrimsonSlider("ICON SIZE", d.iconScale, { v -> ud { it.copy(iconScale = v) } }, range = 0.7f..1.4f, display = { "${(it * 100).toInt()}%" })
    CrimsonSwitch("APP NAMES", d.showLabels, { v -> ud { it.copy(showLabels = v) } })
    CrimsonSlider("LABEL SIZE", s.icons.labelSize, { v -> update { it.copy(icons = it.icons.copy(labelSize = v)) } }, range = 9f..15f, display = { "${it.toInt()} SP" })
    CText("ICON STYLE (SHARED WITH HOME)", size = 12.sp, color = c.textDim)
    ChoiceRow(IconStyle.entries, s.iconStyle, { it.title }, { v -> update { it.copy(iconStyle = v) } })
    Spacer(Modifier.height(4.dp))
    ChoiceRow(IconShape.entries, s.icons.shape, { it.title }, { v -> update { it.copy(icons = it.icons.copy(shape = v)) } })
    CrimsonSwitch("A–Z FAST SCROLL", d.fastScroll, { v -> ud { it.copy(fastScroll = v) } })
    Spacer(Modifier.height(10.dp))
    SectionLabel("BACKGROUND")
    Spacer(Modifier.height(6.dp))
    ChoiceRow(DrawerBackground.entries, d.background, { it.title }, { v -> if (v == DrawerBackground.PHOTO && d.photo == null && s.photos.homePhoto == null) pickPhoto() else ud { it.copy(background = v) } })
    if (d.background == DrawerBackground.PHOTO) {
        Row { NeonButton(if (d.photo == null) "CHOOSE DRAWER PHOTO (NOW: HOME PHOTO)" else "CHANGE DRAWER PHOTO", pickPhoto, compact = true) }
        CrimsonSlider("PHOTO DIMMING", d.photoDim, { v -> ud { it.copy(photoDim = v) } }, range = 0.2f..0.9f)
    } else CrimsonSlider("OPACITY", d.backgroundAlpha, { v -> ud { it.copy(backgroundAlpha = v) } }, range = 0.5f..1f)
    Spacer(Modifier.height(10.dp))
    SectionLabel("SECTIONS & BEHAVIOUR")
    CrimsonSwitch("FREQUENTLY USED", d.showFrequent, { v -> ud { it.copy(showFrequent = v) } })
    CrimsonSwitch("RECENTLY INSTALLED (14 DAYS)", d.showRecentInstalls, { v -> ud { it.copy(showRecentInstalls = v) } })
    if (!Edition.lite) {
        val granted = UsageAccess.granted(ctx)
        CrimsonSwitch("RANK FREQUENT WITH ANDROID USAGE ACCESS", d.useUsageAccess && granted, { v -> if (v && !granted) UsageAccess.request(ctx) else ud { it.copy(useUsageAccess = v) } })
        CText("PRIVACY: USAGE ACCESS LETS CRIMSON READ HOW LONG EACH APP WAS USED. IT IS READ ONLY WHEN THE DRAWER OPENS AND NEVER LEAVES THE PHONE. OFF BY DEFAULT.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 3)
    }
    CrimsonSwitch("SEPARATE WORK PROFILE TAB", d.separateWork, { v -> ud { it.copy(separateWork = v) } })
    CrimsonSwitch("PULL DOWN AT TOP TO CLOSE", d.swipeDownToClose, { v -> ud { it.copy(swipeDownToClose = v) } })
    CrimsonSwitch("OPEN KEYBOARD AUTOMATICALLY", d.autoKeyboard, { v -> ud { it.copy(autoKeyboard = v) } })
    CrimsonSwitch("PRIVATE FOLDER NEEDS BIOMETRIC / SCREEN LOCK", d.privateRequiresAuth, { v -> ud { it.copy(privateRequiresAuth = v) } })
    CText("PRIVATE FOLDER: ${d.privateApps.size} APPS. HIDES APPS INSIDE CRIMSON ONLY — NOT A SYSTEM-LEVEL APP LOCK.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 2)
}
