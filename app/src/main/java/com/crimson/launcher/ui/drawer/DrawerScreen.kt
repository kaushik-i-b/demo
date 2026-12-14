package com.crimson.launcher.ui.drawer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.commands.LocalCommandEngine
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.DrawerBackground
import com.crimson.launcher.domain.DrawerLayout
import com.crimson.launcher.domain.DrawerModel
import com.crimson.launcher.domain.DrawerSection
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.ui.components.AppIcon
import com.crimson.launcher.ui.components.AppTile
import com.crimson.launcher.ui.components.BottomSheetFrame
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.ChoiceRow
import com.crimson.launcher.ui.components.CrimsonTextField
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.components.PanelHeader
import com.crimson.launcher.ui.components.PanelSurface
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.components.neonPlate
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

fun filterApps(apps: List<AppEntry>, query: String, categoryId: String?, settings: LauncherSettings): List<AppEntry> {
    val q = LocalCommandEngine.normalize(query)
    val inCat = if (categoryId == null) apps else apps.filter { DrawerModel.categoryOf(it, settings.drawer) == categoryId }
    if (q.isBlank()) return inCat
    return inCat.mapNotNull { a ->
        val s = maxOf(com.crimson.launcher.search.Ranking.score(q, a.label), if (a.packageName.contains(q.replace(" ", ""))) 0.3f else 0f)
        if (s > 0f) a to s else null
    }.sortedWith(compareByDescending<Pair<AppEntry, Float>> { it.second }.thenBy { it.first.label.lowercase() }).map { it.first }
}

class DrawerActions(
    val launch: (AppEntry) -> Unit,
    val longPress: (AppEntry) -> Unit,
    val runAsCommand: (String) -> Unit,
    val searchEverything: (String) -> Unit,
    val close: () -> Unit,
    val setLayout: (DrawerLayout) -> Unit,
    val assign: (appKey: String, categoryId: String?) -> Unit,
    val rename: (id: String, name: String) -> Unit,
    val create: (name: String) -> Unit,
    val delete: (id: String) -> Unit,
    val move: (id: String, delta: Int) -> Unit,
    val restoreBuiltIns: () -> Unit,
    val unlockPrivate: () -> Unit,
    val lockPrivate: () -> Unit,
    val showHidden: (AppEntry) -> Unit = {},
    val showAllProfileHidden: () -> Unit = {},
)

