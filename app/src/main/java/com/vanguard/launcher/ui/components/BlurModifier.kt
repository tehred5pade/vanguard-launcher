package com.vanguard.launcher.ui.components

import android.app.Activity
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

/**
 * Hosts a full-screen edge-to-edge Dialog overlay whose native Android Window applies
 * SurfaceFlinger cross-window blur (`FLAG_BLUR_BEHIND` + `blurBehindRadius`).
 *
 * Why a dedicated Dialog window?
 * On Android 12-15 (API 31+), applying `FLAG_BLUR_BEHIND` to a Dialog window positioned ABOVE
 * the `HOME` activity instructs SurfaceFlinger to Gaussian-blur EVERYTHING behind it — BOTH the
 * live/static system Wallpaper surface AND the home screen icons/widgets — in a single GPU pass!
 *
 * When cross-window blur is unavailable (Android 10-11 or battery-saver blur-off), falls back
 * gracefully while MainActivity blurs home content via Compose RenderEffect.
 */
@Composable
fun BlurredWallpaperOverlayDialog(
    blurIntensityPercent: Int,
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

        DisposableEffect(dialogWindow, blurIntensityPercent) {
            if (dialogWindow != null) {
                configureOverlayDialogWindow(dialogWindow, blurIntensityPercent)
            }
            onDispose {
                if (dialogWindow != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching {
                        dialogWindow.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        dialogWindow.setBackgroundBlurRadius(0)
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
    // Clear Android's default 60% dark dim scrim so user's own color + transparency sliders rule
    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    window.setDimAmount(0f)
    window.setLayout(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT
    )
    window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    window.statusBarColor = AndroidColor.TRANSPARENT
    window.navigationBarColor = AndroidColor.TRANSPARENT

    val clamped = blurIntensityPercent.coerceIn(0, 100)
    // Map 0..100% smoothly to 0..120px hardware blur radius
    val radiusPx = if (clamped > 0) (clamped * 1.2f).toInt().coerceAtLeast(1) else 0

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        runCatching {
            if (radiusPx > 0) {
                // Non-null 1/255 alpha background prevents SurfaceFlinger from culling background blur
                window.setBackgroundDrawable(ColorDrawable(0x01000000))
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.setBackgroundBlurRadius(radiusPx)
                val lp = window.attributes
                lp.blurBehindRadius = radiusPx
                lp.dimAmount = 0f
                window.attributes = lp
            } else {
                window.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.setBackgroundBlurRadius(0)
                val lp = window.attributes
                lp.blurBehindRadius = 0
                lp.dimAmount = 0f
                window.attributes = lp
            }
        }
    } else {
        window.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
    }
}

/**
 * Also configures Activity-level window blur-behind when an overlay is open (belt-and-suspenders
 * support for OEMs where WallpaperWindowToken listens to the Home Activity's blurBehindRadius).
 */
@Composable
fun WindowBackgroundBlurEffect(
    enabled: Boolean,
    blurIntensityPercent: Int
) {
    val view = LocalView.current
    DisposableEffect(enabled, blurIntensityPercent, view) {
        val window = (view.context as? Activity)?.window
        val radiusPx = if (enabled && blurIntensityPercent > 0) {
            (blurIntensityPercent.coerceIn(0, 100) * 1.2f).toInt().coerceAtLeast(1)
        } else {
            0
        }
        if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                if (radiusPx > 0) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.setBackgroundDrawable(ColorDrawable(0x01000000))
                    window.setBackgroundBlurRadius(radiusPx)
                    val lp = window.attributes
                    lp.blurBehindRadius = radiusPx
                    window.attributes = lp
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.setBackgroundBlurRadius(0)
                    window.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
                    val lp = window.attributes
                    lp.blurBehindRadius = 0
                    window.attributes = lp
                }
            }
        }
        onDispose {
            if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.setBackgroundBlurRadius(0)
                    window.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
                    val lp = window.attributes
                    lp.blurBehindRadius = 0
                    window.attributes = lp
                }
            }
        }
    }
}

/**
 * Fallback RenderEffect blur for Home screen content when system cross-window blur is disabled
 * (e.g., Android 10-11 or Battery Saver mode). Avoids double-blurring when SurfaceFlinger
 * cross-window blur is already blurring both wallpaper and home content in hardware.
 */
fun Modifier.vanguardContentBlur(
    blurIntensityPercent: Int,
    crossWindowBlurActive: Boolean = false
): Modifier {
    if (crossWindowBlurActive) return this
    val clamped = blurIntensityPercent.coerceIn(0, 100)
    if (clamped <= 0) return this
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        this.blur(radius = (clamped * 0.28f).dp)
    } else {
        this
    }
}
