package com.crimson.launcher.ui.drawer

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.commands.LocalCommandEngine
import com.crimson.launcher.domain.AppCategory
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.ui.components.AppTile
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.ChoiceRow
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.components.PanelHeader
import com.crimson.launcher.ui.components.PanelSurface
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.components.neonPlate
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson

fun filterApps(apps: List<AppEntry>, query: String, category: AppCategory?): List<AppEntry> {
    val q = LocalCommandEngine.normalize(query)
    val inCat = if (category == null) apps else apps.filter { it.category == category }
    if (q.isBlank()) return inCat
    return inCat.mapNotNull { a ->
        val s = maxOf(LocalCommandEngine.matchScore(q, a.label), if (a.packageName.contains(q.replace(" ", ""))) 0.3f else 0f)
        if (s > 0f) a to s else null
    }.sortedWith(compareByDescending<Pair<AppEntry, Float>> { it.second }.thenBy { it.first.label.lowercase() }).map { it.first }
}

@Composable
fun DrawerScreen(
    apps: List<AppEntry>,
    recents: List<AppEntry>,
    settings: LauncherSettings,
    query: String,
    onQuery: (String) -> Unit,
    category: AppCategory?,
    onCategory: (AppCategory?) -> Unit,
    focusSearch: Boolean,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onRunAsCommand: (String) -> Unit,
    onClose: () -> Unit,
) {
    val c = LocalCrimson.current
    val filtered = remember(apps, query, category) { filterApps(apps, query, category) }
    val categories = remember(apps) { AppCategory.entries.filter { cat -> apps.any { it.category == cat } } }
    val grid = rememberLazyGridState()
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(focusSearch) { if (focusSearch) runCatching { focus.requestFocus(); keyboard?.show() } }
    LaunchedEffect(query, category) { grid.scrollToItem(0) }

    PanelSurface {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp)) {
            Box(Modifier.pointerInput(Unit) {
                var drag = 0f
                detectVerticalDragGestures(onDragStart = { drag = 0f }, onDragEnd = { if (drag > 120f) onClose() }) { ch, dy -> ch.consume(); drag += dy }
            }) {
                PanelHeader("APPLICATIONS", "[${apps.size}]", onClose, closeGlyph = "▼")
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .neonPlate(c.accent, c.surface.copy(alpha = 0.9f), remember { ChamferShape(10.dp) }, glow = 0.6f)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CText("⌕", size = 18.sp, color = c.accent)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) CText("SEARCH ${apps.size} APPLICATIONS", size = 13.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.5.sp)
                    BasicTextField(
                        value = query,
                        onValueChange = onQuery,
                        singleLine = true,
                        textStyle = TextStyle(color = c.text, fontSize = 17.sp, fontFamily = CrimsonFonts.rajdhani, fontWeight = FontWeight.SemiBold),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { filtered.firstOrNull()?.let(onLaunch) ?: onRunAsCommand(query) }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
                if (query.isNotEmpty()) {
                    NeonButton("CLR", { onQuery("") }, compact = true)
                }
            }
            Spacer(Modifier.height(10.dp))
            ChoiceRow(listOf<AppCategory?>(null) + categories, category, { it?.title ?: "ALL" }, onCategory)
            Spacer(Modifier.height(8.dp))

            val showRecents = query.isBlank() && category == null && recents.isNotEmpty()
            if (filtered.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CText("NO MATCH", size = 22.sp, color = c.accent, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 4.sp)
                    Spacer(Modifier.height(6.dp))
                    CText("NOTHING INSTALLED MATCHES \"${query.uppercase()}\"", size = 12.sp, color = c.textDim, spacing = 1.sp)
                    Spacer(Modifier.height(18.dp))
                    if (query.isNotBlank()) NeonButton("RUN AS COMMAND", { onRunAsCommand(query) })
                }
            } else {
                LazyVerticalGrid(
                    state = grid,
                    columns = GridCells.Fixed(settings.gridColumns),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (showRecents) {
                        item(key = "recent_label", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                            SectionLabel("RECENT", Modifier.padding(vertical = 6.dp))
                        }
                        items(recents.take(settings.gridColumns), key = { "r_" + it.key }) { app ->
                            AppTile(app, settings.iconStyle, (52 * settings.iconScale).dp, { onLaunch(app) }, { onLongPress(app) }, pinned = app.key in settings.favorites)
                        }
                        item(key = "all_label", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                            SectionLabel("ALL // A–Z", Modifier.padding(vertical = 6.dp))
                        }
                    }
                    items(filtered, key = { it.key }) { app ->
                        AppTile(app, settings.iconStyle, (52 * settings.iconScale).dp, { onLaunch(app) }, { onLongPress(app) }, pinned = app.key in settings.favorites)
                    }
                }
            }
        }
    }
}