class DrawerData(
    val apps: List<AppEntry>,
    val recents: List<AppEntry>,
    val frequent: List<AppEntry>,
    val newlyInstalled: List<AppEntry>,
    val privateApps: List<AppEntry>,
    val privateUnlocked: Boolean,
    /** Installed apps not shown and why (private-folder apps are never named here). */
    val visibility: com.crimson.launcher.domain.Visibility.Report? = null,
)

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun DrawerScreen(
    data: DrawerData,
    settings: LauncherSettings,
    query: String,
    onQuery: (String) -> Unit,
    categoryId: String?,
    onCategory: (String?) -> Unit,
    focusSearch: Boolean,
    a: DrawerActions,
    /** Live preview inside the customisation screens: no insets, no keyboard, no input. */
    preview: Boolean = false,
) {
    val c = LocalCrimson.current
    val d0 = settings.drawer
    // Drawer-specific look derived from the drawer settings (independent of the home screen).
    val compact = d0.layout == DrawerLayout.COMPACT
    val cols = ((d0.columns.takeIf { it > 0 } ?: settings.gridColumns) + if (compact) 2 else 0).coerceIn(3, 8)
    val showLabels = d0.showLabels && !compact
    @Suppress("NAME_SHADOWING")
    val settings = settings.copy(gridColumns = cols, icons = settings.icons.copy(showLabels = showLabels, rowSpacingDp = if (compact) 2 else settings.icons.rowSpacingDp))
    val d = settings.drawer
    val hasWork = data.apps.any { it.isWork }
    var workTab by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val profileApps = remember(data.apps, workTab, hasWork, d.separateWork) {
        if (hasWork && d.separateWork) data.apps.filter { it.isWork == workTab } else data.apps
    }
    val sections = remember(profileApps, d) { DrawerModel.sections(profileApps, d, includeEmptyCustom = true) }
    val filtered = remember(profileApps, query, categoryId, d) { filterApps(profileApps, query, categoryId, settings) }
    val iconSize = ((if (compact) 40f else 52f) * settings.iconScale * d.iconScale).dp
    val photoId = (d.photo ?: settings.photos.homePhoto)?.takeIf { d.background == DrawerBackground.PHOTO && com.crimson.launcher.photos.LocalPhotoUi.current?.store?.exists(it) == true }
    val bg = when {
        photoId != null -> Color.Black
        d.background == DrawerBackground.AMOLED -> Color.Black
        d.background == DrawerBackground.TRANSLUCENT -> c.background.copy(alpha = d.backgroundAlpha * 0.72f)
        else -> c.background.copy(alpha = d.backgroundAlpha)
    }
    val closeOnPull = remember(d.swipeDownToClose) { pullToClose(d.swipeDownToClose, a.close) }
    // Drag-and-drop between categories: header bounds in window coordinates (visible headers only).
    val headerBounds = remember { mutableStateMapOf<String, Rect>() }
    var dragApp by remember { mutableStateOf<AppEntry?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }

    PanelSurface(color = bg) {
        if (photoId != null) com.crimson.launcher.photos.PhotoBackground(photoId, settings.photos.homeTransform, d.photoDim,
            blur = settings.photos.blur, analysis = null, darkText = !settings.look.dark)
        Column(
            Modifier.fillMaxSize()
                .semantics { testTagsAsResourceId = true; contentDescription = "Drawer layout ${d.layout.name}" }
                .then(if (preview) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing))
                .padding(horizontal = 14.dp),
        ) {
            val oneHanded = d.oneHanded
            if (oneHanded) Spacer(Modifier.height(4.dp))
            Header(data.apps.size, d.layout, editing, { editing = it }, a)
            if (!oneHanded) SearchBox(query, onQuery, !preview && (focusSearch || d.autoKeyboard || d.layout == DrawerLayout.SEARCH_FIRST), filtered, a)
            if (!preview && query.isBlank()) HiddenBanner(data.visibility, a)
            if (hasWork && d.separateWork) {
                Spacer(Modifier.height(8.dp))
                ChoiceRow(listOf(false, true), workTab, { if (it) "WORK" else "PERSONAL" }, { workTab = it })
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    query.isNotBlank() || categoryId != null -> ResultsGrid(filtered, query, categoryId, settings, iconSize, closeOnPull, a, onCategory,
                        hiddenMatches = if (query.isBlank()) emptyList() else data.visibility?.let { v ->
                            val pool = v.hidden[com.crimson.launcher.domain.Visibility.Reason.PROFILE].orEmpty() + v.hidden[com.crimson.launcher.domain.Visibility.Reason.HIDDEN_BY_YOU].orEmpty()
                            filterApps(pool, query, null, settings).take(4)
                        }.orEmpty(), visibility = data.visibility)
                    d.layout == DrawerLayout.CATEGORIES -> CategoriesLayout(
                        sections, data, settings, iconSize, editing, closeOnPull, a, headerBounds,
                        onDrag = { app, pos -> dragApp = app; dragPos = pos },
                        onDrop = { app, pos ->
                            val target = headerBounds.entries.firstOrNull { (_, r) -> pos.y in (r.top - 30f)..(r.bottom + 30f) }?.key
                            if (target != null && target != DrawerModel.categoryOf(app, d)) a.assign(app.key, target)
                            dragApp = null
                        },
                    )
                    d.layout == DrawerLayout.LIST -> ListLayout(profileApps, settings, closeOnPull, a)
                    d.layout == DrawerLayout.SEARCH_FIRST -> SearchFirstLayout(sections, data, settings, iconSize, a, onCategory)
                    d.layout == DrawerLayout.FOLDERS -> FoldersLayout(sections, data, settings, iconSize, closeOnPull, a)
                    else -> GridLayout(profileApps, data, settings, iconSize, closeOnPull, a, reverse = oneHanded, compact = compact)
                }
            }
            if (oneHanded) { Spacer(Modifier.height(6.dp)); SearchBox(query, onQuery, !preview && focusSearch, filtered, a) }
        }
        // Drag ghost + drop handling.
        dragApp?.let { app ->
            val density = LocalDensity.current
            Box(Modifier.offset { IntOffset(dragPos.x.roundToInt() - with(density) { 26.dp.roundToPx() }, dragPos.y.roundToInt() - with(density) { 60.dp.roundToPx() }) }) {
                AppIcon(app, settings.iconStyle, 52.dp)
            }
            val target = headerBounds.entries.firstOrNull { (_, r) -> dragPos.y in (r.top - 30f)..(r.bottom + 30f) }?.key
            if (target != null) Box(Modifier.align(Alignment.TopCenter).padding(top = 90.dp).neonPlate(c.accent, c.surface, remember { ChamferShape(8.dp) }, glow = 1f).padding(10.dp)) {
                CText("DROP INTO ${DrawerModel.title(target, d)}", size = 13.sp, family = CrimsonFonts.orbitron, weight = FontWeight.Bold)
            }
        }
    }
}

