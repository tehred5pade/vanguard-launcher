package com.vanguard.launcher.ui.components

import android.app.Activity
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp

/**
 * Applies hardware window-behind blur on Android 12+ (API 31+) when an overlay such as the
 * App Drawer or Folder is visible, scaled by the user's 0..100 blur intensity slider.
 * On Android 10-11, gracefully relies on translucent tinted scrim alpha.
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
            // Map 0..100% smoothly to 0..120px system blur radius
            (blurIntensityPercent.coerceIn(0, 100) * 1.2f).toInt().coerceAtLeast(1)
        } else {
            0
        }
        if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                if (radiusPx > 0) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.setBackgroundBlurRadius(radiusPx)
                    window.attributes = window.attributes.apply {
                        blurBehindRadius = radiusPx
                    }
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.setBackgroundBlurRadius(0)
                    window.attributes = window.attributes.apply {
                        blurBehindRadius = 0
                    }
                }
            }
        }
        onDispose {
            if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.setBackgroundBlurRadius(0)
                    window.attributes = window.attributes.apply {
                        blurBehindRadius = 0
                    }
                }
            }
        }
    }
}

/**
 * Blurs the home screen content directly behind the App Drawer / Folder overlay on API 31+
 * using Compose's RenderEffect blur so even static/non-wallpaper elements (widgets & icons)
 * blur smoothly according to the user's blur intensity slider!
 */
fun Modifier.vanguardContentBlur(blurIntensityPercent: Int): Modifier {
    val clamped = blurIntensityPercent.coerceIn(0, 100)
    if (clamped <= 0) return this
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        this.blur(radius = (clamped * 0.28f).dp)
    } else {
        this
    }
}
