package com.vanguard.launcher.domain.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Immutable
import androidx.core.content.res.ResourcesCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class IconPackInfo(
    val packageName: String,
    val label: String
)

/**
 * Discovers installed third-party Android icon packs and parses their `appfilter.xml` safely
 * (external entities & DTD expansion disabled) to map ComponentInfo -> drawable name.
 */
class IconPackManager(private val context: Context) {

    private val componentToDrawableCache = ConcurrentHashMap<String, Map<String, String>>()

    fun getInstalledIconPacks(): List<IconPackInfo> {
        val pm = context.packageManager
        val actions = listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.anddoes.launcher.THEME",
            "com.teslacoilsw.launcher.THEME"
        )
        val seen = LinkedHashMap<String, IconPackInfo>()
        for (action in actions) {
            val resolved = runCatching {
                pm.queryIntentActivities(Intent(action), PackageManager.MATCH_DEFAULT_ONLY)
            }.getOrDefault(emptyList())
            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == context.packageName || seen.containsKey(pkg)) continue
                val label = ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
                seen[pkg] = IconPackInfo(packageName = pkg, label = label)
            }
        }
        return seen.values.sortedBy { it.label.lowercase() }
    }

    suspend fun getComponentMap(iconPackPackage: String): Map<String, String> =
        componentToDrawableCache[iconPackPackage] ?: withContext(Dispatchers.IO) {
            val parsed = parseAppFilter(iconPackPackage)
            componentToDrawableCache[iconPackPackage] = parsed
            parsed
        }

    suspend fun loadDrawableForApp(
        iconPackPackage: String,
        packageName: String,
        activityName: String
    ): Drawable? {
        val map = getComponentMap(iconPackPackage)
        val fullKey = "ComponentInfo{$packageName/$activityName}"
        val drawableName = map[fullKey]
            ?: map.entries.firstOrNull { it.key.startsWith("ComponentInfo{$packageName/") }?.value
            ?: return null
        return loadDrawableByName(iconPackPackage, drawableName)
    }

    fun loadDrawableByName(iconPackPackage: String, drawableName: String): Drawable? {
        return runCatching {
            val packRes = context.packageManager.getResourcesForApplication(iconPackPackage)
            val id = packRes.getIdentifier(drawableName, "drawable", iconPackPackage)
            if (id != 0) ResourcesCompat.getDrawable(packRes, id, null) else null
        }.getOrNull()
    }

    suspend fun listSampleDrawables(iconPackPackage: String, limit: Int = 120): List<String> {
        val map = getComponentMap(iconPackPackage)
        return map.values.distinct().sorted().take(limit)
    }

    private fun parseAppFilter(iconPackPackage: String): Map<String, String> {
        val result = HashMap<String, String>(512)
        val packRes: Resources = runCatching {
            context.packageManager.getResourcesForApplication(iconPackPackage)
        }.getOrNull() ?: return result

        // Try res/xml/appfilter.xml first, then assets/appfilter.xml
        val xmlId = packRes.getIdentifier("appfilter", "xml", iconPackPackage)
        if (xmlId != 0) {
            runCatching {
                packRes.getXml(xmlId).use { parser ->
                    readAppFilterEntries(parser, result)
                }
            }
            if (result.isNotEmpty()) return result
        }

        runCatching {
            packRes.assets.open("appfilter.xml").use { input ->
                val factory = XmlPullParserFactory.newInstance().apply {
                    isNamespaceAware = false
                    runCatching { setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
                }
                val parser = factory.newPullParser()
                parser.setInput(input, "UTF-8")
                readAppFilterEntries(parser, result)
            }
        }
        return result
    }

    private fun readAppFilterEntries(parser: XmlPullParser, out: MutableMap<String, String>) {
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "item") {
                val component = parser.getAttributeValue(null, "component")
                val drawable = parser.getAttributeValue(null, "drawable")
                if (!component.isNullOrBlank() && !drawable.isNullOrBlank()) {
                    out[component] = drawable
                }
            }
            event = parser.next()
        }
    }
}