private fun pullToClose(enabled: Boolean, close: () -> Unit) = object : NestedScrollConnection {
    var acc = 0f
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (!enabled) return Offset.Zero
        if (source == NestedScrollSource.UserInput && available.y > 0f) {
            acc += available.y
            if (acc > 260f) { acc = 0f; close() }
        } else if (consumed.y != 0f) acc = 0f
        return Offset.Zero
    }
}

@Composable
private fun HiddenBanner(v: com.crimson.launcher.domain.Visibility.Report?, a: DrawerActions) {
    val c = LocalCrimson.current
    v ?: return
    val byProfile = v.hidden[com.crimson.launcher.domain.Visibility.Reason.PROFILE].orEmpty()
    val byYou = v.hidden[com.crimson.launcher.domain.Visibility.Reason.HIDDEN_BY_YOU].orEmpty()
    if (byProfile.isEmpty() && byYou.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).testTag("drawer_hidden_banner")
            .neonPlate(c.warn.copy(alpha = 0.7f), c.surface.copy(alpha = 0.9f), remember { ChamferShape(8.dp) }, glow = 0.2f).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            if (byProfile.isNotEmpty()) CText("${byProfile.size} APPS HIDDEN BY PROFILE ${v.profile?.title ?: ""}: " + v.profileCategories.joinToString(", ") { it.title },
                size = 10.sp, color = c.warn, spacing = 0.5.sp, maxLines = 2)
            if (byYou.isNotEmpty()) CText("${byYou.size} HIDDEN BY YOU · CFG › ICONS TO RESTORE", size = 10.sp, color = c.textDim, spacing = 0.5.sp)
        }
        if (byProfile.isNotEmpty()) NeonButton("SHOW ALL", a.showAllProfileHidden, compact = true)
    }
}

@Composable
private fun Header(count: Int, layout: DrawerLayout, editing: Boolean, setEditing: (Boolean) -> Unit, a: DrawerActions) {
    val c = LocalCrimson.current
    var picker by remember { mutableStateOf(false) }
    Box(Modifier.pointerInput(Unit) {
        var drag = 0f
        detectVerticalDragGestures(onDragStart = { drag = 0f }, onDragEnd = { if (drag > 120f) a.close() }) { ch, dy -> ch.consume(); drag += dy }
    }) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            CText("[$count]", size = 12.sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black)
            Spacer(Modifier.width(10.dp))
            CText("APPS", Modifier.weight(1f), size = 16.sp, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 3.sp)
            if (layout == DrawerLayout.CATEGORIES) NeonButton(if (editing) "DONE" else "EDIT", { setEditing(!editing) }, active = editing, compact = true)
            Spacer(Modifier.width(6.dp))
            NeonButton(layout.title, { picker = true }, compact = true)
            Box(Modifier.clickable(role = Role.Button, onClickLabel = "Close", onClick = a.close).padding(10.dp)) { CText("▼", size = 16.sp, color = c.accent) }
        }
    }
    if (picker) BottomSheetFrame({ picker = false }) {
        SectionLabel("DRAWER LAYOUT")
        Spacer(Modifier.height(10.dp))
        DrawerLayout.visible.forEach { l ->
            Row(Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { a.setLayout(l); picker = false }.padding(vertical = 12.dp)) {
                CText((if (l == layout) "■ " else "□ ") + l.title, size = 15.sp, color = if (l == layout) c.accent else c.text, family = CrimsonFonts.orbitron, spacing = 1.sp)
            }
        }
    }
}

