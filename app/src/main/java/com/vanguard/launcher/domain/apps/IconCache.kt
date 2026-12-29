package com.vanguard.launcher.domain.apps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.vanguard.launcher.data.model.CustomIconOverride
import com.vanguard.launcher.data.model.IconShape
import com.vanguard.launcher.data.model.InstalledApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * High-performance memory-bounded LRU icon cache optimized for 120fps scrolling:
 * - Synchronous `getCachedIcon()` fast path avoids LaunchedEffect & double-recomposition on scroll
 * - Bakes the user's selected IconShape (Squircle, Circle, Teardrop, Pebble, etc.) ONCE onto the
 *   cached Bitmap off the UI thread, eliminating per-frame GPU path-stencil clipping in Compose!
 * - Supports background `prewarmIcons()` so all drawer icons are ready in RAM before opening drawer
 */
class IconCache(
    private val context: Context,
    private val appRepository: AppRepository,
    private val iconPackManager: IconPackManager
) {
    private val maxKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 8L).toInt().coerceIn(12288, 65536)

    private val cache = object : LruCache<String, ImageBitmap>(maxKb) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return ((value.width * value.height * 4) / 1024).coerceAtLeast(1)
        }
    }

    fun clear() {
        cache.evictAll()
    }

    fun buildCacheKey(
        componentKey: String,
        iconShape: IconShape,
        iconPackPackage: String?,
        monochromeEnabled: Boolean,
        monochromeFgArgb: Int,
        monochromeBgArgb: Int,
        override: CustomIconOverride?
    ): String = buildString(96) {
        append(componentKey)
        append('|').append(iconShape.ordinal)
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

    /**
     * Zero-allocation-friendly synchronous cache lookup for frame-0 Compose rendering.
     */
    fun getCachedIcon(cacheKey: String): ImageBitmap? = cache.get(cacheKey)

    suspend fun getIcon(
        app: InstalledApp,
        iconShape: IconShape,
        iconPackPackage: String?,
        monochromeEnabled: Boolean,
        monochromeFgArgb: Int,
        monochromeBgArgb: Int,
        override: CustomIconOverride?,
        iconPx: Int = 144
    ): ImageBitmap? {
        val cacheKey = buildCacheKey(
            componentKey = app.componentKey,
            iconShape = iconShape,
            iconPackPackage = iconPackPackage,
            monochromeEnabled = monochromeEnabled,
            monochromeFgArgb = monochromeFgArgb,
            monochromeBgArgb = monochromeBgArgb,
            override = override
        )
        cache.get(cacheKey)?.let { return it }

        val bitmap = withContext(Dispatchers.Default) {
            val raw = renderIconBitmap(
                app = app,
                iconPackPackage = iconPackPackage,
                monochromeEnabled = monochromeEnabled,
                monochromeFgArgb = monochromeFgArgb,
                monochromeBgArgb = monochromeBgArgb,
                override = override,
                iconPx = iconPx.coerceIn(64, 224)
            ) ?: return@withContext null
            applyBakedShapeMask(raw, iconShape)
        } ?: return null

        val imageBitmap = bitmap.asImageBitmap()
        cache.put(cacheKey, imageBitmap)
        return imageBitmap
    }

    /**
     * Pre-renders all installed app icons into the LRU cache on a background dispatcher
     * so scrolling the app drawer hits RAM 100% synchronously at 120fps.
     */
    suspend fun prewarmIcons(
        apps: List<InstalledApp>,
        iconShape: IconShape,
        iconPackPackage: String?,
        monochromeEnabled: Boolean,
        monochromeFgArgb: Int,
        monochromeBgArgb: Int,
        customIcons: Map<String, CustomIconOverride>
    ) = withContext(Dispatchers.Default) {
        for (app in apps) {
            val override = customIcons[app.componentKey]
            val key = buildCacheKey(
                componentKey = app.componentKey,
                iconShape = iconShape,
                iconPackPackage = iconPackPackage,
                monochromeEnabled = monochromeEnabled,
                monochromeFgArgb = monochromeFgArgb,
                monochromeBgArgb = monochromeBgArgb,
                override = override
            )
            if (cache.get(key) != null) continue
            runCatching {
                val raw = renderIconBitmap(
                    app = app,
                    iconPackPackage = iconPackPackage,
                    monochromeEnabled = monochromeEnabled,
                    monochromeFgArgb = monochromeFgArgb,
                    monochromeBgArgb = monochromeBgArgb,
                    override = override,
                    iconPx = 144
                )
                if (raw != null) {
                    val masked = applyBakedShapeMask(raw, iconShape)
                    cache.put(key, masked.asImageBitmap())
                }
            }
        }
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

    private fun applyBakedShapeMask(source: Bitmap, shape: IconShape): Bitmap {
        val size = source.width
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val path = buildShapePath(shape, size.toFloat())
        canvas.drawPath(path, maskPaint)
        maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(source, 0f, 0f, maskPaint)
        if (output !== source) {
            source.recycle()
        }
        return output
    }

    private fun buildShapePath(shape: IconShape, size: Float): Path {
        val path = Path()
        val rect = RectF(0f, 0f, size, size)
        when (shape) {
            IconShape.SYSTEM, IconShape.CIRCLE -> {
                path.addOval(rect, Path.Direction.CW)
            }
            IconShape.SQUIRCLE -> {
                val cx = size / 2f
                val cy = size / 2f
                val r = size / 2f
                val n = 4.2
                val steps = 64
                for (i in 0..steps) {
                    val theta = (2.0 * PI * i) / steps
                    val ct = cos(theta)
                    val st = sin(theta)
                    val x = cx + (r * sign(ct) * abs(ct).pow(2.0 / n)).toFloat()
                    val y = cy + (r * sign(st) * abs(st).pow(2.0 / n)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }
            IconShape.ROUNDED_SQUARE -> {
                val rad = size * 0.24f
                path.addRoundRect(rect, rad, rad, Path.Direction.CW)
            }
            IconShape.TEARDROP -> {
                val rHalf = size * 0.5f
                val rCorner = size * 0.14f
                val radii = floatArrayOf(
                    rHalf, rHalf,
                    rHalf, rHalf,
                    rCorner, rCorner,
                    rHalf, rHalf
                )
                path.addRoundRect(rect, radii, Path.Direction.CW)
            }
            IconShape.PEBBLE -> {
                val radii = floatArrayOf(
                    size * 0.44f, size * 0.44f,
                    size * 0.36f, size * 0.36f,
                    size * 0.48f, size * 0.48f,
                    size * 0.36f, size * 0.36f
                )
                path.addRoundRect(rect, radii, Path.Direction.CW)
            }
        }
        return path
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
