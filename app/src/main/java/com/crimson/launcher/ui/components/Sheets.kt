package com.crimson.launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.Folder
import com.crimson.launcher.domain.ShortcutEntry
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import com.crimson.launcher.domain.BackgroundMode
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.ui.settings.ThemeSwatches
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson

/** Scrim + bottom plate. Tapping the scrim dismisses. */
@Composable
fun BottomSheetFrame(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val c = LocalCrimson.current
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Dismiss", onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .neonPlate(c.accent, c.surface, remember { ChamferShape(18.dp, tl = true, tr = true, br = false, bl = false) }, glow = 1f)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(18.dp),
        ) { content() }
    }
}

class AppMenuState(
    val pinned: Boolean,
    val inDock: Boolean,
    val pinIndex: Int,
    val pinCount: Int,
    val folders: List<Folder>,
    val inFolder: Folder?,
    val alias: String?,
    val iconPack: String?,
)

class AppMenuActions(
    val open: () -> Unit,
    val togglePin: () -> Unit,
    val movePin: (Int) -> Unit,
    val toggleDock: () -> Unit,
    val appInfo: () -> Unit,
    val loadShortcuts: suspend () -> List<ShortcutEntry>,
    val startShortcut: (ShortcutEntry) -> Unit,
    val shortcutsAvailable: Boolean,
    val rename: (String?) -> Unit,
    val hide: () -> Unit,
    val addToFolder: (String?, String) -> Unit,
    val removeFromFolder: () -> Unit,
    val packIcons: () -> List<String>,
    val setPackIcon: (String?) -> Unit,
    val dismiss: () -> Unit,
    val categories: List<Pair<String, String>> = emptyList(),
    val currentCategory: String? = null,
    val categoryOverridden: Boolean = false,
    val assignCategory: (String?) -> Unit = {},
    val isPrivate: Boolean = false,
    val togglePrivate: () -> Unit = {},
)

private enum class MenuPage { MAIN, RENAME, FOLDER, ICON, CATEGORY }

