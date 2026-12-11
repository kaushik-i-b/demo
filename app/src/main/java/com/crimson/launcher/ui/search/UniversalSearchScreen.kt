package com.crimson.launcher.ui.search

import android.os.Build
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.search.Payload
import com.crimson.launcher.search.ResultKind
import com.crimson.launcher.search.SearchResult
import com.crimson.launcher.search.SearchState
import com.crimson.launcher.ui.components.AppIcon
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.ChamferShape
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.components.PanelHeader
import com.crimson.launcher.ui.components.PanelSurface
import com.crimson.launcher.ui.components.SectionLabel
import com.crimson.launcher.ui.components.neonPlate
import com.crimson.launcher.ui.theme.CrimsonFonts
import com.crimson.launcher.ui.theme.LocalCrimson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SearchActions(
    val onQuery: (String) -> Unit,
    val open: (SearchResult) -> Unit,
    val call: (Payload.Contact) -> Unit,
    val sms: (Payload.Contact) -> Unit,
    val whatsapp: (Payload.Contact) -> Unit,
    val submit: () -> Unit,
    val fixPermissions: () -> Unit,
    val voice: (() -> Unit)?,
    val close: () -> Unit,
)

private val examples = listOf("call nick", "find my resume", "photos goa", "turn on flashlight", "show battery", "open bluetooth settings", "activate ultra mode", "change theme to blue")

