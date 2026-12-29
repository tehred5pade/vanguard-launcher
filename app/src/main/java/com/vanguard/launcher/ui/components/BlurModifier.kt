package com.vanguard.launcher.ui.components

import android.graphics.Color as AndroidColor
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.os.Build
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
import com.vanguard.launcher.domain.display.RefreshRateController

/**
 * Full-screen edge-to-edge Dialog overlay optimized for 120fps scrolling:
 * - Uses a SINGLE SurfaceFlinger `FLAG_BLUR_BEHIND` + `blurBehindRadius` hardware pass (no
 *   redundant `setBackgroundBlurRadius` double-blur!) to smoothly blur BOTH the live/static
 *   system wallpaper and home screen icons/widgets behind the drawer or folder.
 * - Registers the Dialog window with `RefreshRateController` so Forced 120fps / Peak / Adaptive
 *   refresh rate modes apply directly to the App Drawer and Folder windows!
 */
@Composable
fun BlurredWallpaperOverlayDialog(
    blurIntensityPercent: Int,
    refreshRateController: RefreshRateController? = null,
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
                configureOverlayDialogWindow(dialogWindow, blurIntensityPercent)
            }
        }

        DisposableEffect(dialogWindow, blurIntensityPercent, refreshRateController) {
            if (dialogWindow != null) {
                configureOverlayDialogWindow(dialogWindow, blurIntensityPercent)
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

private fun configureOverlayDialogWindow(window: Window, blurIntensityPercent: Int) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.setFormat(PixelFormat.TRANSLUCENT)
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

    val clamped = blurIntensityPercent.coerceIn(0, 100)
    // Single-pass SurfaceFlinger blur radius (capped at 80px for rock-solid 120fps fill-rate)
    val radiusPx = if (clamped > 0) (clamped * 0.8f).toInt().coerceAtLeast(1) else 0

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        runCatching {
            val lp = window.attributes
            if (radiusPx > 0) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                if (lp.blurBehindRadius != radiusPx || lp.dimAmount != 0f) {
                    lp.blurBehindRadius = radiusPx
                    lp.dimAmount = 0f
                    window.attributes = lp
                }
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                if (lp.blurBehindRadius != 0 || lp.dimAmount != 0f) {
                    lp.blurBehindRadius = 0
                    lp.dimAmount = 0f
                    window.attributes = lp
                }
            }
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
