package com.crimson.launcher.photos

import android.app.WallpaperManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.SystemClock
import android.util.LruCache
import com.crimson.launcher.domain.PhotoAnalysis
import com.crimson.launcher.domain.PhotoAnalyzer
import com.crimson.launcher.domain.PhotoTransform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Crimson's private photo cache. Picked photos are decoded once, downsampled and stored as a copy
 * in app-private storage; the original is only read, never modified, and nothing is uploaded.
 * Palettes, analysis and blurred variants are computed once per change and cached on disk.
 */
class PhotoStore(private val context: Context) {
    private val root = File(context.filesDir, "photos").apply { mkdirs() }
    private fun dir(id: String) = File(root, id.filter { it.isLetterOrDigit() || it == '-' })

    /** Bounded bitmap cache: an eighth of the heap, and dropped entirely on memory pressure. */
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8 / 1024).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount / 1024
    }
    private val analyses = HashMap<String, PhotoAnalysis>()

    /** Last import/analysis timings, for the Performance Lab. */
    @Volatile var lastImportMs: Long = -1; private set
    @Volatile var lastBlurMs: Long = -1; private set
    val cacheHits get() = cache.hitCount(); val cacheMisses get() = cache.missCount()

    fun exists(id: String?) = id != null && File(dir(id), FULL).exists()
    fun ids(): List<String> = root.listFiles()?.filter { File(it, FULL).exists() }?.sortedByDescending { it.lastModified() }?.map { it.name }.orEmpty()

    suspend fun import(uri: Uri): String? = withContext(Dispatchers.IO) {
        val t0 = SystemClock.elapsedRealtime()
        runCatching {
            val src = ImageDecoder.createSource(context.contentResolver, uri)
            val full = ImageDecoder.decodeBitmap(src) { dec, info, _ ->
                dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val (w, h) = info.size.width to info.size.height
                val k = min(1f, MAX_EDGE.toFloat() / max(w, h))
                if (k < 1f) dec.setTargetSize((w * k).roundToInt().coerceAtLeast(1), (h * k).roundToInt().coerceAtLeast(1))
            }
            val id = UUID.randomUUID().toString().take(12)
            val d = dir(id).apply { mkdirs() }
            File(d, FULL).outputStream().use { full.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            val tk = THUMB_EDGE.toFloat() / max(full.width, full.height)
            val thumb = Bitmap.createScaledBitmap(full, (full.width * tk).roundToInt().coerceAtLeast(1), (full.height * tk).roundToInt().coerceAtLeast(1), true)
            File(d, THUMB).outputStream().use { thumb.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            full.recycle(); thumb.recycle()
            id
        }.onFailure { android.util.Log.w("CrimsonPhoto", "import failed: ${it.javaClass.simpleName}: ${it.message?.take(120)}") }
            .getOrNull().also { lastImportMs = SystemClock.elapsedRealtime() - t0; android.util.Log.i("CrimsonPhoto", "import ${if (it != null) "ok" else "failed"} in $lastImportMs ms") }
    }

    fun delete(id: String) { dir(id).deleteRecursively(); synchronized(analyses) { analyses.keys.removeAll { it.startsWith(id) } }; cache.evictAll() }

    /** Decodes a cached copy sampled down to roughly [targetW]×[targetH]; memory-bounded. */
    suspend fun load(id: String, targetW: Int, targetH: Int, blur: Int = 0): Bitmap? = withContext(Dispatchers.IO) {
        val key = "$id:$blur:${targetW / 64}x${targetH / 64}"
        cache.get(key)?.let { return@withContext it }
        val d = dir(id)
        val bmp = if (blur > 0) blurred(id, blur) else {
            val f = File(d, if (max(targetW, targetH) <= THUMB_EDGE) THUMB else FULL)
            if (!f.exists()) return@withContext null
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, o)
            var sample = 1
            while (o.outWidth / (sample * 2) >= targetW && o.outHeight / (sample * 2) >= targetH) sample *= 2
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return@withContext null
        cache.put(key, bmp)
        bmp
    }

    /** Static blur, computed once per (photo, level) on a reduced copy and stored on disk. */
    private fun blurred(id: String, level: Int): Bitmap? {
        val f = File(dir(id), "blur_$level.jpg")
        if (f.exists()) return BitmapFactory.decodeFile(f.path)
        val t0 = SystemClock.elapsedRealtime()
        val src = BitmapFactory.decodeFile(File(dir(id), THUMB).path) ?: return null
        val out = Blur.box(src, radius = level * 4)
        f.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        src.recycle()
        lastBlurMs = SystemClock.elapsedRealtime() - t0
        return out
    }

    /** Palette + brightness/detail per band of the area actually shown (after crop/position). */
    suspend fun analyze(id: String, t: PhotoTransform, aspect: Float): PhotoAnalysis? = withContext(Dispatchers.Default) {
        val key = "$id:${t.scale}:${t.offsetX}:${t.offsetY}:$aspect"
        synchronized(analyses) { analyses[key] }?.let { return@withContext it }
        readAnalysis(id, key)?.let { a -> synchronized(analyses) { analyses[key] = a }; return@withContext a }
        val thumb = BitmapFactory.decodeFile(File(dir(id), THUMB).path) ?: return@withContext null
        val crop = cropFor(thumb, t, aspect)
        val small = Bitmap.createScaledBitmap(crop, 48, (48 / aspect).roundToInt().coerceIn(24, 160), true)
        val px = IntArray(small.width * small.height).also { small.getPixels(it, 0, small.width, 0, 0, small.width, small.height) }
        val a = PhotoAnalyzer.analyze(px, small.width, small.height)
        writeAnalysis(id, key, a)
        synchronized(analyses) { analyses[key] = a }
        a
    }

    /**
     * Sets the Android home and/or lock wallpaper with the official WallpaperManager API from a cropped
     * copy (the original photo is never touched), then reads back the wallpaper ids Android reports so
     * the result shown to the user is what the system actually did.
     */
    suspend fun applySystemWallpaper(id: String, t: PhotoTransform, home: Boolean, lock: Boolean): WallpaperResult = withContext(Dispatchers.IO) {
        try {
            val wm = WallpaperManager.getInstance(context)
            if (!wm.isWallpaperSupported) return@withContext WallpaperResult(false, "THIS DEVICE DOES NOT SUPPORT APP-SET WALLPAPERS")
            if (!wm.isSetWallpaperAllowed) return@withContext WallpaperResult(false, "WALLPAPER CHANGES ARE BLOCKED BY A DEVICE POLICY")
            val dm = context.resources.displayMetrics
            val (sw, sh) = min(dm.widthPixels, dm.heightPixels) to max(dm.widthPixels, dm.heightPixels)
            val full = BitmapFactory.decodeFile(File(dir(id), FULL).path) ?: return@withContext WallpaperResult(false, "PHOTO NOT FOUND IN CRIMSON'S CACHE")
            val crop = cropFor(full, t, sw.toFloat() / sh)
            val sized = Bitmap.createScaledBitmap(crop, sw, sh, true)
            var flags = 0
            if (home) flags = flags or WallpaperManager.FLAG_SYSTEM
            if (lock) flags = flags or WallpaperManager.FLAG_LOCK
            val newId = wm.setBitmap(sized, null, true, flags)
            if (sized !== crop) sized.recycle()
            if (crop !== full) crop.recycle()
            full.recycle()
            val lockId = runCatching { wm.getWallpaperId(WallpaperManager.FLAG_LOCK) }.getOrDefault(-1)
            val homeId = runCatching { wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM) }.getOrDefault(-1)
            android.util.Log.i("CrimsonWallpaper", "set flags=$flags -> id=$newId homeId=$homeId lockId=$lockId")
            when {
                newId <= 0 -> WallpaperResult(false, "ANDROID DID NOT ACCEPT THE WALLPAPER (ID $newId)")
                lock && lockId != newId -> WallpaperResult(false, "ANDROID SET THE IMAGE BUT REPORTS A DIFFERENT LOCK WALLPAPER (ID $lockId). YOUR SYSTEM MAY MANAGE THE LOCK SCREEN ITSELF — USE 'WALLPAPER & STYLE' BELOW.", newId, homeId, lockId)
                home && homeId != newId -> WallpaperResult(false, "ANDROID REPORTS A DIFFERENT HOME WALLPAPER (ID $homeId)", newId, homeId, lockId)
                else -> WallpaperResult(true, (if (home && lock) "HOME + LOCK" else if (lock) "LOCK SCREEN" else "HOME SCREEN") + " WALLPAPER SET · ANDROID ID $newId", newId, homeId, lockId)
            }
        } catch (e: SecurityException) {
            WallpaperResult(false, "ANDROID DENIED THE WALLPAPER PERMISSION")
        } catch (e: Exception) {
            WallpaperResult(false, "WALLPAPER FAILED: ${e.javaClass.simpleName.uppercase()}")
        }
    }

    fun trim(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) cache.evictAll() else cache.trimToSize(cache.maxSize() / 2)
    }

    fun cacheBytes(): Long = root.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun readAnalysis(id: String, key: String): PhotoAnalysis? = runCatching {
        val o = JSONObject(File(dir(id), META).readText()).optJSONObject(key) ?: return null
        fun list(n: String) = o.getJSONArray(n).let { a -> List(a.length()) { a.getDouble(it) } }
        PhotoAnalysis(o.getLong("accent"), o.getBoolean("mono"), o.getDouble("avg"), o.getDouble("bright"), list("bandLum"), list("bandDetail"))
    }.getOrNull()

    private fun writeAnalysis(id: String, key: String, a: PhotoAnalysis) = runCatching {
        val f = File(dir(id), META)
        val root = if (f.exists()) JSONObject(f.readText()) else JSONObject()
        root.put(key, JSONObject().put("accent", a.accent).put("mono", a.monochrome).put("avg", a.averageLum).put("bright", a.brightLum)
            .put("bandLum", JSONArray(a.bandLum)).put("bandDetail", JSONArray(a.bandDetail)))
        f.writeText(root.toString())
    }

    companion object {
        const val FULL = "full.jpg"; const val THUMB = "thumb.jpg"; const val META = "meta.json"
        const val MAX_EDGE = 2560; const val THUMB_EDGE = 640

        /** Region of [src] shown for a target [aspect] (w/h) after zoom ([PhotoTransform.scale]) and pan. */
        fun cropRect(srcW: Int, srcH: Int, t: PhotoTransform, aspect: Float): IntArray {
            var w = srcW.toFloat(); var h = w / aspect
            if (h > srcH) { h = srcH.toFloat(); w = h * aspect }
            val s = t.scale.coerceIn(1f, 4f); w /= s; h /= s
            val cx = srcW / 2f + t.offsetX.coerceIn(-1f, 1f) * (srcW - w) / 2f
            val cy = srcH / 2f + t.offsetY.coerceIn(-1f, 1f) * (srcH - h) / 2f
            val l = (cx - w / 2f).roundToInt().coerceIn(0, srcW - 1); val tp = (cy - h / 2f).roundToInt().coerceIn(0, srcH - 1)
            return intArrayOf(l, tp, w.roundToInt().coerceIn(1, srcW - l), h.roundToInt().coerceIn(1, srcH - tp))
        }

        fun cropFor(src: Bitmap, t: PhotoTransform, aspect: Float): Bitmap {
            val r = cropRect(src.width, src.height, t, aspect)
            return if (r[0] == 0 && r[1] == 0 && r[2] == src.width && r[3] == src.height) src else Bitmap.createBitmap(src, r[0], r[1], r[2], r[3])
        }
    }
}