@Composable
fun UniversalSearchScreen(query: String, state: SearchState, iconStyle: IconStyle, voiceListening: Boolean, voiceText: String?, a: SearchActions) {
    val c = LocalCrimson.current
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { runCatching { focus.requestFocus(); keyboard?.show() } }
    PanelSurface(alpha = 0.98f) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding().padding(horizontal = 16.dp)) {
            PanelHeader("SEARCH / COMMAND", "AI//", a.close, closeGlyph = "▲")
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).fillMaxSize().neonPlate(c.accent, c.surface, remember { ChamferShape(12.dp) }, glow = 1f).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CText(">", size = 20.sp, color = c.accent, family = CrimsonFonts.dots, weight = FontWeight.Black)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) CText(if (voiceListening) "LISTENING…" else "ENTER COMMAND...", size = 15.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 2.sp)
                        BasicTextField(
                            value = query, onValueChange = a.onQuery, singleLine = true,
                            textStyle = TextStyle(color = c.text, fontSize = 18.sp, fontFamily = CrimsonFonts.rajdhani, fontWeight = FontWeight.SemiBold),
                            cursorBrush = SolidColor(c.accent),
                            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { a.submit() }),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                    }
                    if (query.isNotEmpty()) CText("✕", Modifier.clickable(role = Role.Button, onClickLabel = "Clear") { a.onQuery("") }.padding(8.dp), size = 15.sp, color = c.textDim)
                }
                if (a.voice != null) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.size(56.dp).neonPlate(c.accent, if (voiceListening) c.accent.copy(alpha = 0.35f) else c.surface, remember { ChamferShape(12.dp, tl = false, tr = true, br = false, bl = true) }, glow = if (voiceListening) 1.4f else 0.6f)
                            .clickable(role = Role.Button, onClickLabel = if (voiceListening) "Stop listening" else "Push to talk", onClick = a.voice),
                        contentAlignment = Alignment.Center,
                    ) { CText(if (voiceListening) "■" else "MIC", size = 13.sp, color = c.text, family = CrimsonFonts.orbitron, weight = FontWeight.Bold) }
                }
            }
            Spacer(Modifier.height(6.dp))
            val status = buildString {
                append("OFFLINE · ON-DEVICE")
                state.latencyMs?.let { append(" · ${it} MS"); if (state.fromCache) append(" (CACHED)") }
                voiceText?.let { append(" · $it") }
            }
            CText(status, size = 10.sp, color = c.textDim, family = CrimsonFonts.orbitron, spacing = 1.5.sp)
            if (state.missingPermissions.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CText("NEEDS ACCESS: " + state.missingPermissions.joinToString { it.title }, Modifier.weight(1f), size = 10.sp, color = c.warn, spacing = 0.6.sp, maxLines = 2)
                    NeonButton("FIX", a.fixPermissions, compact = true)
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (query.isBlank()) {
                    item { SectionLabel("TRY") }
                    items(examples) { ex ->
                        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { a.onQuery(ex) }.padding(vertical = 8.dp)) {
                            CText("›  " + ex.uppercase(), size = 14.sp, color = c.text.copy(alpha = 0.8f), spacing = 1.sp)
                        }
                    }
                }
                if (query.isNotBlank() && state.query == query.trim() && state.sections.isEmpty() && !state.loading) {
                    item { CText("NO RESULTS ON THIS DEVICE", Modifier.padding(vertical = 20.dp), size = 13.sp, color = c.textDim, spacing = 1.sp) }
                }
                state.sections.forEach { section ->
                    item(key = "h_" + section.kind.name) { SectionLabel(section.kind.title, Modifier.padding(top = 8.dp), trailing = "%02d".format(section.results.size)) }
                    items(section.results, key = { it.id }) { r -> ResultRow(r, iconStyle, top = r === state.sections.first().results.first(), a) }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(r: SearchResult, iconStyle: IconStyle, top: Boolean, a: SearchActions) {
    val c = LocalCrimson.current
    Row(
        Modifier
            .fillMaxWidth()
            .neonPlate(if (top) c.accent else c.accent.copy(alpha = 0.3f), if (top) c.accent.copy(alpha = 0.1f) else c.surface.copy(alpha = 0.7f), remember { ChamferShape(8.dp) }, glow = if (top) 0.6f else 0f)
            .clickable(role = Role.Button) { a.open(r) }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (val p = r.payload) {
            is Payload.App -> AppIcon(p.app, iconStyle, 38.dp)
            is Payload.Media -> MediaThumb(p)
            else -> Box(Modifier.size(38.dp).neonPlate(c.accent.copy(alpha = 0.6f), c.background, remember { ChamferShape(8.dp) }, glow = 0f), contentAlignment = Alignment.Center) {
                CText(glyphFor(r.kind), size = 12.sp, color = c.accent, family = CrimsonFonts.orbitron, weight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            CText(r.title, size = 15.sp, color = c.text, weight = FontWeight.SemiBold)
            if (r.subtitle.isNotBlank()) CText(r.subtitle, size = 11.sp, color = c.textDim, spacing = 0.4.sp)
        }
        val p = r.payload
        if (p is Payload.Contact && p.phone != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                NeonButton("CALL", { a.call(p) }, compact = true)
                NeonButton("SMS", { a.sms(p) }, compact = true)
                if (p.whatsapp) NeonButton("WA", { a.whatsapp(p) }, compact = true)
            }
        }
    }
}

private fun glyphFor(k: ResultKind) = when (k) {
    ResultKind.COMMAND -> ">_"; ResultKind.CONTACT -> "@"; ResultKind.SHORTCUT -> "↗"; ResultKind.SETTING -> "⚙"
    ResultKind.CALENDAR -> "▦"; ResultKind.DOCUMENT -> "DOC"; ResultKind.MEDIA -> "IMG"; ResultKind.HISTORY -> "↺"; ResultKind.APP -> "APP"
}

@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
private fun MediaThumb(p: Payload.Media) {
    val ctx = LocalContext.current
    val thumb by produceState<ImageBitmap?>(null, p.uri) {
        value = withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= 29) runCatching { ctx.contentResolver.loadThumbnail(p.uri, Size(120, 120), null).asImageBitmap() }.getOrNull() else null
        }
    }
    val c = LocalCrimson.current
    Box(Modifier.size(38.dp).neonPlate(c.accent.copy(alpha = 0.5f), c.background, remember { ChamferShape(6.dp) }, glow = 0f), contentAlignment = Alignment.Center) {
        thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: CText(if (p.video) "VID" else "IMG", size = 10.sp, color = c.accent)
    }
}