@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue") // assigned unconditionally; lint false positive
@Composable
fun AppActionSheet(app: AppEntry, style: IconStyle, state: AppMenuState, a: AppMenuActions) {
    val c = LocalCrimson.current
    var page by remember(app.key) { mutableStateOf(MenuPage.MAIN) }
    val shortcuts by produceState(emptyList<ShortcutEntry>(), app.key) { value = runCatching { a.loadShortcuts() }.getOrDefault(emptyList()) }
    BottomSheetFrame(a.dismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(app, style, 52.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                CText(app.label.uppercase(), size = 17.sp, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 1.5.sp)
                CText("${app.category.title} · ${app.packageName}", size = 11.sp, color = c.textDim, spacing = 0.3.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        when (page) {
            MenuPage.MAIN -> Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                if (shortcuts.isNotEmpty()) {
                    SectionLabel("SHORTCUTS")
                    shortcuts.forEach { sc -> SheetAction(sc.label.uppercase(), { a.startShortcut(sc) }) }
                    Spacer(Modifier.height(6.dp))
                } else if (!a.shortcutsAvailable) {
                    CText("APP SHORTCUTS APPEAR WHEN CRIMSON IS THE DEFAULT HOME APP.", size = 10.sp, color = c.textDim, spacing = 0.6.sp)
                    Spacer(Modifier.height(6.dp))
                }
                SheetAction("OPEN", a.open)
                SheetAction(if (state.pinned) "UNPIN FROM HOME" else "PIN TO HOME", a.togglePin)
                if (state.pinned && state.pinCount > 1) {
                    Row {
                        if (state.pinIndex > 0) SheetAction("◀ MOVE EARLIER", { a.movePin(-1) }, Modifier.weight(1f))
                        if (state.pinIndex < state.pinCount - 1) SheetAction("MOVE LATER ▶", { a.movePin(1) }, Modifier.weight(1f))
                    }
                }
                SheetAction(if (state.inDock) "REMOVE FROM DOCK" else "ADD TO DOCK", a.toggleDock)
                if (state.inFolder != null) SheetAction("REMOVE FROM FOLDER \"${state.inFolder.name}\"", a.removeFromFolder)
                else SheetAction("ADD TO FOLDER", { page = MenuPage.FOLDER })
                SheetAction("RENAME", { page = MenuPage.RENAME })
                if (a.categories.isNotEmpty()) SheetAction("CATEGORY: " + (a.categories.firstOrNull { it.first == a.currentCategory }?.second ?: "—") + if (a.categoryOverridden) " (YOURS)" else " (AUTO)", { page = MenuPage.CATEGORY })
                SheetAction(if (a.isPrivate) "REMOVE FROM PRIVATE FOLDER" else "MOVE TO PRIVATE FOLDER", a.togglePrivate)
                if (state.iconPack != null) SheetAction("CHANGE ICON (ICON PACK)", { page = MenuPage.ICON })
                SheetAction("HIDE FROM DRAWER", a.hide)
                SheetAction("APP INFO", a.appInfo)
            }
            MenuPage.CATEGORY -> Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                SheetAction("AUTOMATIC (CRIMSON CLASSIFIER)", { a.assignCategory(null) })
                a.categories.forEach { (id, title) -> SheetAction((if (id == a.currentCategory) "■ " else "□ ") + title, { a.assignCategory(id) }) }
                NeonButton("BACK", { page = MenuPage.MAIN }, compact = true)
            }
            MenuPage.RENAME -> {
                var text by remember { mutableStateOf(state.alias ?: app.label) }
                CrimsonTextField(text, { text = it }, "NEW LABEL")
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeonButton("SAVE", { a.rename(text.trim().ifBlank { null }); page = MenuPage.MAIN }, active = true, compact = true)
                    NeonButton("RESET", { a.rename(null); page = MenuPage.MAIN }, compact = true)
                    NeonButton("BACK", { page = MenuPage.MAIN }, compact = true)
                }
            }
            MenuPage.FOLDER -> {
                state.folders.forEach { f -> SheetAction("› ${f.name.uppercase()}  (${f.apps.size})", { a.addToFolder(f.id, f.name) }) }
                var name by remember { mutableStateOf("") }
                Spacer(Modifier.height(6.dp))
                CrimsonTextField(name, { name = it }, "NEW FOLDER NAME")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeonButton("CREATE", { a.addToFolder(null, name.trim().ifBlank { "FOLDER" }.uppercase()) }, active = true, compact = true)
                    NeonButton("BACK", { page = MenuPage.MAIN }, compact = true)
                }
            }
            MenuPage.ICON -> {
                var q by remember { mutableStateOf(app.label.lowercase().take(5)) }
                val names = remember { a.packIcons() }
                val shown = remember(q, names) { names.filter { it.contains(q.lowercase().replace(" ", "_")) }.take(40) }
                CrimsonTextField(q, { q = it }, "SEARCH PACK ICONS (${names.size})")
                Spacer(Modifier.height(8.dp))
                Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                    shown.forEach { n -> SheetAction(n, { a.setPackIcon(n) }) }
                    if (shown.isEmpty()) CText("NO MATCHING ICONS", size = 12.sp, color = c.textDim)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeonButton("USE PACK DEFAULT", { a.setPackIcon(null) }, compact = true)
                    NeonButton("BACK", { page = MenuPage.MAIN }, compact = true)
                }
            }
        }
    }
}