@Composable
private fun SearchBox(query: String, onQuery: (String) -> Unit, focus: Boolean, filtered: List<AppEntry>, a: DrawerActions) {
    val c = LocalCrimson.current
    val fr = remember { FocusRequester() }
    val kb = LocalSoftwareKeyboardController.current
    LaunchedEffect(focus) { if (focus) runCatching { fr.requestFocus(); kb?.show() } }
    Row(
        Modifier.fillMaxWidth().height(48.dp).neonPlate(c.accent, c.surface.copy(alpha = 0.9f), remember { ChamferShape(10.dp) }, glow = 0.6f).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CText("⌕", size = 18.sp, color = c.accent)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) CText("SEARCH APPS", size = 13.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.5.sp)
            BasicTextField(
                value = query, onValueChange = onQuery, singleLine = true,
                textStyle = TextStyle(color = c.text, fontSize = 17.sp, fontFamily = CrimsonFonts.rajdhani, fontWeight = FontWeight.SemiBold),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { filtered.firstOrNull()?.let(a.launch) ?: a.runAsCommand(query) }),
                modifier = Modifier.fillMaxWidth().focusRequester(fr),
            )
        }
        if (query.isNotEmpty()) CText("✕", Modifier.clickable(role = Role.Button, onClickLabel = "Clear") { onQuery("") }.padding(8.dp), size = 14.sp, color = c.textDim)
    }
}

// ------------------------------------------------------------------ layouts

private fun LazyGridScope.label(key: String, title: String, trailing: String? = null) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { SectionLabel(title, Modifier.testTag("drawer_section").padding(top = 10.dp, bottom = 4.dp), trailing = trailing) }
}

private fun LazyGridScope.appItems(apps: List<AppEntry>, prefix: String, settings: LauncherSettings, size: androidx.compose.ui.unit.Dp, a: DrawerActions) {
    items(apps, key = { prefix + it.key }) { app ->
        AppTile(app, settings.iconStyle, size, { a.launch(app) }, { a.longPress(app) }, Modifier.testTag("drawer_app"), showLabel = settings.icons.showLabels, pinned = app.key in settings.favorites)
    }
}

private fun LazyGridScope.extras(data: DrawerData, settings: LauncherSettings, size: androidx.compose.ui.unit.Dp, a: DrawerActions) {
    val cols = settings.gridColumns
    if (settings.drawer.showFrequent && data.frequent.isNotEmpty()) { label("lbl_freq", "FREQUENT"); appItems(data.frequent.take(cols), "f_", settings, size, a) }
    if (settings.drawer.showRecentInstalls && data.newlyInstalled.isNotEmpty()) { label("lbl_new", "RECENTLY INSTALLED"); appItems(data.newlyInstalled.take(cols), "n_", settings, size, a) }
}

private fun LazyGridScope.privateSection(data: DrawerData, settings: LauncherSettings, size: androidx.compose.ui.unit.Dp, a: DrawerActions) {
    if (settings.drawer.privateApps.isEmpty()) return
    item(key = "private_hdr", span = { GridItemSpan(maxLineSpan) }) { PrivateHeader(data, settings.drawer.privateApps.size, a) }
    if (data.privateUnlocked) appItems(data.privateApps, "p_", settings, size, a)
}

