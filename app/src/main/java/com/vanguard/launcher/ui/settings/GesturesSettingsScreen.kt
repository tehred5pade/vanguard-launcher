package com.vanguard.launcher.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vanguard.launcher.data.model.GestureAction
import com.vanguard.launcher.data.model.GestureBinding
import com.vanguard.launcher.data.model.InstalledApp
import com.vanguard.launcher.data.model.LauncherSettings
import com.vanguard.launcher.data.model.SleepMode
import com.vanguard.launcher.domain.gestures.GestureExecutor
import com.vanguard.launcher.service.VanguardAccessibilityService
import com.vanguard.launcher.service.VanguardDeviceAdminReceiver

private enum class GestureSlot(val title: String) {
    DOUBLE_TAP("Double tap"),
    SWIPE_UP("Swipe up"),
    SWIPE_DOWN("Swipe down"),
    TWO_FINGER_SWIPE_UP("Two-finger swipe up"),
    TWO_FINGER_SWIPE_DOWN("Two-finger swipe down"),
    HOME_BUTTON("Home button"),
    BACK_BUTTON("Back button")
}

/**
 * Matches the user's Gesture Settings screenshots:
 * 7 gestures (Double tap, Swipe up, Swipe down, Two-finger swipe up, Two-finger swipe down,
 * Home button, Back button) + Sleep mode section + 10-action ModalBottomSheet + Open app picker.
 */
@Composable
fun GesturesSettingsScreen(
    settings: LauncherSettings,
    installedApps: List<InstalledApp>,
    onUpdate: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var editingSlot by remember { mutableStateOf<GestureSlot?>(null) }
    var pickingAppForSlot by remember { mutableStateOf<GestureSlot?>(null) }
    var showSleepModeSheet by remember { mutableStateOf(false) }

    val accessibilityEnabled = remember(settings) {
        VanguardAccessibilityService.isEnabledInSettings(context)
    }
    val deviceAdminEnabled = remember(settings) {
        VanguardDeviceAdminReceiver.isAdminActive(context)
    }

    fun bindingFor(slot: GestureSlot): GestureBinding = when (slot) {
        GestureSlot.DOUBLE_TAP -> settings.gestureDoubleTap
        GestureSlot.SWIPE_UP -> settings.gestureSwipeUp
        GestureSlot.SWIPE_DOWN -> settings.gestureSwipeDown
        GestureSlot.TWO_FINGER_SWIPE_UP -> settings.gestureTwoFingerSwipeUp
        GestureSlot.TWO_FINGER_SWIPE_DOWN -> settings.gestureTwoFingerSwipeDown
        GestureSlot.HOME_BUTTON -> settings.gestureHomeButton
        GestureSlot.BACK_BUTTON -> settings.gestureBackButton
    }

    fun saveBinding(slot: GestureSlot, binding: GestureBinding) {
        onUpdate { s ->
            when (slot) {
                GestureSlot.DOUBLE_TAP -> s.copy(gestureDoubleTap = binding)
                GestureSlot.SWIPE_UP -> s.copy(gestureSwipeUp = binding)
                GestureSlot.SWIPE_DOWN -> s.copy(gestureSwipeDown = binding)
                GestureSlot.TWO_FINGER_SWIPE_UP -> s.copy(gestureTwoFingerSwipeUp = binding)
                GestureSlot.TWO_FINGER_SWIPE_DOWN -> s.copy(gestureTwoFingerSwipeDown = binding)
                GestureSlot.HOME_BUTTON -> s.copy(gestureHomeButton = binding)
                GestureSlot.BACK_BUTTON -> s.copy(gestureBackButton = binding)
            }
        }
    }

    SettingsScaffold(title = "Gestures", onBack = onBack) {
        item {
            SettingsCardGroup {
                GestureSlot.entries.forEachIndexed { idx, slot ->
                    SettingsClickRow(
                        title = slot.title,
                        subtitle = bindingFor(slot).summary(),
                        onClick = { editingSlot = slot }
                    )
                    if (idx < GestureSlot.entries.lastIndex) {
                        SettingsDivider()
                    }
                }
            }
        }

        item { SettingsSectionHeader("Sleep mode") }

        item {
            SettingsCardGroup {
                SettingsClickRow(
                    title = "Sleep mode",
                    subtitle = settings.sleepMode.label,
                    onClick = { showSleepModeSheet = true }
                )
            }
        }

        item { SettingsSectionHeader("System permissions for gestures") }

        item {
            SettingsCardGroup {
                SettingsClickRow(
                    title = "Accessibility service",
                    subtitle = if (accessibilityEnabled) {
                        "Enabled · Powers Sleep, Recents, Notifications & Quick Settings (no screen reading)"
                    } else {
                        "Not enabled · Tap to open Accessibility settings"
                    },
                    onClick = { GestureExecutor.openAccessibilitySettings(context) }
                )
                SettingsDivider()
                SettingsClickRow(
                    title = "Device Admin screen lock",
                    subtitle = if (deviceAdminEnabled) {
                        "Active · Available for Device Admin sleep mode"
                    } else {
                        "Inactive · Optional fallback for Sleep mode"
                    },
                    onClick = {
                        runCatching {
                            context.startActivity(VanguardDeviceAdminReceiver.createActivationIntent(context))
                        }
                    }
                )
            }
        }
    }

    val activeSlot = editingSlot
    if (activeSlot != null) {
        val currentBinding = bindingFor(activeSlot)
        SettingsRadioBottomSheet(
            title = activeSlot.title,
            options = GestureAction.entries.map { it to it.label },
            selected = currentBinding.action,
            onSelect = { action ->
                if (action == GestureAction.OPEN_APP) {
                    pickingAppForSlot = activeSlot
                } else {
                    saveBinding(activeSlot, GestureBinding(action = action))
                }
            },
            onDismiss = { editingSlot = null }
        )
    }

    val appSlot = pickingAppForSlot
    if (appSlot != null) {
        AlertDialog(
            onDismissRequest = { pickingAppForSlot = null },
            title = { Text("Choose app for ${appSlot.title}") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                    items(installedApps, key = { it.componentKey }) { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    saveBinding(
                                        appSlot,
                                        GestureBinding(
                                            action = GestureAction.OPEN_APP,
                                            targetComponent = app.componentKey,
                                            targetLabel = app.label
                                        )
                                    )
                                    pickingAppForSlot = null
                                }
                                .padding(vertical = 12.dp)
                        ) {
                            Column {
                                Text(app.label, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickingAppForSlot = null }) { Text("Cancel") }
            }
        )
    }

    if (showSleepModeSheet) {
        SettingsRadioBottomSheet(
            title = "Sleep mode",
            options = SleepMode.entries.map { it to "${it.label} — ${it.subtitle}" },
            selected = settings.sleepMode,
            onSelect = { mode -> onUpdate { it.copy(sleepMode = mode) } },
            onDismiss = { showSleepModeSheet = false }
        )
    }
}
