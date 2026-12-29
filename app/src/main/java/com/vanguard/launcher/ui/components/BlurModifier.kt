package com.vanguard.launcher.ui.components

import android.graphics.Color as AndroidColor
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.Gravity
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.vanguard.launcher.domain.display.RefreshRateController

/**
 * Full-screen edge-to-edge Dialog overlay optimized for 120fps scrolling:
 * - Uses a SINGLE SurfaceFlinger `FLAG_BLUR_BEHIND` + `blurBehindRadius` hardware pass (no
 *   redundant `setBackgroundBlurRadius` double-blur!) to smoothly blur BOTH the live/static
 *   system wallpaper and home screen icons/widgets behind the drawer or folder.
 * - Registers the Dialog window with `RefreshRateController` so Forced 120fps / Peak / Adaptive
 *   refresh rate modes apply directly to the App Drawer and Folder windows!
 * - Pins the Dialog strictly to full display bounds (including display cutout area) so content
 *   at the bottom edge is never shifted off-screen.
 */
@Composable
fun BlurredWallpaperOverlayDialog(
    blurIntensityPercent: Int,
    refreshRateController: RefreshRateController? = null,
    showStatusBar: Boolean = true,
    darkStatusBar: Boolean = false,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window

        SideEffect {
            if (dialogWindow != null) {
                configureOverlayDialogWindow(
                    window = dialogWindow,
                    blurIntensityPercent = blurIntensityPercent,
                    showStatusBar = showStatusBar,
                    darkStatusBar = darkStatusBar
                )
            }
        }

        DisposableEffect(dialogWindow, blurIntensityPercent, refreshRateController, showStatusBar, darkStatusBar) {
            if (dialogWindow != null) {
                configureOverlayDialogWindow(
                    window = dialogWindow,
                    blurIntensityPercent = blurIntensityPercent,
                    showStatusBar = showStatusBar,
                    darkStatusBar = darkStatusBar
                )
                refreshRateController?.attachOverlayWindow(dialogWindow)
            }
            onDispose {
                refreshRateController?.detachOverlayWindow(dialogWindow)
                if (dialogWindow != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching {
                        dialogWindow.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    }
                }
            }
        }

        content()
    }
}

private fun configureOverlayDialogWindow(
    window: Window,
    blurIntensityPercent: Int,
    showStatusBar: Boolean,
    darkStatusBar: Boolean
) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.setFormat(PixelFormat.TRANSLUCENT)
    window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    window.setDimAmount(0f)
    window.setLayout(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT
    )
    @Suppress("DEPRECATION")
    window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    @Suppress("DEPRECATION")
    window.statusBarColor = AndroidColor.TRANSPARENT
    @Suppress("DEPRECATION")
    window.navigationBarColor = AndroidColor.TRANSPARENT
    window.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))

    runCatching {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (showStatusBar) {
            controller.show(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.statusBars())
        }
        controller.isAppearanceLightStatusBars = darkStatusBar
    }

    val clamped = blurIntensityPercent.coerceIn(0, 100)
    // Single-pass SurfaceFlinger blur radius (capped at 80px for rock-solid 120fps fill-rate)
    val radiusPx = if (clamped > 0) (clamped * 0.8f).toInt().coerceAtLeast(1) else 0

    runCatching {
        val lp = window.attributes
        var changed = false

        if (lp.gravity != (Gravity.TOP or Gravity.START)) {
            lp.gravity = Gravity.TOP or Gravity.START
            changed = true
        }
        val targetCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (lp.layoutInDisplayCutoutMode != targetCutoutMode) {
            lp.layoutInDisplayCutoutMode = targetCutoutMode
            changed = true
        }
        if (lp.dimAmount != 0f) {
            lp.dimAmount = 0f
            changed = true
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (radiusPx > 0) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                if (lp.blurBehindRadius != radiusPx) {
                    lp.blurBehindRadius = radiusPx
                    changed = true
                }
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                if (lp.blurBehindRadius != 0) {
                    lp.blurBehindRadius = 0
                    changed = true
                }
            }
        }

        if (changed) {
            window.attributes = lp
        }
    }
}

/**
 * Fallback RenderEffect blur for Home screen content when system cross-window blur is disabled.
 * Avoids double-blurring when SurfaceFlinger cross-window blur is active.
 */
fun Modifier.vanguardContentBlur(
    blurIntensityPercent: Int,
    crossWindowBlurActive: Boolean = false
): Modifier {
    if (crossWindowBlurActive) return this
    val clamped = blurIntensityPercent.coerceIn(0, 100)
    if (clamped <= 0) return this
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        this.blur(radius = (clamped * 0.24f).dp)
    } else {
        this
    }
}