@Composable
private fun PrivateHeader(data: DrawerData, count: Int, a: DrawerActions) {
    val c = LocalCrimson.current
    Column(Modifier.padding(top = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CText("PRIVATE · $count", Modifier.weight(1f), size = 13.sp, color = c.accent, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 2.sp)
            if (data.privateUnlocked) NeonButton("LOCK", a.lockPrivate, compact = true) else NeonButton("UNLOCK", a.unlockPrivate, active = true, compact = true)
        }
        CText("HIDES APPS INSIDE CRIMSON ONLY — NOT A SYSTEM APP LOCK. THE APPS STILL APPEAR IN ANDROID SETTINGS.", size = 9.sp, color = c.textDim, spacing = 0.5.sp, maxLines = 2)
    }
}

@Composable
private fun GridLayout(apps: List<AppEntry>, data: DrawerData, settings: LauncherSettings, size: androidx.compose.ui.unit.Dp, pull: NestedScrollConnection, a: DrawerActions, reverse: Boolean, compact: Boolean = false) {
    val grid = rememberLazyGridState()
    val ordered = if (reverse) apps.reversed() else apps
    val letterIndex = remember(apps, data, settings.drawer) {
        // Offset of the "ALL" block = extras rows; recomputed with the item list below.
        val base = (if (settings.drawer.showFrequent && data.frequent.isNotEmpty()) 1 + data.frequent.take(settings.gridColumns).size else 0) +
            (if (settings.drawer.showRecentInstalls && data.newlyInstalled.isNotEmpty()) 1 + data.newlyInstalled.take(settings.gridColumns).size else 0) + 1
        apps.withIndex().groupBy { DrawerModel.letterOf(it.value.label) }.mapValues { base + it.value.first().index }
    }
    Row(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = grid, columns = GridCells.Fixed(settings.gridColumns), reverseLayout = reverse,
            modifier = Modifier.weight(1f).fillMaxHeight().nestedScroll(pull),
            contentPadding = PaddingValues(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!reverse) extras(data, settings, size, a)
            label("lbl_all", (if (compact) "COMPACT · ${settings.gridColumns} COLUMNS" else "ALL // A–Z") + if (reverse) " · ONE-HANDED" else "")
            appItems(ordered, "a_", settings, size, a)
            privateSection(data, settings, size, a)
        }
        if (settings.drawer.fastScroll && !reverse) FastScrollRail(letterIndex.keys.sorted(), grid) { ch -> letterIndex[ch] }
    }
}