data class WallpaperResult(val ok: Boolean, val message: String, val id: Int = -1, val homeId: Int = -1, val lockId: Int = -1, val target: String = "")

/** Three-pass box blur (≈ gaussian) on a software bitmap. Used once per photo/level, never per frame. */
object Blur {
    fun box(src: Bitmap, radius: Int): Bitmap {
        val w = src.width; val h = src.height
        val a = IntArray(w * h).also { src.getPixels(it, 0, w, 0, 0, w, h) }
        val b = IntArray(w * h)
        repeat(3) { pass(a, b, w, h, radius, true); pass(b, a, w, h, radius, false) }
        return Bitmap.createBitmap(a, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun pass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val len = if (horizontal) w else h; val lines = if (horizontal) h else w
        for (line in 0 until lines) {
            var rs = 0; var gs = 0; var bs = 0
            fun at(i: Int) = src[if (horizontal) line * w + i.coerceIn(0, len - 1) else i.coerceIn(0, len - 1) * w + line]
            for (i in -r..r) { val p = at(i); rs += p shr 16 and 255; gs += p shr 8 and 255; bs += p and 255 }
            val n = 2 * r + 1
            for (i in 0 until len) {
                dst[if (horizontal) line * w + i else i * w + line] = (0xFF shl 24) or ((rs / n) shl 16) or ((gs / n) shl 8) or (bs / n)
                val out = at(i - r); val inn = at(i + r + 1)
                rs += (inn shr 16 and 255) - (out shr 16 and 255); gs += (inn shr 8 and 255) - (out shr 8 and 255); bs += (inn and 255) - (out and 255)
            }
        }
    }
}
