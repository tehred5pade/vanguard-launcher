package com.vanguard.launcher.ui.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.vanguard.launcher.data.model.FontPreset
import com.vanguard.launcher.data.model.IconShape
import com.vanguard.launcher.data.model.LauncherSettings
import com.vanguard.launcher.data.model.RefreshRateMode
import com.vanguard.launcher.data.model.ThemeMode
import com.vanguard.launcher.domain.apps.IconPackManager
import com.vanguard.launcher.domain.display.RefreshRateController
import com.vanguard.launcher.domain.fonts.FontManager
import com.vanguard.launcher.service.VanguardNotificationListener
import kotlinx.coroutines.launch

@Composable
fun AppearanceSettingsScreen(
    settings: LauncherSettings,
    customIconCount: Int,
    iconPackManager: IconPackManager,
    fontManager: FontManager,
    onUpdate: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onResetCustomIcons: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showThemeSheet by remember { mutableStateOf(false) }
    var showRefreshRateSheet by remember { mutableStateOf(false) }
    var showShapeSheet by remember { mutableStateOf(false) }
    var showIconPackSheet by remember { mutableStateOf(false) }
    var showFontSheet by remember { mutableStateOf(false) }
    var showResetIconsConfirm by remember { mutableStateOf(false) }

    val panelRangeSummary = remember(context) {
        (context as? Activity)?.let { RefreshRateController.getPanelRangeSummary(it) }
            ?: "Adaptive display refresh rate control"
    }

    val iconPacks = remember { iconPackManager.getInstalledIconPacks() }
    val notifAccessGranted = remember(settings) {
        VanguardNotificationListener.isPermissionGranted(context)
    }

    val fontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val displayName = resolveDisplayName(context, uri)
                val res = fontManager.importFontFromUri(uri, displayName)
                res.onSuccess { fileName ->
                    onUpdate {
                        it.copy(
                            fontPreset = FontPreset.CUSTOM,
                            customFontFileName = fileName
                        )
                    }
                    Toast.makeText(context, "Applied custom font: $fileName", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Failed to import font", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val activePackLabel = remember(settings.iconPackPackage, iconPacks) {
        if (settings.iconPackPackage.isNullOrBlank()) "System default"
        else iconPacks.firstOrNull { it.packageName == settings.iconPackPackage }?.label
            ?: settings.iconPackPackage
    }

    SettingsScaffold(title = "Appearance & Display", onBack = onBack) {
        item { SettingsSectionHeader("Frame rate (FPS)") }
        item {
            SettingsCardGroup {
                SettingsClickRow(
                    title = "Refresh rate mode",
                    subtitle = "${settings.refreshRateMode.label}\n$panelRangeSummary",
                    onClick = { showRefreshRateSheet = true }
                )
            }
        }

        item { SettingsSectionHeader("Theme") }
        item {
            SettingsCardGroup {
                SettingsClickRow(
                    title = "Theme",
                    subtitle = settings.themeMode.label,
                    onClick = { showThemeSheet = true }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Dynamic wallpaper colors",
                    subtitle = "Use Material You colors extracted from your wallpaper (Android 12+)",
                    checked = settings.useDynamicColors,
                    onCheckedChange = { v -> onUpdate { it.copy(useDynamicColors = v) } }
                )
            }
        }

        item { SettingsSectionHeader("Icon theming & Shape") }
        item {
            SettingsCardGroup {
                SettingsClickRow(
                    title = "Icon pack",
                    subtitle = activePackLabel,
                    onClick = { showIconPackSheet = true }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Themed monochrome icons",
                    subtitle = "Tint adaptive monochrome icons to match your theme (Android 13+)",
                    checked = settings.useMonochromeThemedIcons,
                    onCheckedChange = { v -> onUpdate { it.copy(useMonochromeThemedIcons = v) } }
                )
                SettingsDivider()
                SettingsClickRow(
                    title = "Icon shape",
                    subtitle = settings.iconShape.label,
                    onClick = { showShapeSheet = true }
                )
                SettingsDivider()
                SettingsClickRow(
                    title = "Reset custom icons",
                    subtitle = if (customIconCount > 0) {
                        "$customIconCount per-app custom icon overrides active"
                    } else {
                        "No per-app custom overrides active"
                    },
                    titleColor = MaterialTheme.colorScheme.error,
                    onClick = { showResetIconsConfirm = true }
                )
            }
        }

        item { SettingsSectionHeader("Typography") }
        item {
            SettingsCardGroup {
                SettingsClickRow(
                    title = "Font family",
                    subtitle = if (settings.fontPreset == FontPreset.CUSTOM && !settings.customFontFileName.isNullOrBlank()) {
                        "Custom (${settings.customFontFileName})"
                    } else {
                        settings.fontPreset.label
                    },
                    onClick = { showFontSheet = true }
                )
                SettingsDivider()
                SettingsClickRow(
                    title = "Import custom font (.ttf / .otf)",
                    subtitle = "Load a custom TrueType or OpenType font file from device storage",
                    showChevron = true,
                    onClick = { fontPicker.launch(arrayOf("font/*", "application/octet-stream", "*/*")) }
                )
            }
        }

        item { SettingsSectionHeader("Notification dots") }
        item {
            SettingsCardGroup {
                SettingsSwitchRow(
                    title = "Notification dots on apps",
                    subtitle = "Display badges on home screen, drawer, and folder icons",
                    checked = settings.showNotificationDots,
                    onCheckedChange = { v -> onUpdate { it.copy(showNotificationDots = v) } }
                )
                if (settings.showNotificationDots) {
                    SettingsDivider()
                    SettingsSwitchRow(
                        title = "Show notification count",
                        subtitle = "Display numeric badge count instead of a minimal dot",
                        checked = settings.showNotificationCount,
                        onCheckedChange = { v -> onUpdate { it.copy(showNotificationCount = v) } }
                    )
                }
                SettingsDivider()
                SettingsClickRow(
                    title = "Notification access permission",
                    subtitle = if (notifAccessGranted) {
                        "Granted · Vanguard is listening for notification badges"
                    } else {
                        "Not granted · Tap to enable Vanguard Notification Dots"
                    },
                    showChevron = true,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
            }
        }
    }

    if (showRefreshRateSheet) {
        SettingsRadioBottomSheet(
            title = "Frame rate (FPS)",
            options = RefreshRateMode.entries.map { it to "${it.label} — ${it.subtitle}" },
            selected = settings.refreshRateMode,
            onSelect = { mode -> onUpdate { it.copy(refreshRateMode = mode) } },
            onDismiss = { showRefreshRateSheet = false }
        )
    }

    if (showThemeSheet) {
        SettingsRadioBottomSheet(
            title = "Theme",
            options = ThemeMode.entries.map { it to it.label },
            selected = settings.themeMode,
            onSelect = { mode -> onUpdate { it.copy(themeMode = mode) } },
            onDismiss = { showThemeSheet = false }
        )
    }

    if (showShapeSheet) {
        SettingsRadioBottomSheet(
            title = "Icon shape",
            options = IconShape.entries.map { it to it.label },
            selected = settings.iconShape,
            onSelect = { shape -> onUpdate { it.copy(iconShape = shape) } },
            onDismiss = { showShapeSheet = false }
        )
    }

    if (showIconPackSheet) {
        val packOptions = listOf<Pair<String?, String>>(null to "System default") +
            iconPacks.map { it.packageName to it.label }
        SettingsRadioBottomSheet(
            title = "Icon pack",
            options = packOptions,
            selected = settings.iconPackPackage,
            onSelect = { pkg -> onUpdate { it.copy(iconPackPackage = pkg) } },
            onDismiss = { showIconPackSheet = false }
        )
    }

    if (showFontSheet) {
        SettingsRadioBottomSheet(
            title = "Font family",
            options = FontPreset.entries.map { it to it.label },
            selected = settings.fontPreset,
            onSelect = { preset -> onUpdate { it.copy(fontPreset = preset) } },
            onDismiss = { showFontSheet = false }
        )
    }

    if (showResetIconsConfirm) {
        AlertDialog(
            onDismissRequest = { showResetIconsConfirm = false },
            title = { Text("Reset custom icons?") },
            text = {
                Text("This clears all per-app custom icons and resets the active icon pack to system defaults.")
            },
            confirmButton = {
                TextButton(onClick = {
                    onResetCustomIcons()
                    onUpdate { it.copy(iconPackPackage = null) }
                    showResetIconsConfirm = false
                    Toast.makeText(context, "Custom icons reset", Toast.LENGTH_SHORT).show()
                }) {
                    Text("Reset", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetIconsConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
