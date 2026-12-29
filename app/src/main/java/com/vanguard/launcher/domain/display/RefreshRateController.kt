package com.vanguard.launcher.domain.display

import android.app.Activity
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import com.vanguard.launcher.data.model.RefreshRateMode
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure value representation of an Android Display.Mode for unit-testable refresh rate selection.
 */
data class DisplayModeSpec(
    val modeId: Int,
    val physicalWidth: Int,
    val physicalHeight: Int,
    val refreshRate: Float
)

/**
 * Pure selection logic for Vanguard Launcher's FPS modes:
 * - Always preserves the display's active physical resolution.
 * - FORCED_60: closest mode to 60 Hz.
 * - FORCED_120: 120 Hz (or closest supported mode <= 120 Hz if 120 Hz isn't listed).
 * - PEAK: maximum supported refresh rate on the display.
 * - ADAPTIVE_IDLE_LOWEST: lowest supported refresh rate when launcher pixels are static,
 *   instantly boosting to peak refresh rate while launcher pixels/interactions update.
 */
object RefreshRateSelector {

    fun filterMatchingResolution(
        modes: List<DisplayModeSpec>,
        activeWidth: Int,
        activeHeight: Int
    ): List<DisplayModeSpec> {
        val exact = modes.filter { it.physicalWidth == activeWidth && it.physicalHeight == activeHeight }
        return exact.ifEmpty { modes }
    }

    fun selectMode(
        modes: List<DisplayModeSpec>,
        activeWidth: Int,
        activeHeight: Int,
        refreshRateMode: RefreshRateMode,
        isLauncherActive: Boolean
    ): DisplayModeSpec? {
        if (refreshRateMode == RefreshRateMode.SYSTEM_DEFAULT) return null
        val candidates = filterMatchingResolution(modes, activeWidth, activeHeight)
        if (candidates.isEmpty()) return null

        return when (refreshRateMode) {
            RefreshRateMode.SYSTEM_DEFAULT -> null
            RefreshRateMode.FORCED_60 -> {
                candidates.minByOrNull { abs(it.refreshRate - 60f) }
            }
            RefreshRateMode.FORCED_120 -> {
                val near120 = candidates.minByOrNull { abs(it.refreshRate - 120f) }
                if (near120 != null && abs(near120.refreshRate - 120f) <= 2f) {
                    near120
                } else {
                    candidates.filter { it.refreshRate <= 121f }.maxByOrNull { it.refreshRate }
                        ?: candidates.maxByOrNull { it.refreshRate }
                }
            }
            RefreshRateMode.PEAK -> {
                candidates.maxByOrNull { it.refreshRate }
            }
            RefreshRateMode.ADAPTIVE_IDLE_LOWEST -> {
                if (isLauncherActive) {
                    candidates.maxByOrNull { it.refreshRate }
                } else {
                    candidates.minByOrNull { it.refreshRate }
                }
            }
        }
    }

    fun minAndMaxHz(
        modes: List<DisplayModeSpec>,
        activeWidth: Int,
        activeHeight: Int
    ): Pair<Int, Int>? {
        val candidates = filterMatchingResolution(modes, activeWidth, activeHeight)
        if (candidates.isEmpty()) return null
        val minHz = candidates.minOf { it.refreshRate }.roundToInt()
        val maxHz = candidates.maxOf { it.refreshRate }.roundToInt()
        return minHz to maxHz
    }
}

/**
 * Manages refresh rate for BOTH the Activity window and any active overlay Dialog window
 * (App Drawer / Folder), ensuring 120Hz/Peak scrolling works seamlessly inside the drawer
 * while system Status Bar ticks in SystemUI's separate window never trigger FPS boosts.
 */