@Composable
fun CrimsonTextField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, onDone: (() -> Unit)? = null) {
    val c = LocalCrimson.current
    Box(
        modifier.fillMaxWidth().height(46.dp).neonPlate(c.accent, c.background, remember { ChamferShape(8.dp) }, glow = 0.4f).padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) CText(placeholder, size = 13.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.sp)
        BasicTextField(
            value = value, onValueChange = onChange, singleLine = true,
            textStyle = TextStyle(color = c.text, fontSize = 16.sp, fontFamily = CrimsonFonts.rajdhani, fontWeight = FontWeight.SemiBold),
            cursorBrush = SolidColor(c.accent), modifier = Modifier.fillMaxWidth(),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = if (onDone != null) androidx.compose.ui.text.input.ImeAction.Done else androidx.compose.ui.text.input.ImeAction.Default),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone?.invoke() }),
        )
    }
}

/** Expanded folder: grid of its apps, rename and dissolve. */
@Composable
fun FolderSheet(
    folder: Folder,
    apps: List<AppEntry>,
    style: IconStyle,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onRename: (String) -> Unit,
    onDissolve: () -> Unit,
    onDismiss: () -> Unit,
) {
    var renaming by remember { mutableStateOf(false) }
    var name by remember(folder.id) { mutableStateOf(folder.name) }
    BottomSheetFrame(onDismiss) {
        if (renaming) {
            CrimsonTextField(name, { name = it }, "FOLDER NAME")
            Spacer(Modifier.height(10.dp))
            NeonButton("SAVE", { onRename(name.trim().ifBlank { folder.name }.uppercase()); renaming = false }, active = true, compact = true)
        } else {
            SectionLabel(folder.name.uppercase(), trailing = "%02d".format(apps.size))
        }
        Spacer(Modifier.height(10.dp))
        apps.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { app -> AppTile(app, style, 52.dp, { onLaunch(app) }, { onLongPress(app) }, Modifier.weight(1f)) }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonButton("RENAME", { renaming = true }, compact = true)
            NeonButton("UNGROUP", onDissolve, compact = true)
        }
    }
}

@Composable
private fun SheetAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalCrimson.current
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CText("›", size = 16.sp, color = c.accent)
        Spacer(Modifier.width(10.dp))
        CText(label, size = 15.sp, color = c.text, family = CrimsonFonts.orbitron, weight = FontWeight.SemiBold, spacing = 1.5.sp)
    }
}

@Composable
fun CustomizeSheet(
    settings: LauncherSettings,
    update: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onAllSettings: () -> Unit,
    onDismiss: () -> Unit,
    onCustomize: () -> Unit = {},
) {
    BottomSheetFrame(onDismiss) {
        SectionLabel("CUSTOMIZE")
        Spacer(Modifier.height(12.dp))
        NeonButton("OPEN CUSTOMISE DASHBOARD (PREVIEW · APPLY · RESET)", onCustomize, Modifier.fillMaxWidth(), active = true, compact = true)
        Spacer(Modifier.height(12.dp))
        ThemeSwatches(settings.theme, settings.customHue) { t -> update { it.copy(theme = t) } }
        Spacer(Modifier.height(14.dp))
        ChoiceRow(BackgroundMode.entries, settings.background, { it.title }, { b -> update { it.copy(background = b) } })
        Spacer(Modifier.height(10.dp))
        ChoiceRow(IconStyle.entries, settings.iconStyle, { it.title }, { s -> update { it.copy(iconStyle = s) } })
        Spacer(Modifier.height(16.dp))
        NeonButton("ALL SETTINGS", onAllSettings, Modifier.fillMaxWidth())
    }
}

/** Explicit confirmation for calls, messages and mode changes requested by commands or voice. */
@Composable
fun ConfirmSheet(title: String, detail: String, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val c = LocalCrimson.current
    BottomSheetFrame(onCancel) {
        SectionLabel("CONFIRM")
        Spacer(Modifier.height(10.dp))
        CText(title, size = 20.sp, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 1.sp, maxLines = 2)
        Spacer(Modifier.height(4.dp))
        CText(detail, size = 13.sp, color = c.textDim, maxLines = 3)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NeonButton("CONFIRM", onConfirm, active = true)
            NeonButton("CANCEL", onCancel)
        }
    }
}
