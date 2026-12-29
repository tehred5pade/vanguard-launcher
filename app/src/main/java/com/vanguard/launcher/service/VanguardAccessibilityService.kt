package com.vanguard.launcher.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import java.lang.ref.WeakReference

/**
 * Minimal, privacy-preserving AccessibilityService (`canRetrieveWindowContent=false`) used
 * exclusively to execute local launcher gesture actions: Sleep, Recents, Notification Panel,
 * and Quick Settings.
 */
class VanguardAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally no-op: Vanguard does not inspect or store accessibility events.
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instanceRef?.get() === this) {
            instanceRef = null
        }
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var instanceRef: WeakReference<VanguardAccessibilityService>? = null

        fun isConnected(): Boolean = instanceRef?.get() != null

        fun isEnabledInSettings(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val target = ComponentName(context, VanguardAccessibilityService::class.java).flattenToString()
            val shortTarget = ComponentName(context, VanguardAccessibilityService::class.java).flattenToShortString()
            return enabled.split(":").any {
                it.equals(target, ignoreCase = true) || it.equals(shortTarget, ignoreCase = true)
            }
        }

        fun performLockScreen(): Boolean =
            instanceRef?.get()?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) == true

        fun performRecents(): Boolean =
            instanceRef?.get()?.performGlobalAction(GLOBAL_ACTION_RECENTS) == true

        fun performNotifications(): Boolean =
            instanceRef?.get()?.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) == true

        fun performQuickSettings(): Boolean =
            instanceRef?.get()?.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS) == true
    }
}
