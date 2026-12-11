package com.crimson.launcher.ui.control

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.NotifCategory
import com.crimson.launcher.domain.NotificationSettings
import com.crimson.launcher.notifications.NotifAction
import com.crimson.launcher.notifications.NotifItem
import com.crimson.launcher.ui.components.AppIcon
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.ChoiceRow
import com.crimson.launcher.ui.components.CrimsonTextField
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.components.neonPlate
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson

class NotificationActions(
    val enable: () -> Unit,
    val grantAccess: () -> Unit,
    val open: (NotifItem) -> Unit,
    val dismiss: (NotifItem) -> Unit,
    val clearAll: (List<NotifItem>) -> Unit,
    val action: (NotifAction, String?) -> Unit,
    val setRule: (String, NotifCategory?) -> Unit,
    val settings: () -> Unit,
)

object NotificationDashboardScope {
    @Composable
    fun ColumnScope.Dashboard(items: List<NotifItem>, s: NotificationSettings, granted: Boolean, appsByPackage: Map<String, AppEntry>, style: com.crimson.launcher.domain.IconStyle, a: NotificationActions, initialFilter: NotifCategory? = null) =
        NotificationDashboard(items, s, granted, appsByPackage, style, a, initialFilter)
}

@Composable
fun NotificationPrefsSheet(s: NotificationSettings, update: ((NotificationSettings) -> NotificationSettings) -> Unit, dismiss: () -> Unit) {
    val c = LocalCrimson.current
    com.crimson.launcher.ui.components.BottomSheetFrame(dismiss) {
        SectionLabel("NOTIFICATION DASHBOARD")
        Spacer(Modifier.height(8.dp))
        CText("SHOW CATEGORIES", size = 12.sp, color = c.textDim)
        NotifCategory.entries.forEach { cat ->
            com.crimson.launcher.ui.components.CrimsonSwitch(cat.title, cat in s.visible, { on -> update { it.copy(visible = if (on) it.visible + cat else it.visible - cat) } })
        }
        com.crimson.launcher.ui.components.CrimsonSwitch("SEARCH / FILTER BOX", s.searchEnabled, { v -> update { it.copy(searchEnabled = v) } })
        com.crimson.launcher.ui.components.CrimsonSwitch("DASHBOARD ENABLED", s.dashboard, { v -> update { it.copy(dashboard = v) } })
        CText("RULES ARE LOCAL AND DETERMINISTIC (APP TYPE + KEYWORDS + YOUR PER-APP CHOICES). NO AI READS NOTIFICATIONS.", size = 9.sp, color = c.textDim, maxLines = 2)
    }
}

/** Grouped by category, then by app. Contents come from memory only and are never persisted. */
@Composable
fun ColumnScope.NotificationDashboard(
    items: List<NotifItem>,
    s: NotificationSettings,
    granted: Boolean,
    appsByPackage: Map<String, AppEntry>,
    style: com.crimson.launcher.domain.IconStyle,
    a: NotificationActions,
    initialFilter: NotifCategory? = null,
) {
    val c = LocalCrimson.current
    Spacer(Modifier.height(10.dp))
    SectionLabel("NOTIFICATIONS", trailing = if (s.dashboard && granted) "${items.size}" else null)
    Spacer(Modifier.height(6.dp))
    when {
        com.crimson.launcher.launcher.Edition.lite -> {
            CText(com.crimson.launcher.launcher.Edition.liteNote(com.crimson.launcher.launcher.Edition.Feature.NOTIFICATIONS), size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 3)
            return
        }
        !s.dashboard -> {
            CText("PRIVACY DISCLOSURE", size = 12.sp, color = c.warn, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 1.sp)
            CText("IF YOU TURN THIS ON AND GRANT ANDROID'S 'NOTIFICATION ACCESS', CRIMSON READS THE NOTIFICATIONS ON THIS PHONE (TITLES, TEXT, ACTIONS) TO SHOW THEM HERE, GROUPED AND CATEGORISED. THEY ARE PROCESSED ON THE PHONE ONLY AND KEPT IN MEMORY: NEVER SAVED, LOGGED, BACKED UP, SENT ANYWHERE OR GIVEN TO AI. ONE-TIME CODES AND BANKING TEXT ARE HIDDEN. YOU CAN REVOKE ACCESS AT ANY TIME IN ANDROID SETTINGS.", size = 10.sp, color = c.text, spacing = 0.5.sp, maxLines = 9)
            Spacer(Modifier.height(6.dp))
            NeonButton("AGREE AND ENABLE NOTIFICATION DASHBOARD", a.enable, compact = true)
            return
        }
        !granted -> {
            CText("NEEDS ANDROID 'NOTIFICATION ACCESS' FOR CRIMSON. REVOKE IT ANY TIME IN ANDROID SETTINGS.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 3)
            Spacer(Modifier.height(6.dp))
            NeonButton("GRANT NOTIFICATION ACCESS", a.grantAccess, compact = true)
            return
        }
    }
    var filter by rememberSaveable(initialFilter) { mutableStateOf(initialFilter) }
    var query by rememberSaveable { mutableStateOf("") }
    val visible = items.filter { it.category in s.visible && (filter == null || it.category == filter) &&
        (!s.searchEnabled || query.isBlank() || listOfNotNull(it.title, it.text, appsByPackage[it.packageName]?.label).any { t -> t.contains(query, ignoreCase = true) }) }
    val present = NotifCategory.entries.filter { cat -> items.any { it.category == cat } && cat in s.visible }
    if (present.size > 1) ChoiceRow(listOf<NotifCategory?>(null) + present, filter, { it?.title ?: "ALL" }, { filter = it })
    if (s.searchEnabled) { Spacer(Modifier.height(6.dp)); CrimsonTextField(query, { query = it }, "FILTER NOTIFICATIONS") }
    Spacer(Modifier.height(6.dp))
    val clearable = visible.filter { it.clearable }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (clearable.isNotEmpty()) NeonButton("CLEAR ${clearable.size}", { a.clearAll(clearable) }, compact = true)
        NeonButton("RULES", a.settings, compact = true)
    }
    if (visible.isEmpty()) CText("NOTHING HERE", Modifier.padding(vertical = 12.dp), size = 13.sp, color = c.textDim)
    NotifCategory.entries.forEach { cat ->
        val inCat = visible.filter { it.category == cat }
        if (inCat.isEmpty()) return@forEach
        CText(cat.title, Modifier.padding(top = 10.dp, bottom = 4.dp), size = 11.sp, color = if (cat == NotifCategory.CRITICAL) c.warn else c.accent, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 2.sp)
        inCat.groupBy { it.packageName }.forEach { (pkg, list) -> AppGroup(pkg, list, appsByPackage[pkg], style, a) }
    }
}

