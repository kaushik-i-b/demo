package com.crimson.launcher.ui.customize

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.PhotoTransform
import com.crimson.launcher.photos.LocalPhotoUi
import com.crimson.launcher.photos.PhotoBackground
import com.crimson.launcher.photos.WallpaperResult
import com.crimson.launcher.photos.rememberPhotoPicker
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.components.CrimsonSlider
import com.crimson.launcher.ui.components.NeonButton
import com.crimson.launcher.ui.theme.LocalCrimson

enum class WallpaperTarget(val title: String) { HOME("ANDROID HOME SCREEN"), LOCK("ANDROID LOCK SCREEN") }

/**
 * Pick a personal photo, crop it (zoom + position) and apply it to ONE Android target through
 * WallpaperManager. The preview shows exactly the crop that is applied (same crop maths), without
 * any Crimson overlay, because Android shows the wallpaper as-is.
 */
@Composable
fun WallpaperEditor(
    target: WallpaperTarget,
    initialPhoto: String?,
    initialTransform: PhotoTransform,
    result: WallpaperResult?,
    apply: (photoId: String, t: PhotoTransform) -> Unit,
) {
    val c = LocalCrimson.current
    val store = LocalPhotoUi.current?.store
    var photo by remember(initialPhoto) { mutableStateOf(initialPhoto?.takeIf { store?.exists(it) == true }) }
    var t by remember(initialTransform) { mutableStateOf(initialTransform) }
    val pick = rememberPhotoPicker { id -> photo = id; t = PhotoTransform() }
    val cfg = LocalConfiguration.current
    val aspect = cfg.screenWidthDp.toFloat() / cfg.screenHeightDp.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Box(
            Modifier.width(150.dp).aspectRatio(aspect).clip(RoundedCornerShape(16.dp)).border(1.dp, c.accent.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                .background(Color.Black).semantics { contentDescription = "${target.title} wallpaper preview" + if (photo == null) " empty" else "" },
            contentAlignment = Alignment.Center,
        ) {
            val p = photo
            if (p != null) PhotoBackground(p, t, 0f, 0, null, darkText = false, scrim = false)
            else CText("NO PHOTO", size = 10.sp, color = c.textDim)
            CText(if (target == WallpaperTarget.LOCK) "SYSTEM CLOCK" else "SYSTEM ICONS", Modifier.align(Alignment.TopCenter).padding(top = 14.dp), size = 8.sp, color = Color.White.copy(alpha = 0.7f))
        }
    }
    CText("PREVIEW = THE EXACT CROP ANDROID RECEIVES. CLOCK AND ICONS ARE DRAWN BY ANDROID.", Modifier.fillMaxWidth().padding(top = 4.dp), size = 9.sp, color = c.textDim, align = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NeonButton(if (photo == null) "CHOOSE PHOTO" else "CHANGE PHOTO", pick, active = photo == null, compact = true)
        if (photo != null) NeonButton("RESET CROP", { t = PhotoTransform() }, compact = true)
    }
    if (photo != null) {
        CrimsonSlider("ZOOM", t.scale, { v -> t = t.copy(scale = v) }, range = 1f..3f, display = { "×%.1f".format(it) })
        CrimsonSlider("POSITION ←→", t.offsetX, { v -> t = t.copy(offsetX = v) }, range = -1f..1f, display = { "%+.1f".format(it) })
        CrimsonSlider("POSITION ↑↓", t.offsetY, { v -> t = t.copy(offsetY = v) }, range = -1f..1f, display = { "%+.1f".format(it) })
        Spacer(Modifier.height(6.dp))
        NeonButton("APPLY TO ${target.title}", { photo?.let { apply(it, t) } }, Modifier.fillMaxWidth(), active = true, compact = true)
    }
    // Only this target's last result (a home apply must never be reported in the lock section).
    result?.takeIf { it.target == target.name || it.target == "BOTH" }?.let { r ->
        Column(Modifier.padding(top = 6.dp).semantics { contentDescription = "Wallpaper result " + if (r.ok) "ok" else "error" }) {
            CText((if (r.ok) "✓ " else "✕ ") + r.message, size = 11.sp, color = if (r.ok) c.accent else c.warn, maxLines = 4)
        }
    }
    CText("CRIMSON APPLIES A RESIZED, CROPPED COPY. YOUR ORIGINAL PHOTO IS NEVER CHANGED OR UPLOADED.", Modifier.padding(top = 4.dp), size = 9.sp, color = c.textDim, maxLines = 2)
}
