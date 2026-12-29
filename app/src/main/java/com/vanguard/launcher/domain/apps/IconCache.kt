package com.vanguard.launcher.domain.apps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.vanguard.launcher.data.model.CustomIconOverride
import com.vanguard.launcher.data.model.InstalledApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Memory-bounded LRU icon cache rendering icons off the main thread.
 * Resolution order:
 * 1. Per-app custom image file override
 * 2. Per-app custom icon-pack drawable override
 * 3. Active global icon pack
 * 4. Android 13+ Material You monochrome themed icon (when enabled)
 * 5. Standard LauncherActivityInfo icon
 */
class IconCache(
    private val context: Context,
    private val appRepository: AppRepository,
    private val iconPackManager: IconPackManager
) {
    private val maxKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 8L).toInt().coerceIn(8192, 65536)

    private val cache = object : LruCache<String, ImageBitmap>(maxKb) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return ((value.width * value.height * 4) / 1024).coerceAtLeast(1)
        }
    }

    fun clear() {
        cache.evictAll()
    }

    suspend fun getIcon(
        app: InstalledApp,
        iconPackPackage: String?,
        monochromeEnabled: Boolean,
        monochromeFgArgb: Int,
        monochromeBgArgb: Int,
        override: CustomIconOverride?,
        iconPx: Int = 160
    ): ImageBitmap? {
        val cacheKey = buildString {
            append(app.componentKey)
            append('|').append(iconPackPackage.orEmpty())
            append('|').append(monochromeEnabled)
            if (monochromeEnabled) {
                append('|').append(monochromeFgArgb).append('|').append(monochromeBgArgb)
            }
            if (override != null) {
                append('|').append(override.iconPackPackage.orEmpty())
                append('|').append(override.drawableName.orEmpty())
                append('|').append(override.customImageFileName.orEmpty())
            }
        }
        cache.get(cacheKey)?.let { return it }

        val bitmap = withContext(Dispatchers.Default) {
            renderIconBitmap(
                app = app,
                iconPackPackage = iconPackPackage,
                monochromeEnabled = monochromeEnabled,
                monochromeFgArgb = monochromeFgArgb,
                monochromeBgArgb = monochromeBgArgb,
                override = override,
                iconPx = iconPx.coerceIn(64, 256)
            )
        } ?: return null

        val imageBitmap = bitmap.asImageBitmap()
        cache.put(cacheKey, imageBitmap)
        return imageBitmap
    }

    private suspend fun renderIconBitmap(
        app: InstalledApp,
        iconPackPackage: String?,
        monochromeEnabled: Boolean,
        monochromeFgArgb: Int,
        monochromeBgArgb: Int,
        override: CustomIconOverride?,
        iconPx: Int
    ): Bitmap? {
        // 1. Per-app custom image file
        if (!override?.customImageFileName.isNullOrBlank()) {
            val file = File(File(context.filesDir, "custom_icons"), override!!.customImageFileName!!)
            if (file.exists() && file.canonicalPath.startsWith(File(context.filesDir, "custom_icons").canonicalPath)) {
                val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                if (decoded != null) {
                    return Bitmap.createScaledBitmap(decoded, iconPx, iconPx, true)
                }
            }
        }

        // 2. Per-app icon-pack override
        if (!override?.iconPackPackage.isNullOrBlank() && !override?.drawableName.isNullOrBlank()) {
            val drawable = iconPackManager.loadDrawableByName(override!!.iconPackPackage!!, override.drawableName!!)
            if (drawable != null) return drawableToBitmap(drawable, iconPx)
        }

        // 3. Global active icon pack
        if (!iconPackPackage.isNullOrBlank()) {
            val drawable = iconPackManager.loadDrawableForApp(iconPackPackage, app.packageName, app.activityName)
            if (drawable != null) return drawableToBitmap(drawable, iconPx)
        }

        // 4. LauncherActivityInfo icon (with optional Material You monochrome tinting on API 33+)
        val info = appRepository.getActivityInfo(app.componentKey)
        val rawDrawable = runCatching {
            info?.getBadgedIcon(0)
                ?: context.packageManager.getApplicationIcon(app.packageName)
        }.getOrNull() ?: return null

        if (monochromeEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && rawDrawable is AdaptiveIconDrawable) {
            val mono = rawDrawable.monochrome
            if (mono != null) {
                return renderMonochromeBitmap(mono, monochromeFgArgb, monochromeBgArgb, iconPx)
            }
        }

        return drawableToBitmap(rawDrawable, iconPx)
    }

    private fun renderMonochromeBitmap(
        monochrome: Drawable,
        fgArgb: Int,
        bgArgb: Int,
        size: Int
    ): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(bgArgb)
        val copy = monochrome.constantState?.newDrawable()?.mutate() ?: monochrome.mutate()
        copy.colorFilter = PorterDuffColorFilter(fgArgb, PorterDuff.Mode.SRC_IN)
        val inset = (size * 0.12f).toInt()
        copy.setBounds(inset, inset, size - inset, size - inset)
        copy.draw(canvas)
        return out
    }

    private fun drawableToBitmap(drawable: Drawable, size: Int): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return out
    }

    /**
     * Securely imports a custom icon image from SAF into app-private storage, scaled down to
     * prevent oversized bitmap memory bloat.
     */
    suspend fun importCustomIconImage(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "custom_icons").apply { mkdirs() }
            val input = context.contentResolver.openInputStream(uri)
                ?: error("Could not read selected image.")
            val decoded = input.use { BitmapFactory.decodeStream(it) }
                ?: error("Selected file is not a valid image.")
            val scaled = Bitmap.createScaledBitmap(decoded, 192, 192, true)
            val fileName = "icon_${UUID.randomUUID()}.png"
            val target = File(dir, fileName)
            target.outputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            if (scaled !== decoded) decoded.recycle()
            scaled.recycle()
            clear()
            fileName
        }
    }
}
