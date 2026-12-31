package com.vanguard.launcher.domain.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Outline
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.SizeF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.widget.RemoteViews
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Lawnchair/Launcher3-inspired AppWidgetHostView:
 * 1. Hardware-clipped rounded corners via ViewOutlineProvider.
 * 2. Unified touch-and-hold (~400ms) that seamlessly hands off into IMMEDIATE drag-to-move
 *    using screen-space rawX/rawY coordinates (zero lost MotionEvent stream!), then triggers
 *    the Resize Frame on drop/release just like Lawnchair.
 * 3. Defers RemoteViews updates while dragging/resizing (Launcher3 pattern) so widgets never
 *    stutter or jump mid-gesture.
 * 4. Multi-orientation responsive sizing (passes both portrait & landscape SizeF options on
 *    Android 12+, matching Lawnchair's WidgetSizes) + smooth uniform scaleToFit when needed.
 */
class VanguardAppWidgetHostView(context: Context) : AppWidgetHostView(context) {

    private var cornerRadiusPx: Float = 0f
    private val touchSlop: Int = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressTimeoutMs: Long =
        ViewConfiguration.getLongPressTimeout().toLong().coerceIn(350L, 450L)

    private var downLocalX: Float = 0f
    private var downLocalY: Float = 0f
    private var downRawX: Float = 0f
    private var downRawY: Float = 0f
    private var hasPerformedLongPress: Boolean = false
    private var hasMovedDuringDrag: Boolean = false
    private var pendingLongPress: Runnable? = null

    // Lawnchair-style RemoteViews deferral during active drag/resize
    private var deferUpdatesUntilMs: Long = 0L
    private var lastRemoteViews: RemoteViews? = null
    private var reapplyDeferredOnResume: Boolean = false

    // Last sent responsive size key to avoid redundant IPC calls on every recomposition
    private var lastSentSizesKey: String? = null

    var onWidgetLongPressStart: ((rawX: Float, rawY: Float) -> Unit)? = null
    var onWidgetDragMove: ((dx: Float, dy: Float, rawX: Float, rawY: Float) -> Unit)? = null
    var onWidgetDragEnd: ((didMove: Boolean, canceled: Boolean) -> Unit)? = null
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

    fun beginDeferringUpdates(durationMs: Long = 1000L) {
        deferUpdatesUntilMs = SystemClock.uptimeMillis() + durationMs
    }

    fun endDeferringUpdates() {
        deferUpdatesUntilMs = 0L
        if (reapplyDeferredOnResume) {
            reapplyDeferredOnResume = false
            lastRemoteViews?.let { super.updateAppWidget(it) }
        }
    }

    override fun updateAppWidget(remoteViews: RemoteViews?) {
        lastRemoteViews = remoteViews
        if (SystemClock.uptimeMillis() < deferUpdatesUntilMs) {
            reapplyDeferredOnResume = true
            return
        }
        reapplyDeferredOnResume = false
        super.updateAppWidget(remoteViews)
    }

    /**
     * Sends responsive portrait + landscape widget size ranges (matching Lawnchair's WidgetSizes)
     * so widgets adapt smoothly on rotation without getting squished or clipped.
     */
    fun updateResponsiveSizes(
        portraitWidthDp: Float,
        portraitHeightDp: Float,
        landscapeWidthDp: Float,
        landscapeHeightDp: Float,
        currentWidthDp: Float,
        currentHeightDp: Float
    ) {
        val pW = portraitWidthDp.coerceAtLeast(24f)
        val pH = portraitHeightDp.coerceAtLeast(24f)
        val lW = landscapeWidthDp.coerceAtLeast(24f)
        val lH = landscapeHeightDp.coerceAtLeast(24f)
        val cW = currentWidthDp.coerceAtLeast(24f)
        val cH = currentHeightDp.coerceAtLeast(24f)

        val key = "${pW.toInt()}x${pH.toInt()}|${lW.toInt()}x${lH.toInt()}|${cW.toInt()}x${cH.toInt()}"
        if (key == lastSentSizesKey) return
        lastSentSizesKey = key

        val minW = min(pW, lW).toInt()
        val maxW = max(pW, lW).toInt()
        val minH = min(pH, lH).toInt()
        val maxH = max(pH, lH).toInt()

        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, minW)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, minH)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, maxW)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, maxH)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val sizes = arrayListOf(SizeF(cW, cH))
            if (abs(pW - cW) > 2f || abs(pH - cH) > 2f) {
                sizes.add(SizeF(pW, pH))
            }
            if (abs(lW - cW) > 2f || abs(lH - cH) > 2f) {
                sizes.add(SizeF(lW, lH))
            }
            runCatching { updateAppWidgetSize(options, sizes) }
        } else {
            @Suppress("DEPRECATION")
            runCatching { updateAppWidgetSize(options, minW, minH, maxW, maxH) }
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (interceptAllTouchesForEdit) {
            cancelPendingLongPress()
            return true
        }

        if (hasPerformedLongPress) {
            return true
        }

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downLocalX = ev.x
                downLocalY = ev.y
                downRawX = ev.rawX
                downRawY = ev.rawY
                hasPerformedLongPress = false
                hasMovedDuringDrag = false
                scheduleLongPress()
            }
            MotionEvent.ACTION_MOVE -> {
                if (hypot((ev.x - downLocalX).toDouble(), (ev.y - downLocalY).toDouble()) > touchSlop) {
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
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!hasMovedDuringDrag && hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                        hasMovedDuringDrag = true
                    }
                    if (hasMovedDuringDrag) {
                        onWidgetDragMove?.invoke(dx, dy, event.rawX, event.rawY)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val moved = hasMovedDuringDrag
                    hasPerformedLongPress = false
                    hasMovedDuringDrag = false
                    endDeferringUpdates()
                    parent?.requestDisallowInterceptTouchEvent(false)
                    onWidgetDragEnd?.invoke(moved, false)
                }
                MotionEvent.ACTION_CANCEL -> {
                    val moved = hasMovedDuringDrag
                    hasPerformedLongPress = false
                    hasMovedDuringDrag = false
                    endDeferringUpdates()
                    parent?.requestDisallowInterceptTouchEvent(false)
                    onWidgetDragEnd?.invoke(moved, true)
                }
            }
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDetachedFromWindow() {
        cancelPendingLongPress()
        if (hasPerformedLongPress) {
            hasPerformedLongPress = false
            hasMovedDuringDrag = false
            endDeferringUpdates()
            onWidgetDragEnd?.invoke(false, true)
        }
        super.onDetachedFromWindow()
    }

    private fun scheduleLongPress() {
        cancelPendingLongPress()
        val runnable = Runnable {
            hasPerformedLongPress = true
            hasMovedDuringDrag = false
            beginDeferringUpdates(5000L)
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            parent?.requestDisallowInterceptTouchEvent(true)
            onWidgetLongPressStart?.invoke(downRawX, downRawY)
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
