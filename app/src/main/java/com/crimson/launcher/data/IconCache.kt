package com.crimson.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.crimson.launcher.domain.IconStyle
import com.crimson.launcher.icons.IconPacks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Renders app icons once into bitmaps, kept in a memory-aware LRU (trimmed on onTrimMemory).
 *
 *  - MASK  (Neon / Stealth / HUD): the adaptive icon's official monochrome layer (Android 13+),
 *    ALPHA_8 and tinted at draw time; falls back to the foreground layer.
 *  - PIXEL (Glyph): the mask down-sampled onto a dot grid, Nothing-style.
 *  - ORIGINAL: full colour icon, or the selected icon pack's drawable / a per-app pack override.
 */
class IconCache(private val context: Context, private val apps: AppRepository, private val packs: IconPacks) {

    class Icon(val bitmap: ImageBitmap, val isAlphaMask: Boolean)

    private enum class Kind { MASK, PIXEL, ORIGINAL }

    private val density = context.resources.displayMetrics.densityDpi
    private val sizePx = (context.resources.displayMetrics.density * 54f).toInt().coerceIn(96, 176)
    private val limiter = Semaphore(4)

    @Volatile var iconPack: String? = null
        set(value) { if (field != value) { field = value; clearOriginals() } }

    /** Per-app pack drawable overrides: app key -> drawable name in [iconPack]. */
    @Volatile var packOverrides: Map<String, String> = emptyMap()
        set(value) { if (field != value) { field = value; clearOriginals() } }

    private val cache = object : LruCache<String, Icon>((Runtime.getRuntime().maxMemory() / 1024 / 12).toInt()) {
        override fun sizeOf(key: String, value: Icon): Int =
            (value.bitmap.width * value.bitmap.height * (if (value.isAlphaMask) 1 else 4)) / 1024
    }

    private val _generation = MutableStateFlow(0)
    val generation: StateFlow<Int> = _generation.asStateFlow()

    private fun kind(style: IconStyle) = when (style) {
        IconStyle.ORIGINAL -> Kind.ORIGINAL
        IconStyle.GLYPH -> Kind.PIXEL
        else -> Kind.MASK
    }

    private fun cacheKey(key: String, style: IconStyle) = "${kind(style).name}|$key"

    fun peek(key: String, style: IconStyle): Icon? = cache.get(cacheKey(key, style))

    suspend fun get(key: String, style: IconStyle): Icon? {
        val ck = cacheKey(key, style)
        cache.get(ck)?.let { return it }
        return limiter.withPermit {
            withContext(Dispatchers.IO) {
                cache.get(ck) ?: runCatching { render(key, kind(style)) }.getOrNull()?.also { cache.put(ck, it) }
            }
        }
    }

    private fun clearOriginals() {
        cache.snapshot().keys.filter { it.startsWith("ORIGINAL|") }.forEach { cache.remove(it) }
        _generation.value = _generation.value + 1
    }

    fun invalidatePackages(packages: Set<String>) {
        if (packages.isEmpty()) return
        cache.snapshot().keys.filter { k -> packages.any { p -> k.substringAfter('|').startsWith("$p/") } }
            .forEach { cache.remove(it) }
        _generation.value = _generation.value + 1
    }

    /** Called from ComponentCallbacks2.onTrimMemory. */
    fun trim(level: Int) {
        if (level >= 40 /* TRIM_MEMORY_BACKGROUND */) cache.evictAll() else if (level >= 10) cache.trimToSize(cache.maxSize() / 2)
    }

    val stats: String get() = "${cache.size() / 1024} / ${cache.maxSize() / 1024} MB · ${cache.snapshot().size} icons"

    private fun render(key: String, kind: Kind): Icon? {
        val info = apps.info(key) ?: return null
        if (kind == Kind.ORIGINAL) {
            val pack = iconPack
            if (pack != null) {
                val cn = info.componentName
                val drawable = packOverrides[key]?.let { packs.load(pack, it, density) }
                    ?: packs.forComponent(pack, cn.packageName, cn.className, density)
                if (drawable != null) return Icon(renderWhole(drawable), false)
            }
            return Icon(renderWhole((if (key.contains("#u")) info.getBadgedIcon(density) else info.getIcon(density)) ?: return null), false)
        }
        val drawable = info.getIcon(density) ?: return null
        val mask: Icon = run {
            if (drawable is AdaptiveIconDrawable) {
                if (Build.VERSION.SDK_INT >= 33) drawable.monochrome?.let { return@run Icon(renderLayer(it, Bitmap.Config.ALPHA_8), true) }
                drawable.foreground?.let { return@run Icon(renderLayer(it, Bitmap.Config.ARGB_8888), false) }
            }
            Icon(renderWhole(drawable), false)
        }
        return if (kind == Kind.PIXEL) Icon(pixelate(mask), true) else mask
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

    /** Glyph Pixel: sample the icon on a 15x15 grid and draw round dots (alpha mask). */
    private fun pixelate(src: Icon): ImageBitmap {
        val n = 15
        val small = Bitmap.createScaledBitmap(src.bitmap.asAndroidBitmap(), n, n, true)
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ALPHA_8)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cell = sizePx / n.toFloat()
        for (y in 0 until n) for (x in 0 until n) {
            val px = small.getPixel(x, y)
            val a = (px ushr 24) and 0xFF
            val lum = if (src.isAlphaMask) 255 else (((px shr 16 and 0xFF) * 3 + (px shr 8 and 0xFF) * 6 + (px and 0xFF)) / 10)
            val v = a * lum / 255
            if (v > 70) {
                paint.alpha = if (v > 170) 255 else 150
                c.drawCircle((x + 0.5f) * cell, (y + 0.5f) * cell, cell * 0.38f, paint)
            }
        }
        small.recycle()
        return out.asImageBitmap().also { it.prepareToDraw() }
    }

}
