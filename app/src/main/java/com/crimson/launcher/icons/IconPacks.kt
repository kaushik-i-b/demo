package com.crimson.launcher.icons

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.util.concurrent.ConcurrentHashMap

data class IconPackInfo(val packageName: String, val label: String)

/**
 * Third-party icon packs in the de-facto ADW / Nova "appfilter.xml" format.
 * Parsed lazily on first use and cached; nothing runs in the background.
 */
class IconPacks(private val context: Context) {
    private val actions = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme", "com.teslacoilsw.launcher.THEME")
    private val maps = ConcurrentHashMap<String, Map<String, String>>()

    fun installed(): List<IconPackInfo> {
        val pm = context.packageManager
        return actions.flatMap { a -> runCatching { pm.queryIntentActivities(Intent(a), PackageManager.GET_META_DATA) }.getOrDefault(emptyList()) }
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .map { IconPackInfo(it.packageName, pm.getApplicationLabel(it).toString()) }
            .sortedBy { it.label.lowercase() }
    }

    /** component "pkg/cls" -> drawable name. */
    private fun mapping(pack: String): Map<String, String> = maps.getOrPut(pack) {
        val res = runCatching { context.packageManager.getResourcesForApplication(pack) }.getOrNull() ?: return@getOrPut emptyMap()
        parse(res, pack)
    }

    @SuppressLint("DiscouragedApi")
    private fun parse(res: Resources, pack: String): Map<String, String> {
        val out = HashMap<String, String>()
        val parser: XmlPullParser = runCatching {
            val id = res.getIdentifier("appfilter", "xml", pack)
            if (id != 0) res.getXml(id) else XmlPullParserFactory.newInstance().newPullParser().apply { setInput(res.assets.open("appfilter.xml"), "UTF-8") }
        }.getOrNull() ?: return out
        runCatching {
            var ev = parser.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG && parser.name == "item") {
                    val comp = parser.getAttributeValue(null, "component")
                    val draw = parser.getAttributeValue(null, "drawable")
                    if (comp != null && draw != null && comp.startsWith("ComponentInfo{")) {
                        out[comp.removePrefix("ComponentInfo{").removeSuffix("}")] = draw
                    }
                }
                ev = parser.next()
            }
        }
        return out
    }

    fun drawableNames(pack: String): List<String> = mapping(pack).values.distinct().sorted()

    @SuppressLint("DiscouragedApi", "UseCompatLoadingForDrawables")
    fun load(pack: String, drawableName: String, density: Int): Drawable? = runCatching {
        val res = context.packageManager.getResourcesForApplication(pack)
        val id = res.getIdentifier(drawableName, "drawable", pack)
        if (id == 0) null else res.getDrawableForDensity(id, density, null)
    }.getOrNull()

    /** Pack drawable for a component (also accepts "pkg/.Short" entries). */
    fun forComponent(pack: String, packageName: String, className: String, density: Int): Drawable? {
        val m = mapping(pack)
        val name = m["$packageName/$className"] ?: m["$packageName/${className.removePrefix(packageName)}"] ?: return null
        return load(pack, name, density)
    }
}
