package com.crimson.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.crimson.launcher.domain.IconStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Renders app icons once into bitmaps and keeps them in an LRU sized to ~1/12 of the heap.
 *
 * TINTED style prefers the adaptive icon's official *monochrome* layer (Android 13+),
 * rendered as ALPHA_8 and tinted at draw time. Icons without one fall back to the
 * foreground layer, recoloured with a luminance colour matrix in the UI.
 */
class IconCache(context: Context, private val apps: AppRepository) {

    class Icon(val bitmap: ImageBitmap, val isAlphaMask: Boolean)

    private val density = context.resources.displayMetrics.densityDpi
    private val sizePx = (context.resources.displayMetrics.density * 54f).toInt().coerceIn(96, 176)
    private val limiter = Semaphore(4)

    private val cache = object : LruCache<String, Icon>((Runtime.getRuntime().maxMemory() / 1024 / 12).toInt()) {
        override fun sizeOf(key: String, value: Icon): Int =
            (value.bitmap.width * value.bitmap.height * (if (value.isAlphaMask) 1 else 4)) / 1024
    }

    private val _generation = MutableStateFlow(0)
    val generation: StateFlow<Int> = _generation.asStateFlow()

    private fun cacheKey(key: String, style: IconStyle) = "${style.name}|$key"

    fun peek(key: String, style: IconStyle): Icon? = cache.get(cacheKey(key, style))

    suspend fun get(key: String, style: IconStyle): Icon? {
        cache.get(cacheKey(key, style))?.let { return it }
        return limiter.withPermit {
            withContext(Dispatchers.IO) {
                cache.get(cacheKey(key, style)) ?: runCatching { render(key, style) }.getOrNull()?.also {
                    cache.put(cacheKey(key, style), it)
                }
            }
        }
    }

    fun invalidatePackages(packages: Set<String>) {
        if (packages.isEmpty()) return
        cache.snapshot().keys.filter { k -> packages.any { p -> k.substringAfter('|').startsWith("$p/") } }
            .forEach { cache.remove(it) }
        _generation.value = _generation.value + 1
    }

    private fun render(key: String, style: IconStyle): Icon? {
        val info = apps.info(key) ?: return null
        val drawable = info.getIcon(density) ?: return null
        if (style == IconStyle.TINTED && drawable is AdaptiveIconDrawable) {
            if (Build.VERSION.SDK_INT >= 33) {
                drawable.monochrome?.let { mono -> return Icon(renderLayer(mono, Bitmap.Config.ALPHA_8), true) }
            }
            drawable.foreground?.let { fg -> return Icon(renderLayer(fg, Bitmap.Config.ARGB_8888), false) }
        }
        return Icon(renderWhole(drawable), false)
    }

    /** Adaptive layers are 108dp with a 72dp visible area: draw at 1.5x, offset by 25%. */
    private fun renderLayer(layer: Drawable, config: Bitmap.Config): ImageBitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, config)
        val c = Canvas(bmp)
        val inset = sizePx / 4
        val old = layer.copyBounds()
        layer.setBounds(-inset, -inset, sizePx + inset, sizePx + inset)
        layer.draw(c)
        layer.bounds = old
        return bmp.asImageBitmap().also { it.prepareToDraw() }
    }

    private fun renderWhole(d: Drawable): ImageBitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val old = d.copyBounds()
        d.setBounds(0, 0, sizePx, sizePx)
        d.draw(c)
        d.bounds = old
        return bmp.asImageBitmap().also { it.prepareToDraw() }
    }
}