class RefreshRateController(private val activity: Activity) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentMode: RefreshRateMode = RefreshRateMode.ADAPTIVE_IDLE_LOWEST
    private var isLauncherActive: Boolean = false
    private var lastAppliedModeId: Int = -1
    private var lastAppliedRate: Float = -1f
    private var attachedView: View? = null
    private var overlayWindow: Window? = null
    private var overlayView: View? = null
    private var suppressNextDrawCallback: Boolean = false

    private val idleDropRunnable = Runnable {
        if (currentMode == RefreshRateMode.ADAPTIVE_IDLE_LOWEST && isLauncherActive) {
            isLauncherActive = false
            applyToAllWindows()
        }
    }

    private val contentDrawListener = ViewTreeObserver.OnDrawListener {
        if (suppressNextDrawCallback) {
            suppressNextDrawCallback = false
            return@OnDrawListener
        }
        if (currentMode == RefreshRateMode.ADAPTIVE_IDLE_LOWEST) {
            notifyLauncherActivity()
        }
    }

    fun attachToContentView(contentView: View) {
        detachContentView()
        attachedView = contentView
        contentView.viewTreeObserver.addOnDrawListener(contentDrawListener)
    }

    fun attachOverlayWindow(window: Window) {
        detachOverlayWindow(overlayWindow)
        overlayWindow = window
        val decor = window.decorView
        overlayView = decor
        if (decor.viewTreeObserver.isAlive) {
            decor.viewTreeObserver.addOnDrawListener(contentDrawListener)
        }
        // Boost immediately on drawer/folder open so opening & scrolling starts at peak Hz!
        if (currentMode == RefreshRateMode.ADAPTIVE_IDLE_LOWEST) {
            isLauncherActive = true
            mainHandler.removeCallbacks(idleDropRunnable)
            mainHandler.postDelayed(idleDropRunnable, IDLE_DROP_DELAY_MS)
        }
        applyToWindow(window, force = true)
    }

    fun detachOverlayWindow(window: Window?) {
        if (window != null && window !== overlayWindow) return
        overlayView?.let { v ->
            if (v.viewTreeObserver.isAlive) {
                v.viewTreeObserver.removeOnDrawListener(contentDrawListener)
            }
        }
        overlayView = null
        overlayWindow = null
    }

    private fun detachContentView() {
        attachedView?.let { v ->
            if (v.viewTreeObserver.isAlive) {
                v.viewTreeObserver.removeOnDrawListener(contentDrawListener)
            }
        }
        attachedView = null
    }

    fun detach() {
        mainHandler.removeCallbacks(idleDropRunnable)
        detachOverlayWindow(overlayWindow)
        detachContentView()
    }

    fun setRefreshRateMode(mode: RefreshRateMode) {
        currentMode = mode
        mainHandler.removeCallbacks(idleDropRunnable)
        isLauncherActive = false
        lastAppliedModeId = -1
        lastAppliedRate = -1f
        applyToAllWindows(force = true)
    }

    /**
     * Called on launcher/drawer touches and content draws.
     * Instantly boosts BOTH Activity and active Dialog overlay to peak Hz, and drops back
     * to the lowest supported Hz after 450ms of stillness.
     */
    fun notifyLauncherActivity() {
        if (currentMode != RefreshRateMode.ADAPTIVE_IDLE_LOWEST) return
        mainHandler.removeCallbacks(idleDropRunnable)
        if (!isLauncherActive) {
            isLauncherActive = true
            applyToAllWindows()
        }
        mainHandler.postDelayed(idleDropRunnable, IDLE_DROP_DELAY_MS)
    }

    private fun applyToAllWindows(force: Boolean = false) {
        applyToWindow(activity.window, force = force)
        overlayWindow?.let { applyToWindow(it, force = force) }
    }

    private fun applyToWindow(window: Window?, force: Boolean = false) {
        if (window == null) return
        val display = getActiveDisplay(activity) ?: return
        val active = display.mode ?: return
        val specs = display.supportedModes.map {
            DisplayModeSpec(
                modeId = it.modeId,
                physicalWidth = it.physicalWidth,
                physicalHeight = it.physicalHeight,
                refreshRate = it.refreshRate
            )
        }

        val chosen = RefreshRateSelector.selectMode(
            modes = specs,
            activeWidth = active.physicalWidth,
            activeHeight = active.physicalHeight,
            refreshRateMode = currentMode,
            isLauncherActive = isLauncherActive
        )

        val targetModeId = chosen?.modeId ?: 0
        val targetRate = chosen?.refreshRate ?: 0f

        if (!force && window === activity.window && targetModeId == lastAppliedModeId && targetRate == lastAppliedRate) {
            return
        }

        runCatching {
            val lp = window.attributes
            if (lp.preferredDisplayModeId != targetModeId || lp.preferredRefreshRate != targetRate) {
                suppressNextDrawCallback = true
                lp.preferredDisplayModeId = targetModeId
                lp.preferredRefreshRate = targetRate
                window.attributes = lp
            }
            if (window === activity.window) {
                lastAppliedModeId = targetModeId
                lastAppliedRate = targetRate
            }
        }
    }

    companion object {
        private const val IDLE_DROP_DELAY_MS = 450L

        fun getActiveDisplay(activity: Activity): Display? {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching { activity.display }.getOrNull()
            } else {
                @Suppress("DEPRECATION")
                runCatching { activity.windowManager.defaultDisplay }.getOrNull()
            }
        }

        fun getPanelRangeSummary(activity: Activity): String {
            val display = getActiveDisplay(activity) ?: return "Hardware range unavailable"
            val active = display.mode ?: return "Hardware range unavailable"
            val specs = display.supportedModes.map {
                DisplayModeSpec(it.modeId, it.physicalWidth, it.physicalHeight, it.refreshRate)
            }
            val (minHz, maxHz) = RefreshRateSelector.minAndMaxHz(
                specs,
                active.physicalWidth,
                active.physicalHeight
            ) ?: return "Hardware range unavailable"
            return if (minHz == maxHz) {
                "Detected display: ${maxHz} Hz"
            } else {
                "Detected display range: ${minHz} Hz – ${maxHz} Hz"
            }
        }
    }
}