@Composable
private fun AppGroup(pkg: String, list: List<NotifItem>, app: AppEntry?, style: com.crimson.launcher.domain.IconStyle, a: NotificationActions) {
    val c = LocalCrimson.current
    var expanded by rememberSaveable(pkg) { mutableStateOf(list.size == 1) }
    var rulesFor by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).neonPlate(c.accent.copy(alpha = 0.35f), c.surface.copy(alpha = 0.9f), remember { ChamferShape(10.dp) }, glow = 0.1f).padding(10.dp)) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (expanded) "Collapse" else "Expand") { expanded = !expanded }, verticalAlignment = Alignment.CenterVertically) {
            if (app != null) AppIcon(app, style, 26.dp)
            Spacer(Modifier.width(8.dp))
            CText((app?.label ?: pkg).uppercase() + if (list.size > 1) " · ${list.size}" else "", Modifier.weight(1f), size = 12.sp, family = CrimsonFonts.orbitron, spacing = 1.sp)
            CText(if (expanded) "−" else "+", size = 16.sp, color = c.accent)
        }
        (if (expanded) list else list.take(1)).forEach { n -> Card(n, a) }
        if (expanded) Row(Modifier.padding(top = 4.dp)) {
            CText("CATEGORY RULE ›", Modifier.clickable(role = Role.Button) { rulesFor = !rulesFor }.padding(4.dp), size = 10.sp, color = c.textDim)
        }
        if (rulesFor) ChoiceRow(listOf<NotifCategory?>(null) + NotifCategory.entries, list.first().category, { it?.title ?: "AUTO" }, { a.setRule(pkg, it); rulesFor = false })
    }
}

@Composable
private fun Card(n: NotifItem, a: NotificationActions) {
    val c = LocalCrimson.current
    var replyFor by remember { mutableStateOf<NotifAction?>(null) }
    var reply by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open") { a.open(n) }, verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                n.title?.let { CText(it, size = 14.sp, weight = FontWeight.Bold, maxLines = 1) }
                n.text?.let { CText(it, size = 12.sp, color = if (n.masked) c.textDim else c.text, maxLines = 4) }
            }
            CText(DateUtils.getRelativeTimeSpanString(n.postTime, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString().uppercase(), size = 9.sp, color = c.textDim)
        }
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            n.actions.forEach { act -> NeonButton(act.title.uppercase().take(14), { if (act.remoteInput != null) replyFor = act else a.action(act, null) }, compact = true) }
            if (n.clearable) NeonButton("DISMISS", { a.dismiss(n) }, compact = true)
        }
        replyFor?.let { act ->
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { CrimsonTextField(reply, { reply = it }, "REPLY") }
                Spacer(Modifier.width(6.dp))
                NeonButton("SEND", { a.action(act, reply); reply = ""; replyFor = null }, active = reply.isNotBlank(), compact = true)
            }
        }
    }
}