@Composable
private fun CategoriesLayout(
    sections: List<DrawerSection>, data: DrawerData, settings: LauncherSettings, size: androidx.compose.ui.unit.Dp, editing: Boolean,
    pull: NestedScrollConnection, a: DrawerActions, headerBounds: MutableMap<String, Rect>,
    onDrag: (AppEntry?, Offset) -> Unit, onDrop: (AppEntry, Offset) -> Unit,
) {
    var renaming by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    // Edit tools sit outside the grid so entering edit mode never scrolls them out of view.
    Column(Modifier.fillMaxSize()) {
    if (editing) Column(Modifier.padding(vertical = 6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonButton("+ NEW CATEGORY", { creating = true }, compact = true)
            NeonButton("RESTORE BUILT-INS", a.restoreBuiltIns, compact = true)
        }
        Spacer(Modifier.height(6.dp))
        CText("LONG-PRESS AND DRAG AN APP ONTO A CATEGORY HEADER TO MOVE IT", size = 10.sp, color = LocalCrimson.current.textDim, spacing = 0.6.sp, maxLines = 2)
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(settings.gridColumns), modifier = Modifier.weight(1f).fillMaxWidth().nestedScroll(pull),
        contentPadding = PaddingValues(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (!editing) extras(data, settings, size, a)
        sections.forEachIndexed { i, sec ->
            item(key = "h_" + sec.id, span = { GridItemSpan(maxLineSpan) }) {
                // Forget a header's position when it scrolls away, so a drop can never land on a stale target.
                androidx.compose.runtime.DisposableEffect(sec.id) { onDispose { headerBounds.remove(sec.id) } }
                CategoryHeader(sec, editing, first = i == 0, last = i == sections.lastIndex, a, { renaming = sec.id },
                    Modifier.onGloballyPositioned { headerBounds[sec.id] = it.boundsInWindow() })
            }
            items(sec.apps, key = { sec.id + "_" + it.key }) { app ->
                var origin by remember { mutableStateOf(Offset.Zero) }
                val dragMod = if (editing) Modifier
                    .onGloballyPositioned { origin = it.boundsInWindow().topLeft }
                    .pointerInput(app.key) {
                        var cur = Offset.Zero
                        detectDragGesturesAfterLongPress(
                            onDragStart = { p -> cur = origin + p; onDrag(app, cur) },
                            onDrag = { ch, delta -> ch.consume(); cur += delta; onDrag(app, cur) },
                            onDragEnd = { onDrop(app, cur) },
                            onDragCancel = { onDrag(null, Offset.Zero) },
                        )
                    } else Modifier
                Box(dragMod) { AppTile(app, settings.iconStyle, size, { if (!editing) a.launch(app) }, { if (!editing) a.longPress(app) }, Modifier.testTag("drawer_app"), showLabel = settings.icons.showLabels, pinned = app.key in settings.favorites) }
            }
        }
        if (!editing) privateSection(data, settings, size, a)
    }
    }
    renaming?.let { id ->
        var name by remember(id) { mutableStateOf("") }
        BottomSheetFrame({ renaming = null }) {
            SectionLabel("RENAME CATEGORY"); Spacer(Modifier.height(10.dp))
            CrimsonTextField(name, { name = it }, "NEW NAME", onDone = { a.rename(id, name); renaming = null })
            Spacer(Modifier.height(10.dp))
            NeonButton("SAVE", { a.rename(id, name); renaming = null }, active = true, compact = true)
        }
    }
    if (creating) {
        var name by remember { mutableStateOf("") }
        BottomSheetFrame({ creating = false }) {
            SectionLabel("NEW CATEGORY"); Spacer(Modifier.height(10.dp))
            CrimsonTextField(name, { name = it }, "NAME (E.G. DAILY)", onDone = { a.create(name); creating = false })
            Spacer(Modifier.height(10.dp))
            NeonButton("CREATE", { a.create(name); creating = false }, active = true, compact = true)
        }
    }
}

@Composable
private fun CategoryHeader(sec: DrawerSection, editing: Boolean, first: Boolean, last: Boolean, a: DrawerActions, rename: () -> Unit, modifier: Modifier) {
    val c = LocalCrimson.current
    Row(modifier.testTag("drawer_header").fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { SectionLabel(sec.title, trailing = "%02d".format(sec.apps.size)) }
        if (editing) {
            listOf("▲" to { a.move(sec.id, -1) }, "▼" to { a.move(sec.id, 1) }, "✎" to rename, "✕" to { a.delete(sec.id) }).forEachIndexed { i, (g, f) ->
                val enabled = when (i) { 0 -> !first; 1 -> !last; 3 -> sec.id != com.crimson.launcher.domain.AppCategory.UNCATEGORIZED.name; else -> true }
                CText(g, Modifier.clickable(enabled = enabled, role = Role.Button, onClick = f).padding(8.dp), size = 14.sp, color = if (enabled) c.accent else c.textDim.copy(alpha = 0.3f))
            }
        }
    }
}

@Composable
private fun ListLayout(apps: List<AppEntry>, settings: LauncherSettings, pull: NestedScrollConnection, a: DrawerActions) {
    val c = LocalCrimson.current
    val list = rememberLazyListState()
    val groups = remember(apps) { apps.groupBy { DrawerModel.letterOf(it.label) }.toSortedMap() }
    val index = remember(groups) {
        var i = 0
        groups.mapValues { (_, v) -> i.also { i += 1 + v.size } }
    }
    Row(Modifier.fillMaxSize()) {
        LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxHeight().nestedScroll(pull), contentPadding = PaddingValues(bottom = 24.dp)) {
            groups.forEach { (letter, items) ->
                item(key = "L$letter") { CText(letter.toString(), Modifier.padding(top = 10.dp, bottom = 2.dp), size = 14.sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black) }
                items(items, key = { it.key }) { app ->
                    Row(
                        Modifier.testTag("drawer_row").fillMaxWidth().clickable(role = Role.Button) { a.launch(app) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(app, settings.iconStyle, (38 * settings.iconScale * settings.drawer.iconScale).dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            CText(app.label, size = (settings.icons.labelSize + 4).sp, color = c.text)
                            CText(DrawerModel.title(DrawerModel.categoryOf(app, settings.drawer), settings.drawer) + if (app.isWork) " · WORK" else "", size = 10.sp, color = c.textDim, spacing = 1.sp)
                        }
                        CText("⋮", Modifier.clickable(role = Role.Button, onClickLabel = "App options") { a.longPress(app) }.padding(10.dp), size = 16.sp, color = c.textDim)
                    }
                }
            }
        }
        if (settings.drawer.fastScroll) FastScrollRail(index.keys.toList(), list) { ch -> index[ch] }
    }
}

@Composable
private fun SearchFirstLayout(sections: List<DrawerSection>, data: DrawerData, settings: LauncherSettings, size: androidx.compose.ui.unit.Dp, a: DrawerActions, onCategory: (String?) -> Unit) {
    val c = LocalCrimson.current
    LazyVerticalGrid(columns = GridCells.Fixed(settings.gridColumns), modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "everything", span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { NeonButton("SEARCH CONTACTS, FILES, SETTINGS…", { a.searchEverything("") }, Modifier.fillMaxWidth(), compact = true) }
        }
        item(key = "cats", span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.testTag("drawer_chips")) {
                SectionLabel("CATEGORIES", Modifier.padding(top = 10.dp, bottom = 6.dp))
                ChoiceRow(sections.map { it.id }, null as String?, { id -> sections.first { it.id == id }.let { s -> "${s.title} ${s.apps.size}" } }, { onCategory(it) })
            }
        }
        extras(data, settings, size, a)
        if (data.recents.isNotEmpty()) { label("lbl_rec", "RECENT"); appItems(data.recents.take(settings.gridColumns), "r_", settings, size, a) }
        item(key = "hint", span = { GridItemSpan(maxLineSpan) }) { CText("TYPE TO SEARCH · ENTER RUNS COMMANDS", Modifier.padding(top = 16.dp), size = 10.sp, color = c.textDim, spacing = 1.sp) }
    }
}

