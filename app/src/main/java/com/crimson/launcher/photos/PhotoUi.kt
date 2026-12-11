package com.crimson.launcher.photos

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import com.crimson.launcher.domain.Contrast
import com.crimson.launcher.domain.PhotoAnalysis
import com.crimson.launcher.domain.PhotoTransform
import com.crimson.launcher.ui.components.CText
import com.crimson.launcher.ui.theme.LocalCrimson
import kotlinx.coroutines.launch

/** What photo-aware composables need; provided by LauncherRoot. */
class PhotoUi(
    val store: PhotoStore,
    val assignWidgetPhoto: (slotId: String, photoId: String) -> Unit,
    val toast: (String) -> Unit,
)

val LocalPhotoUi = compositionLocalOf<PhotoUi?> { null }

/** Remembers a launcher for the Android Photo Picker (no storage permission; one image). */
@Composable
fun rememberPhotoPicker(onImported: (String) -> Unit): () -> Unit {
    val ui = LocalPhotoUi.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && ui != null) scope.launch {
            val id = ui.store.import(uri)
            if (id != null) onImported(id) else ui.toast("COULD NOT READ THAT IMAGE")
        }
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
fun rememberPhotoBitmap(id: String?, wPx: Int, hPx: Int, blur: Int = 0): Bitmap? {
    val ui = LocalPhotoUi.current
    val bmp by produceState<Bitmap?>(null, id, blur, wPx / 64, hPx / 64) {
        value = if (id == null || ui == null || wPx <= 0) null else ui.store.load(id, wPx, hPx, blur)
    }
    return bmp
}

@Composable
fun rememberPhotoAnalysis(id: String?, t: PhotoTransform, aspect: Float): PhotoAnalysis? = rememberPhotoAnalysisFor(LocalPhotoUi.current, id, t, aspect)

@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
fun rememberPhotoAnalysisFor(ui: PhotoUi?, id: String?, t: PhotoTransform, aspect: Float): PhotoAnalysis? {
    val a by produceState<PhotoAnalysis?>(null, id, t, aspect) {
        value = if (id == null || ui == null) null else ui.store.analyze(id, t, aspect)
    }
    return a
}

/**
 * Full-screen photo backdrop with crop/position/zoom and a readability scrim: the scrim is the larger
 * of the user's dim and the minimum needed for 4.5:1 text contrast over the photo's bright areas.
 */
@Composable
fun PhotoBackground(id: String, t: PhotoTransform, dim: Float, blur: Int, analysis: PhotoAnalysis?, darkText: Boolean, modifier: Modifier = Modifier, scrim: Boolean = true) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val d = LocalDensity.current
        val w = with(d) { maxWidth.roundToPx() }; val h = with(d) { maxHeight.roundToPx() }
        val bmp = rememberPhotoBitmap(id, w, h, blur)
        if (bmp != null) {
            val img = androidx.compose.runtime.remember(bmp) { bmp.asImageBitmap() }
            val crop = androidx.compose.runtime.remember(bmp, t, w, h) { PhotoStore.cropRect(bmp.width, bmp.height, t, w.toFloat() / h.coerceAtLeast(1)) }
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                drawImage(img, srcOffset = androidx.compose.ui.unit.IntOffset(crop[0], crop[1]), srcSize = androidx.compose.ui.unit.IntSize(crop[2], crop[3]),
                    dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()), filterQuality = androidx.compose.ui.graphics.FilterQuality.Low)
            }
        }
        val bright = analysis?.brightLum ?: 0.6
        if (!scrim) Unit
        else if (darkText) {
            val veil = maxOf(dim * 0.6f, Contrast.veilForDarkText(analysis?.bandLum?.minOrNull() ?: 0.2))
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = veil)))
        } else {
            val sa = maxOf(dim, Contrast.scrimForLightText(bright))
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = sa)))
        }
    }
}

/** A Crimson PHOTO widget: tap to choose (or change) its photo. Several can exist, each with its own photo. */
@Composable
fun PhotoWidgetView(slotId: String, photoId: String?, modifier: Modifier = Modifier) {
    val ui = LocalPhotoUi.current
    val c = LocalCrimson.current
    val pick = rememberPhotoPicker { id -> ui?.assignWidgetPhoto(slotId, id) }
    BoxWithConstraints(
        modifier.fillMaxSize().background(c.surface)
            .clickable(role = Role.Button, onClickLabel = "Choose photo", onClick = pick)
            .semantics { contentDescription = if (photoId == null) "Photo widget, empty" else "Photo widget" },
        contentAlignment = Alignment.Center,
    ) {
        val d = LocalDensity.current
        val w = with(d) { maxWidth.roundToPx() }; val h = with(d) { maxHeight.roundToPx() }
        val bmp = rememberPhotoBitmap(photoId, w, h)
        if (bmp != null) Image(androidx.compose.runtime.remember(bmp) { bmp.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else CText(if (photoId == null) "TAP TO CHOOSE A PHOTO" else "PHOTO UNAVAILABLE", size = 11.sp, color = c.textDim)
    }
}
