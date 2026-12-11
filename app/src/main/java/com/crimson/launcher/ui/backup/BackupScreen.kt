package com.crimson.launcher.ui.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.ConfigCodec
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.CrimsonSwitch
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.components.PanelHeader
import com.crimson.launcher.ui.components.PanelSurface
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.theme.LocalCrimson
import java.time.LocalDate

@Composable
fun BackupScreen(settings: LauncherSettings, restore: (LauncherSettings) -> Unit, toast: (String) -> Unit, onClose: () -> Unit) {
    val c = LocalCrimson.current
    val ctx = LocalContext.current
    var includePersonal by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<LauncherSettings?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(ConfigCodec.exportBackup(settings, includePersonal).toByteArray()) }
            toast("BACKUP SAVED")
        }.onFailure { toast("BACKUP FAILED") }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull().orEmpty()
            when (val r = ConfigCodec.import(text, settings)) {
                is ConfigCodec.ImportResult.Backup -> pending = r.settings
                is ConfigCodec.ImportResult.Theme -> toast("THAT IS A THEME FILE · USE THEME STUDIO")
                is ConfigCodec.ImportResult.Invalid -> toast(r.reason)
            }
        }
    }
    PanelSurface(alpha = 0.98f) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            PanelHeader("BACKUP & RESTORE", "BAK//", onClose)
            CText("VERSIONED JSON (SCHEMA 2): HOME LAYOUT, FOLDERS, DOCK, THEME, ICONS, GESTURES, SEARCH SOURCES, PROFILES, POWER AND GLYPH SETTINGS. FILES NEWER THAN THIS APP ARE REJECTED.", size = 11.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 4)
            Spacer(Modifier.height(10.dp))
            SectionLabel("BACKUP")
            CrimsonSwitch("INCLUDE RECENT APPS & USAGE COUNTS", includePersonal, { includePersonal = it })
            CText("NEVER INCLUDED: CONTACTS, MESSAGES, NOTIFICATIONS, SEARCH HISTORY, INDEXED FILES, CREDENTIALS. NATIVE WIDGETS CAN'T BE RESTORED (ANDROID TIES THEM TO THIS INSTALL); CRIMSON WIDGETS ARE.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 4)
            Spacer(Modifier.height(8.dp))
            NeonButton("SAVE BACKUP FILE", { exporter.launch("crimson-backup-${LocalDate.now()}.json") }, compact = true)
            Spacer(Modifier.height(16.dp))
            SectionLabel("RESTORE")
            Spacer(Modifier.height(8.dp))
            NeonButton("OPEN BACKUP FILE", { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }, compact = true)
            pending?.let { p ->
                Spacer(Modifier.height(12.dp))
                CText("READY TO RESTORE: ${p.favorites.size} PINNED · ${p.folders.size} FOLDERS · ${p.dock?.size ?: 0} DOCK · STYLE ${p.visualStyle.title} · POWER ${p.power.mode.title}", size = 12.sp, color = c.accent, spacing = 0.6.sp, maxLines = 3)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeonButton("RESTORE NOW", { restore(p); pending = null; toast("RESTORED") }, active = true, compact = true)
                    NeonButton("CANCEL", { pending = null }, compact = true)
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}
