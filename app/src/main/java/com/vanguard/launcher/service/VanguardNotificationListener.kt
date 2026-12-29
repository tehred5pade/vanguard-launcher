package com.vanguard.launcher.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class NotificationPreview(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val postTime: Long
)

class VanguardNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
        refreshNotifications()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isConnected.value = false
        _badges.value = emptyMap()
        _previews.value = emptyMap()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshNotifications()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshNotifications()
    }

    private fun refreshNotifications() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        val counts = HashMap<String, Int>(active.size)
        val previewMap = HashMap<String, MutableList<NotificationPreview>>()

        for (sbn in active) {
            val n = sbn.notification ?: continue
            // Skip group summary duplicates and low-priority silent foreground services
            val isGroupSummary = (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0
            val isOngoing = sbn.isOngoing
            if (isGroupSummary || isOngoing) continue

            val pkg = sbn.packageName ?: continue
            counts[pkg] = (counts[pkg] ?: 0) + 1

            val extras = n.extras
            val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            if (title.isNotBlank() || text.isNotBlank()) {
                val list = previewMap.getOrPut(pkg) { mutableListOf() }
                if (list.size < 3) {
                    list += NotificationPreview(
                        key = sbn.key,
                        packageName = pkg,
                        title = title,
                        text = text,
                        postTime = sbn.postTime
                    )
                }
            }
        }
        _badges.value = counts
        _previews.value = previewMap
    }

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _badges = MutableStateFlow<Map<String, Int>>(emptyMap())
        val badges: StateFlow<Map<String, Int>> = _badges.asStateFlow()

        private val _previews = MutableStateFlow<Map<String, List<NotificationPreview>>>(emptyMap())
        val previews: StateFlow<Map<String, List<NotificationPreview>>> = _previews.asStateFlow()

        fun isPermissionGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val target = ComponentName(context, VanguardNotificationListener::class.java).flattenToString()
            return flat.split(":").any { it.equals(target, ignoreCase = true) }
        }
    }
}
