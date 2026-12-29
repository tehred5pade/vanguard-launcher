package com.vanguard.launcher.domain.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import kotlin.math.ceil

/**
 * Custom AppWidgetHostView that enforces rounded corners via hardware ViewOutlineProvider.
 */
class VanguardAppWidgetHostView(context: Context) : AppWidgetHostView(context) {

    private var cornerRadiusPx: Float = 0f

    fun setCornerRadiusPx(radiusPx: Float) {
        if (cornerRadiusPx == radiusPx) return
        cornerRadiusPx = radiusPx.coerceAtLeast(0f)
        if (cornerRadiusPx > 0f) {
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, cornerRadiusPx)
                }
            }
        } else {
            clipToOutline = false
            outlineProvider = ViewOutlineProvider.BACKGROUND
        }
        invalidateOutline()
    }
}

class VanguardWidgetHost(context: Context) : AppWidgetHost(context.applicationContext, HOST_ID) {

    val appWidgetManager: AppWidgetManager = AppWidgetManager.getInstance(context.applicationContext)

    override fun onCreateView(
        context: Context,
        appWidgetId: Int,
        appWidget: AppWidgetProviderInfo?
    ): AppWidgetHostView {
        return VanguardAppWidgetHostView(context)
    }

    fun getInstalledProviders(): List<AppWidgetProviderInfo> {
        return runCatching { appWidgetManager.installedProviders }
            .getOrDefault(emptyList())
    }

    fun getWidgetInfo(appWidgetId: Int): AppWidgetProviderInfo? {
        if (appWidgetId < 0) return null
        return runCatching { appWidgetManager.getAppWidgetInfo(appWidgetId) }.getOrNull()
    }

    fun computeDefaultSpans(
        info: AppWidgetProviderInfo,
        columns: Int,
        rows: Int,
        density: Float
    ): Pair<Int, Int> {
        val minWdp = info.minWidth / density.coerceAtLeast(1f)
        val minHdp = info.minHeight / density.coerceAtLeast(1f)
        val spanX = ceil((minWdp + 30f) / 70f).toInt().coerceIn(1, columns)
        val spanY = ceil((minHdp + 30f) / 70f).toInt().coerceIn(1, rows)
        return spanX to spanY
    }

    fun computeMinSpans(
        info: AppWidgetProviderInfo?,
        columns: Int,
        rows: Int,
        density: Float,
        removeSizeLimit: Boolean
    ): Pair<Int, Int> {
        if (removeSizeLimit || info == null) return 1 to 1
        val minW = (if (info.minResizeWidth > 0) info.minResizeWidth else info.minWidth) / density.coerceAtLeast(1f)
        val minH = (if (info.minResizeHeight > 0) info.minResizeHeight else info.minHeight) / density.coerceAtLeast(1f)
        val spanX = ceil((minW + 30f) / 70f).toInt().coerceIn(1, columns)
        val spanY = ceil((minH + 30f) / 70f).toInt().coerceIn(1, rows)
        return spanX to spanY
    }

    fun isWidgetResizable(info: AppWidgetProviderInfo?, enforceWidgetResizing: Boolean): Boolean {
        if (enforceWidgetResizing) return true
        if (info == null) return false
        return info.resizeMode != AppWidgetProviderInfo.RESIZE_NONE
    }

    companion object {
        const val HOST_ID = 0x56474401
    }
}