@Composable
private fun FoldersLayout(sections: List<DrawerSection>, data: DrawerData, settings: LauncherSettings, size: androidx.compose.ui.unit.Dp, pull: NestedScrollConnection, a: DrawerActions) {
    val c = LocalCrimson.current
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    LazyVerticalGrid(columns = GridCells.Fixed(3), modifier = Modifier.fillMaxSize().nestedScroll(pull), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(sections.filter { it.apps.isNotEmpty() }, key = { "fd_" + it.id }) { sec ->
            Column(
                Modifier.neonPlate(c.accent.copy(alpha = 0.5f), c.surface.copy(alpha = 0.85f), remember { ChamferShape(12.dp) }, glow = 0.2f)
                    .clickable(role = Role.Button, onClickLabel = "Open ${sec.title}") { open = sec.id }
                    .testTag("drawer_folder").semantics { contentDescription = "Folder ${sec.title}" }.padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    sec.apps.take(4).chunked(2).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { r.forEach { AppIcon(it, settings.iconStyle, 30.dp) } } }
                }
                Spacer(Modifier.height(6.dp))
                CText(sec.title, size = 10.sp, family = CrimsonFonts.orbitron, spacing = 1.sp)
                CText("${sec.apps.size}", size = 11.sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black)
            }
        }
        privateSection(data, settings, 46.dp, a)
    }
    open?.let { id ->
        val sec = sections.firstOrNull { it.id == id }
        if (sec == null) { open = null; return@let }
        BottomSheetFrame({ open = null }) {
            SectionLabel(sec.title, trailing = "%02d".format(sec.apps.size))
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(GridCells.Fixed(4), Modifier.height(420.dp)) {
                items(sec.apps, key = { it.key }) { app -> AppTile(app, settings.iconStyle, size, { open = null; a.launch(app) }, { a.longPress(app) }) }
            }
        }
    }
}

