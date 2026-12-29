package com.vanguard.launcher.domain.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Outline
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import kotlin.math.abs
import kotlin.math.ceil

/**
 * Custom AppWidgetHostView that:
 * 1. Enforces hardware-clipped rounded corners via ViewOutlineProvider.
 * 2. Intercepts touch-and-hold gestures BEFORE child widget views can swallow them,
 *    triggering Vanguard's interactive draggable widget resize & move frame.
 */
class VanguardAppWidgetHostView(context: Context) : AppWidgetHostView(context) {

    private var cornerRadiusPx: Float = 0f
    private val touchSlop: Int = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressTimeoutMs: Long = ViewConfiguration.getLongPressTimeout().toLong()

    private var downX: Float = 0f
    private var downY: Float = 0f
    private var hasPerformedLongPress: Boolean = false
    private var pendingLongPress: Runnable? = null

    var onWidgetLongPress: (() -> Unit)? = null
    var interceptAllTouchesForEdit: Boolean = false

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

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        // When the widget is already in resize/move mode, let Compose handles own all touches
        if (interceptAllTouchesForEdit) {
            cancelPendingLongPress()
            return true
        }

        if (hasPerformedLongPress) {
            if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                hasPerformedLongPress = false
            }
            return true
        }

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                hasPerformedLongPress = false
                scheduleLongPress()
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(ev.x - downX) > touchSlop || abs(ev.y - downY) > touchSlop) {
                    cancelPendingLongPress()
                }
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL,
            MotionEvent.ACTION_POINTER_DOWN -> {
                cancelPendingLongPress()
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (interceptAllTouchesForEdit) return false
        if (hasPerformedLongPress) {
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                hasPerformedLongPress = false
            }
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDetachedFromWindow() {
        cancelPendingLongPress()
        super.onDetachedFromWindow()
    }

    private fun scheduleLongPress() {
        cancelPendingLongPress()
        val runnable = Runnable {
            hasPerformedLongPress = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            parent?.requestDisallowInterceptTouchEvent(true)
            onWidgetLongPress?.invoke()
        }
        pendingLongPress = runnable
        postDelayed(runnable, longPressTimeoutMs)
    }

    private fun cancelPendingLongPress() {
        pendingLongPress?.let { removeCallbacks(it) }
        pendingLongPress = null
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
