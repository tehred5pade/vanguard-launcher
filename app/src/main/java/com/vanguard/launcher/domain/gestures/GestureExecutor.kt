package com.vanguard.launcher.domain.gestures

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.vanguard.launcher.data.model.GestureAction
import com.vanguard.launcher.data.model.GestureBinding
import com.vanguard.launcher.data.model.SleepMode
import com.vanguard.launcher.domain.apps.AppRepository
import com.vanguard.launcher.service.VanguardAccessibilityService
import com.vanguard.launcher.service.VanguardDeviceAdminReceiver

interface GestureHostCallbacks {
    fun onOpenAppDrawer(focusSearch: Boolean)
    fun onEnterScreenTimeoutSleep()
    fun onShowMessage(message: String)
}

/**
 * Dispatches all 10 gesture actions configured in Gestures Settings.
 */
class GestureExecutor(
    private val context: Context,
    private val appRepository: AppRepository
) {
    fun execute(
        binding: GestureBinding,
        sleepMode: SleepMode,
        callbacks: GestureHostCallbacks
    ) {
        when (binding.action) {
            GestureAction.DO_NOTHING -> Unit
            GestureAction.SLEEP -> performSleep(sleepMode, callbacks)
            GestureAction.OPEN_RECENTS -> {
                if (!VanguardAccessibilityService.performRecents()) {
                    callbacks.onShowMessage("Enable Vanguard Gestures in Accessibility settings to open Recents.")
                }
            }
            GestureAction.OPEN_NOTIFICATION_PANEL -> {
                if (!VanguardAccessibilityService.performNotifications()) {
                    if (!expandStatusBarFallback("expandNotificationsPanel")) {
                        callbacks.onShowMessage("Enable Vanguard Gestures in Accessibility settings to pull down notifications.")
                    }
                }
            }
            GestureAction.OPEN_QUICK_SETTINGS -> {
                if (!VanguardAccessibilityService.performQuickSettings()) {
                    if (!expandStatusBarFallback("expandSettingsPanel")) {
                        callbacks.onShowMessage("Enable Vanguard Gestures in Accessibility settings to open Quick Settings.")
                    }
                }
            }
            GestureAction.OPEN_APP_DRAWER -> callbacks.onOpenAppDrawer(focusSearch = false)
            GestureAction.OPEN_APP_SEARCH -> callbacks.onOpenAppDrawer(focusSearch = true)
            GestureAction.OPEN_SEARCH -> launchSystemSearch(callbacks)
            GestureAction.OPEN_APP -> {
                val key = binding.targetComponent
                if (key.isNullOrBlank() || !appRepository.launchByComponentKey(key)) {
                    callbacks.onShowMessage("Target app not configured or uninstalled.")
                }
            }
            GestureAction.OPEN_ASSISTANT -> launchAssistant(callbacks)
        }
    }

    private fun performSleep(sleepMode: SleepMode, callbacks: GestureHostCallbacks) {
        when (sleepMode) {
            SleepMode.AUTOMATIC -> {
                if (VanguardAccessibilityService.performLockScreen()) return
                if (VanguardDeviceAdminReceiver.lockNow(context)) return
                callbacks.onEnterScreenTimeoutSleep()
            }
            SleepMode.ACCESSIBILITY -> {
                if (!VanguardAccessibilityService.performLockScreen()) {
                    callbacks.onShowMessage("Enable Vanguard Gestures in Accessibility settings for Accessibility sleep.")
                }
            }
            SleepMode.DEVICE_ADMIN -> {
                if (!VanguardDeviceAdminReceiver.lockNow(context)) {
                    callbacks.onShowMessage("Activate Vanguard Screen Lock in Device Admin settings.")
                }
            }
            SleepMode.SCREEN_TIMEOUT -> {
                callbacks.onEnterScreenTimeoutSleep()
            }
        }
    }

    @SuppressLint("WrongConstant", "PrivateApi")
    private fun expandStatusBarFallback(methodName: String): Boolean {
        return runCatching {
            val sbService = context.getSystemService("statusbar") ?: return false
            val sbClass = Class.forName("android.app.StatusBarManager")
            val method = sbClass.getMethod(methodName)
            method.invoke(sbService)
            true
        }.getOrDefault(false)
    }

    private fun launchSystemSearch(callbacks: GestureHostCallbacks) {
        val candidates = listOf(
            Intent(Intent.ACTION_WEB_SEARCH).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Intent.ACTION_SEARCH_LONG_PRESS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        for (intent in candidates) {
            if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) {
                return
            }
        }
        // Fall back to Vanguard's own app search if no system search handler responds
        callbacks.onOpenAppDrawer(focusSearch = true)
    }

    private fun launchAssistant(callbacks: GestureHostCallbacks) {
        val candidates = listOf(
            Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Intent.ACTION_ASSIST).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        for (intent in candidates) {
            if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) {
                return
            }
        }
        callbacks.onShowMessage("No digital assistant app is installed on this device.")
    }

    companion object {
        fun openAccessibilitySettings(context: Context) {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }
}