@Composable
private fun ResultsGrid(apps: List<AppEntry>, query: String, categoryId: String?, settings: LauncherSettings, size: androidx.compose.ui.unit.Dp, pull: NestedScrollConnection, a: DrawerActions, onCategory: (String?) -> Unit,
    hiddenMatches: List<AppEntry> = emptyList(), visibility: com.crimson.launcher.domain.Visibility.Report? = null) {
    val c = LocalCrimson.current
    Column(Modifier.fillMaxSize()) {
        // An installed app hidden by a profile or by you is named, with one tap to show it again.
        hiddenMatches.forEach { h ->
            val why = if (visibility?.hidden?.get(com.crimson.launcher.domain.Visibility.Reason.HIDDEN_BY_YOU)?.contains(h) == true) "HIDDEN BY YOU"
                else "HIDDEN BY PROFILE ${visibility?.profile?.title ?: ""} (${h.category.canonical.title})".replace("  ", " ")
            Row(Modifier.fillMaxWidth().testTag("drawer_hidden_hit").padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(h, settings.iconStyle, 30.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    CText(h.label, size = 13.sp, color = c.text)
                    CText(why, size = 9.sp, color = c.warn, spacing = 0.5.sp, maxLines = 2)
                }
                NeonButton("SHOW", { a.showHidden(h) }, compact = true)
            }
        }
        if (categoryId != null) Row(verticalAlignment = Alignment.CenterVertically) {
            CText(DrawerModel.title(categoryId, settings.drawer), Modifier.weight(1f), size = 14.sp, color = c.accent, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 2.sp)
            NeonButton("ALL APPS", { onCategory(null) }, compact = true)
        }
        if (apps.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CText("NO MATCHING APPS", size = 18.sp, color = c.accent, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 3.sp)
                Spacer(Modifier.height(16.dp))
                if (query.isNotBlank()) {
                    NeonButton("SEARCH EVERYTHING FOR \"${query.uppercase()}\"", { a.searchEverything(query) }, compact = true)
                    Spacer(Modifier.height(8.dp))
                    NeonButton("RUN AS COMMAND", { a.runAsCommand(query) }, compact = true)
                }
            }
        } else LazyVerticalGrid(
            columns = GridCells.Fixed(settings.gridColumns), modifier = Modifier.fillMaxSize().nestedScroll(pull),
            contentPadding = PaddingValues(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            appItems(apps, "s_", settings, size, a)
            if (query.isNotBlank()) item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.padding(top = 12.dp)) { NeonButton("SEARCH CONTACTS, FILES & SETTINGS →", { a.searchEverything(query) }, compact = true) }
            }
        }
    }
}

/** Letter rail: drag or tap to jump within a LazyGridState or LazyListState. */
@Composable
private fun FastScrollRail(letters: List<Char>, state: Any, indexOf: (Char) -> Int?) {
    val c = LocalCrimson.current
    val scope = rememberCoroutineScope()
    var active by remember { mutableStateOf<Char?>(null) }
    var height by remember { mutableStateOf(1) }
    fun jump(y: Float) {
        if (letters.isEmpty()) return
        val i = ((y / height.coerceAtLeast(1)) * letters.size).toInt().coerceIn(0, letters.lastIndex)
        val ch = letters[i]
        if (ch == active) return
        active = ch
        val idx = indexOf(ch) ?: return
        scope.launch {
            when (state) {
                is LazyGridState -> state.scrollToItem(idx)
                is LazyListState -> state.scrollToItem(idx)
            }
        }
    }
    Column(
        Modifier.width(22.dp).fillMaxHeight()
            .onGloballyPositioned { height = it.size.height }
            .semantics { contentDescription = "Alphabet fast scroll" }
            .pointerInput(letters) { detectDragGestures(onDragStart = { jump(it.y) }, onDragEnd = { active = null }) { ch, _ -> ch.consume(); jump(ch.position.y) } }
            .pointerInput(letters) { detectTapGestures { jump(it.y); active = null } },
        verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        letters.forEach { ch -> CText(ch.toString(), size = 10.sp, color = if (ch == active) c.accent else c.textDim, family = CrimsonFonts.dots, weight = FontWeight.Black) }
    }
}

