package com.vanguard.launcher.ui.settings

import androidx.compose.runtime.Composable
import com.vanguard.launcher.data.model.LauncherSettings

@Composable
fun WidgetSettingsScreen(
    settings: LauncherSettings,
    onUpdate: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onBack: () -> Unit
) {
    SettingsScaffold(title = "Widgets", onBack = onBack) {
        item { SettingsSectionHeader("Placement & Resizing") }
        item {
            SettingsCardGroup {
                SettingsSwitchRow(
                    title = "Allow overlapping widgets",
                    subtitle = "Permit widgets and icons to overlap on the home screen grid",
                    checked = settings.allowOverlappingWidgets,
                    onCheckedChange = { v -> onUpdate { it.copy(allowOverlappingWidgets = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Remove widget size limit",
                    subtitle = "Ignore minimum and maximum size constraints reported by widget providers",
                    checked = settings.removeWidgetSizeLimit,
                    onCheckedChange = { v -> onUpdate { it.copy(removeWidgetSizeLimit = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Enforce widget resizing",
                    subtitle = "Allow resizing even for widgets that declare themselves non-resizable",
                    checked = settings.enforceWidgetResizing,
                    onCheckedChange = { v -> onUpdate { it.copy(enforceWidgetResizing = v) } }
                )
            }
        }

        item { SettingsSectionHeader("Appearance & Spacing") }
        item {
            SettingsCardGroup {
                SettingsSwitchRow(
                    title = "Rounded corners",
                    subtitle = "Clip widget surfaces to smooth rounded corners",
                    checked = settings.widgetRoundedCorners,
                    onCheckedChange = { v -> onUpdate { it.copy(widgetRoundedCorners = v) } }
                )
                if (settings.widgetRoundedCorners) {
                    SettingsDivider()
                    SettingsSliderRow(
                        title = "Widget corner radius",
                        value = settings.widgetCornerRadiusDp,
                        range = 0..36,
                        valueLabel = { "${it}dp" },
                        onValueChange = { v -> onUpdate { it.copy(widgetCornerRadiusDp = v) } }
                    )
                }
                SettingsDivider()
                SettingsSliderRow(
                    title = "Widget padding",
                    value = settings.widgetPaddingDp,
                    range = 0..24,
                    valueLabel = { "${it}dp" },
                    onValueChange = { v -> onUpdate { it.copy(widgetPaddingDp = v) } }
                )
            }
        }
    }
}
