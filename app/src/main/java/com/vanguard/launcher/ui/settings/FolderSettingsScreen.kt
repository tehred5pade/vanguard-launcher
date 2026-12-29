package com.vanguard.launcher.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.vanguard.launcher.data.model.LauncherSettings
import com.vanguard.launcher.ui.components.ColorPickerDialog

@Composable
fun FolderSettingsScreen(
    settings: LauncherSettings,
    onUpdate: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onBack: () -> Unit
) {
    var showColorPicker by remember { mutableStateOf(false) }

    SettingsScaffold(title = "Folders", onBack = onBack) {
        item { SettingsSectionHeader("Background, Transparency & Blur") }
        item {
            SettingsCardGroup {
                SettingsColorRow(
                    title = "Folder background color",
                    subtitle = "#${settings.folderBackgroundColor.toString(16).uppercase().padStart(8, '0')}",
                    argb = settings.folderBackgroundColor,
                    onClick = { showColorPicker = true }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Background transparency",
                    subtitle = "0% solid opaque · 100% fully transparent",
                    value = settings.folderBackgroundTransparency,
                    range = 0..100,
                    valueLabel = { "$it%" },
                    onValueChange = { v -> onUpdate { it.copy(folderBackgroundTransparency = v) } }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Background blur intensity",
                    subtitle = "Blurs wallpaper and home screen behind expanded folders (Android 12+)",
                    value = settings.folderBlurIntensity,
                    range = 0..100,
                    valueLabel = { "$it%" },
                    onValueChange = { v -> onUpdate { it.copy(folderBlurIntensity = v) } }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Folder corner radius",
                    value = settings.folderCornerRadiusDp,
                    range = 0..36,
                    valueLabel = { "${it}dp" },
                    onValueChange = { v -> onUpdate { it.copy(folderCornerRadiusDp = v) } }
                )
            }
        }

        item { SettingsSectionHeader("Grid, Icons & Labels") }
        item {
            SettingsCardGroup {
                SettingsSliderRow(
                    title = "Columns",
                    value = settings.folderColumns,
                    range = 3..10,
                    valueLabel = { "$it columns" },
                    onValueChange = { v -> onUpdate { it.copy(folderColumns = v) } }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Row height",
                    value = settings.folderRowHeightPercent,
                    range = 70..150,
                    valueLabel = { "$it%" },
                    onValueChange = { v -> onUpdate { it.copy(folderRowHeightPercent = v) } }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Horizontal padding",
                    value = settings.folderHorizontalPaddingDp,
                    range = 0..32,
                    valueLabel = { "${it}dp" },
                    onValueChange = { v -> onUpdate { it.copy(folderHorizontalPaddingDp = v) } }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Top padding",
                    value = settings.folderTopPaddingDp,
                    range = 0..48,
                    valueLabel = { "${it}dp" },
                    onValueChange = { v -> onUpdate { it.copy(folderTopPaddingDp = v) } }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Icon size",
                    value = settings.folderIconSizePercent,
                    range = 60..150,
                    valueLabel = { "$it%" },
                    onValueChange = { v -> onUpdate { it.copy(folderIconSizePercent = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Show icon labels",
                    checked = settings.folderShowLabels,
                    onCheckedChange = { v -> onUpdate { it.copy(folderShowLabels = v) } }
                )
                if (settings.folderShowLabels) {
                    SettingsDivider()
                    SettingsSliderRow(
                        title = "Label size",
                        value = settings.folderLabelSizeSp,
                        range = 8..20,
                        valueLabel = { "${it}sp" },
                        onValueChange = { v -> onUpdate { it.copy(folderLabelSizeSp = v) } }
                    )
                }
            }
        }
    }

    if (showColorPicker) {
        ColorPickerDialog(
            title = "Folder background color",
            initialArgb = settings.folderBackgroundColor,
            onDismiss = { showColorPicker = false },
            onConfirm = { argb ->
                onUpdate { it.copy(folderBackgroundColor = argb) }
                showColorPicker = false
            }
        )
    }
}
