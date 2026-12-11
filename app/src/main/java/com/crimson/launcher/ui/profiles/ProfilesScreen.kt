package com.crimson.launcher.ui.profiles

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.crimson.launcher.domain.AppCategory
import com.crimson.launcher.domain.BackgroundMode
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.domain.PowerMode
import com.crimson.launcher.domain.ProfileId
import com.crimson.launcher.domain.ProfileSpec
import com.crimson.launcher.domain.Profiles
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

class ProfileActions(
    val apply: (ProfileId) -> Unit,
    val clear: () -> Unit,
    val update: ((LauncherSettings) -> LauncherSettings) -> Unit,
    val openDnd: () -> Unit,
)

@Composable
fun ProfilesScreen(settings: LauncherSettings, a: ProfileActions, onClose: () -> Unit) {
    val c = LocalCrimson.current
    var editing by rememberSaveable { mutableStateOf<ProfileId?>(null) }
    val active = settings.profiles.active
    PanelSurface(alpha = 0.98f) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            PanelHeader("PROFILES", "PRF//", onClose)
            CText("A PROFILE SWITCHES SEVERAL CRIMSON SETTINGS AT ONCE. IT NEVER CHANGES ANDROID SYSTEM SETTINGS BY ITSELF.", size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 2)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CText("ACTIVE: ${active?.title ?: "NONE"}", Modifier.weight(1f), size = 14.sp, color = c.accent, family = CrimsonFonts.orbitron, weight = FontWeight.Bold)
                if (active != null) NeonButton("LEAVE PROFILE", a.clear, compact = true)
            }
            ProfileId.entries.forEach { id ->
                val spec = Profiles.spec(settings, id)
                Block {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable(role = Role.Button) { editing = if (editing == id) null else id }) {
                            CText(id.title, size = 15.sp, color = if (id == active) c.accent else c.text, family = CrimsonFonts.orbitron, weight = FontWeight.Bold, spacing = 1.sp)
                            CText(describe(spec), size = 10.sp, color = c.textDim, spacing = 0.4.sp, maxLines = 2)
                        }
                        NeonButton(if (id == active) "ACTIVE" else "APPLY", { a.apply(id) }, active = id == active, compact = true)
                    }
                    if (editing == id) Editor(settings, id, spec, a.update)
                }
            }
            Spacer(Modifier.height(8.dp))
            SectionLabel("AUTOMATIC")
            Spacer(Modifier.height(6.dp))
            CText("WHILE CHARGING", size = 12.sp, color = c.textDim)
            ChoiceRow(listOf<ProfileId?>(null) + ProfileId.entries, settings.profiles.chargingProfile, { it?.title ?: "OFF" }, { v -> a.update { it.copy(profiles = it.profiles.copy(chargingProfile = v)) } })
            Spacer(Modifier.height(8.dp))
            CText("AT NIGHT (${settings.profiles.nightStartHour}:00–${settings.profiles.nightEndHour}:00)", size = 12.sp, color = c.textDim)
            ChoiceRow(listOf<ProfileId?>(null) + ProfileId.entries, settings.profiles.nightProfile, { it?.title ?: "OFF" }, { v -> a.update { it.copy(profiles = it.profiles.copy(nightProfile = v)) } })
            CText("RULES ARE CHECKED WHEN YOU OPEN CRIMSON — NO BACKGROUND MONITORING AND NO APP-USAGE TRACKING.", Modifier.padding(vertical = 6.dp), size = 10.sp, color = c.textDim, spacing = 0.6.sp, maxLines = 2)
            NeonButton("DO NOT DISTURB SETTINGS", a.openDnd, compact = true)
            Spacer(Modifier.height(30.dp))
        }
    }
}

private fun describe(p: ProfileSpec): String = listOfNotNull(
    p.power?.let { "POWER ${it.title}" },
    p.aiEnabled?.let { if (it) "AI ON" else "AI OFF" },
    p.iconStyle?.let { "ICONS ${it.title}" },
    p.background?.let { "BG ${it.title}" },
    p.hiddenCategories?.takeIf { it.isNotEmpty() }?.let { "HIDES " + it.joinToString("/") { c -> c.title } },
    p.glyph?.let { if (it) "GLYPH ON" else "GLYPH OFF" },
).joinToString(" · ").ifBlank { "NO CHANGES — EDIT TO CUSTOMISE" }

@Composable
private fun Editor(settings: LauncherSettings, id: ProfileId, spec: ProfileSpec, update: ((LauncherSettings) -> LauncherSettings) -> Unit) {
    val c = LocalCrimson.current
    fun set(t: (ProfileSpec) -> ProfileSpec) = update { s -> s.copy(profiles = s.profiles.copy(overrides = s.profiles.overrides + (id to t(Profiles.spec(s, id))))) }
    Spacer(Modifier.height(8.dp))
    CText("POWER", size = 11.sp, color = c.textDim)
    ChoiceRow(listOf<PowerMode?>(null) + PowerMode.entries, spec.power, { it?.title ?: "KEEP" }, { v -> set { it.copy(power = v) } })
    CText("AI", size = 11.sp, color = c.textDim)
    ChoiceRow(listOf<Boolean?>(null, true, false), spec.aiEnabled, { when (it) { null -> "KEEP"; true -> "ON"; false -> "OFF" } }, { v -> set { it.copy(aiEnabled = v) } })
    CText("ICONS", size = 11.sp, color = c.textDim)
    ChoiceRow(listOf<IconStyle?>(null) + IconStyle.entries, spec.iconStyle, { it?.title ?: "KEEP" }, { v -> set { it.copy(iconStyle = v) } })
    CText("BACKGROUND", size = 11.sp, color = c.textDim)
    ChoiceRow(listOf<BackgroundMode?>(null) + BackgroundMode.entries, spec.background, { it?.title ?: "KEEP" }, { v -> set { it.copy(background = v) } })
    CText("GLYPH", size = 11.sp, color = c.textDim)
    ChoiceRow(listOf<Boolean?>(null, true, false), spec.glyph, { when (it) { null -> "KEEP"; true -> "ON"; false -> "OFF" } }, { v -> set { it.copy(glyph = v) } })
    CText("HIDE CATEGORIES", size = 11.sp, color = c.textDim)
    val hidden = spec.hiddenCategories.orEmpty()
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        AppCategory.entries.forEach { cat ->
            NeonButton((if (cat in hidden) "■ " else "□ ") + cat.title, { set { it.copy(hiddenCategories = if (cat in hidden) hidden - cat else hidden + cat) } }, active = cat in hidden, compact = true)
        }
    }
    Spacer(Modifier.height(6.dp))
    NeonButton("RESET TO DEFAULT", { update { s -> s.copy(profiles = s.profiles.copy(overrides = s.profiles.overrides - id)) } }, compact = true)
}

@Composable
private fun Block(content: @Composable ColumnScope.() -> Unit) {
    val c = LocalCrimson.current
    Column(
        Modifier.padding(vertical = 5.dp).fillMaxWidth().neonPlate(c.accent.copy(alpha = 0.35f), c.surface.copy(alpha = 0.8f), remember { ChamferShape(10.dp) }, glow = 0.1f).padding(12.dp),
        content = content,
    )
}
