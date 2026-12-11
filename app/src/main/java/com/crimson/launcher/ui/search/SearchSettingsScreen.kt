package com.crimson.launcher.ui.search

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.SearchSettings
import com.crimson.launcher.search.SearchPermissions
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.CrimsonSwitch
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.components.PanelHeader
import com.crimson.launcher.ui.components.PanelSurface
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.components.neonPlate
import com.crimson.launcher.ui.theme.LocalCrimson

class SearchSettingsActions(
    val update: ((LauncherSettings) -> LauncherSettings) -> Unit,
    val indexNow: () -> Unit,
    val clearIndex: () -> Unit,
    val clearHistory: () -> Unit,
    val forgetTree: (String) -> Unit,
    val shortcutsHost: Boolean,
)

@Composable
fun SearchSettingsScreen(settings: LauncherSettings, indexStatus: String, docCount: Int, a: SearchSettingsActions, onClose: () -> Unit) {
    val c = LocalCrimson.current
    val ctx = LocalContext.current
    val s = settings.search
    var refresh by remember { mutableIntStateOf(0) }
    fun us(t: (SearchSettings) -> SearchSettings) = a.update { it.copy(search = t(it.search)) }

    // Progressive permissions: requested only when the user switches a source on.
    val contactsPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> us { it.copy(contacts = ok) }; refresh++ }
    val calendarPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> us { it.copy(calendar = ok) }; refresh++ }
    val mediaPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> us { it.copy(media = r.values.any { v -> v }) }; refresh++ }
    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            us { it.copy(documents = true, documentTrees = (it.documentTrees + uri.toString()).distinct()) }
        }
    }

    PanelSurface(alpha = 0.98f) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            PanelHeader("SEARCH SOURCES", "SRC//", onClose)
            CText("EVERYTHING IS SEARCHED ON THIS PHONE. NOTHING IS UPLOADED. ORDINARY SEARCH NEVER USES AI.", size = 11.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 2)
            Spacer(Modifier.height(8.dp))
            Block("BUILT-IN") {
                CrimsonSwitch("APPS", s.apps, { v -> us { it.copy(apps = v) } })
                CrimsonSwitch("COMMANDS", s.commands, { v -> us { it.copy(commands = v) } })
                CrimsonSwitch("ANDROID SETTINGS PAGES", s.settings, { v -> us { it.copy(settings = v) } })
                CrimsonSwitch("APP SHORTCUTS (INCL. WHATSAPP CHATS)", s.shortcuts, { v -> us { it.copy(shortcuts = v) } })
                if (!a.shortcutsHost) Note("APP SHORTCUTS NEED CRIMSON TO BE THE DEFAULT HOME APP.")
            }
            if (com.crimson.launcher.launcher.Edition.lite) Block("CRIMSON AI LITE") { Note("CONTACT, GALLERY AND CALENDAR SEARCH NEED PERMISSIONS THAT LITE LEAVES OUT ON PURPOSE. INSTALL CRIMSON AI FULL FOR THEM.") }
            if (!com.crimson.launcher.launcher.Edition.lite) Block("CONTACTS") {
                CrimsonSwitch("SEARCH CONTACTS", s.contacts && SearchPermissions.contacts(ctx), { v -> if (v && !SearchPermissions.contacts(ctx)) contactsPerm.launch(Manifest.permission.READ_CONTACTS) else us { it.copy(contacts = v) } })
                Note("NAMES AND NUMBERS ARE QUERIED LIVE FROM ANDROID; NOTHING IS COPIED. WHATSAPP ACTIONS OPEN A CHAT BY PHONE NUMBER — CRIMSON CANNOT READ WHATSAPP MESSAGES.")
            }
            if (!com.crimson.launcher.launcher.Edition.lite) Block("PHOTOS & VIDEOS") {
                CrimsonSwitch("SEARCH GALLERY", s.media && SearchPermissions.media(ctx), { v -> if (v && !SearchPermissions.media(ctx)) mediaPerm.launch(SearchPermissions.mediaPermissions()) else us { it.copy(media = v) } })
                Note("MATCHES FILE NAMES, ALBUMS AND FOLDERS (E.G. \"GOA\"). FACE RECOGNITION AND PHOTO CONTENT SEARCH ARE NOT AVAILABLE IN THIS BUILD.")
            }
            if (!com.crimson.launcher.launcher.Edition.lite) Block("CALENDAR") {
                CrimsonSwitch("SEARCH EVENTS", s.calendar && SearchPermissions.calendar(ctx), { v -> if (v && !SearchPermissions.calendar(ctx)) calendarPerm.launch(Manifest.permission.READ_CALENDAR) else us { it.copy(calendar = v) } })
            }
            Block("DOCUMENTS") {
                CrimsonSwitch("SEARCH DOCUMENTS", s.documents, { v -> if (v && s.documentTrees.isEmpty()) treePicker.launch(null) else us { it.copy(documents = v) } })
                Note("ANDROID ONLY LETS LAUNCHERS READ FOLDERS YOU PICK. FILE NAMES ARE INDEXED LOCALLY; FILE CONTENTS ARE NOT READ.")
                s.documentTrees.forEach { t ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        CText(Uri.decode(t).substringAfterLast(':').ifBlank { t }.uppercase(), Modifier.weight(1f), size = 12.sp)
                        NeonButton("REMOVE", { a.forgetTree(t); us { it.copy(documentTrees = it.documentTrees - t) } }, compact = true)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row { NeonButton("+ ADD FOLDER", { treePicker.launch(null) }, compact = true); Spacer(Modifier.padding(4.dp)); NeonButton("INDEX NOW", a.indexNow, compact = true) }
                CrimsonSwitch("AUTO RE-INDEX ONLY WHILE CHARGING", s.indexOnlyWhileCharging, { v -> us { it.copy(indexOnlyWhileCharging = v) } })
                Note("INDEX: $docCount FILES · $indexStatus")
            }
            Block("HISTORY & PRIVACY") {
                CrimsonSwitch("REMEMBER RECENT SEARCHES", s.history, { v -> us { it.copy(history = v) } })
                Row { NeonButton("CLEAR HISTORY", a.clearHistory, compact = true); Spacer(Modifier.padding(4.dp)); NeonButton("DELETE INDEXED DATA", a.clearIndex, compact = true) }
                Note("NOTIFICATION CONTENT IS NOT SEARCHABLE: CRIMSON ONLY COUNTS NOTIFICATIONS FOR ICON DOTS.")
            }
            Spacer(Modifier.height(30.dp))
            if (refresh < 0) Spacer(Modifier.height(0.dp))
        }
    }
}

@Composable
private fun Block(title: String, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalCrimson.current
    Column(
        Modifier.padding(vertical = 6.dp).fillMaxWidth()
            .neonPlate(c.accent.copy(alpha = 0.4f), c.surface.copy(alpha = 0.8f), remember { ChamferShape(12.dp) }, glow = 0.2f).padding(14.dp),
    ) { SectionLabel(title); Spacer(Modifier.height(8.dp)); content() }
}

@Composable
private fun Note(t: String) {
    val c = LocalCrimson.current
    CText(t, Modifier.padding(vertical = 4.dp), size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 4)
}
