package com.crimson.launcher.ui.customize

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crimson.launcher.domain.AppEntry
import com.crimson.launcher.domain.DrawerModel
import com.crimson.launcher.domain.LauncherSettings
import com.crimson.launcher.ui.components.IconLook
import com.crimson.launcher.ui.components.LocalIconLook
import com.crimson.launcher.ui.drawer.DrawerActions
import com.crimson.launcher.ui.drawer.DrawerData
import com.crimson.launcher.ui.drawer.DrawerScreen
import com.crimson.launcher.ui.theme.CrimsonTheme
import com.crimson.launcher.ui.theme.LocalCrimson

/**
 * Renders a real Crimson screen at full phone size, scaled down, with input blocked. The preview is
 * the same composable the user will see, so what it shows is what Apply produces.
 */
@Composable
fun ScaledScreen(width: Dp = 180.dp, scale: Float = 0.5f, description: String, content: @Composable () -> Unit) {
    val c = LocalCrimson.current
    val full = width / scale
    Box(
        Modifier.size(width, width * 2.05f).clip(RoundedCornerShape(18.dp)).border(1.dp, c.accent.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.requiredSize(full, full * 2.05f).graphicsLayer { scaleX = scale; scaleY = scale }) { content() }
        // Swallow touches: previews are not interactive.
        Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { })
    }
}

private val noActions = DrawerActions({}, {}, {}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, { _, _ -> }, {}, {}, {})

/** Live drawer preview for [s] (a draft or the applied settings). */
@Composable
fun DrawerPreview(s: LauncherSettings, apps: List<AppEntry>, width: Dp = 180.dp) {
    CrimsonTheme(s, global = false) {
        CompositionLocalProvider(LocalIconLook provides IconLook(settings = s.icons)) {
            ScaledScreen(width, description = "Drawer preview ${s.drawer.layout.name}") {
                DrawerScreen(
                    DrawerData(apps, apps.take(4), apps.drop(4).take(4), DrawerModel.recentlyInstalled(apps, System.currentTimeMillis()), emptyList(), false),
                    s, "", {}, null, {}, false, noActions, preview = true,
                )
            }
        }
    }
}
