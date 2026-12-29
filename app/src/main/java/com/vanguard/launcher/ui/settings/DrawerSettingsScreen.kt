package com.vanguard.launcher.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.vanguard.launcher.data.model.CustomDrawerTab
import com.vanguard.launcher.data.model.InstalledApp
import com.vanguard.launcher.data.model.LauncherSettings
import com.vanguard.launcher.data.model.SearchBarPosition
import com.vanguard.launcher.ui.components.ColorPickerDialog
import com.vanguard.launcher.ui.drawer.CustomTabEditorDialog

@Composable
fun DrawerSettingsScreen(
    settings: LauncherSettings,
    allApps: List<InstalledApp>,
    customTabs: List<CustomDrawerTab>,
    onUpdate: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onSaveCustomTab: (CustomDrawerTab) -> Unit,
    onDeleteCustomTab: (String) -> Unit,
    onOpenHiddenApps: () -> Unit,
    onBack: () -> Unit
) {
    var showSearchPositionSheet by remember { mutableStateOf(false) }
    var showDrawerColorPicker by remember { mutableStateOf(false) }
    var showTabBarColorPicker by remember { mutableStateOf(false) }
    var editingTab by remember { mutableStateOf<Pair<Boolean, CustomDrawerTab?>>(false to null) }

    SettingsScaffold(title = "App drawer", onBack = onBack) {
        item { SettingsSectionHeader("Search & Behavior") }
        item {
            SettingsCardGroup {
                SettingsSwitchRow(
                    title = "Show search bar",
                    checked = settings.drawerShowSearchBar,
                    onCheckedChange = { v -> onUpdate { it.copy(drawerShowSearchBar = v) } }
                )
                if (settings.drawerShowSearchBar) {
                    SettingsDivider()
                    SettingsClickRow(
                        title = "Search bar location",
                        subtitle = settings.drawerSearchBarPosition.label,
                        onClick = { showSearchPositionSheet = true }
                    )
                    SettingsDivider()
                    SettingsSliderRow(
                        title = "Search bar transparency",
                        subtitle = "0% solid opaque · 100% fully transparent",
                        value = settings.drawerSearchBarTransparency,
                        range = 0..100,
                        valueLabel = { "$it%" },
                        onValueChange = { v -> onUpdate { it.copy(drawerSearchBarTransparency = v) } }
                    )
                    SettingsDivider()
                    SettingsSliderRow(
                        title = "Search bar blur intensity",
                        subtitle = "Adjusts frosted glass diffusion on the drawer search bar",
                        value = settings.drawerSearchBarBlurIntensity,
                        range = 0..100,
                        valueLabel = { "$it%" },
                        onValueChange = { v -> onUpdate { it.copy(drawerSearchBarBlurIntensity = v) } }
                    )
                }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Hidden apps searchable",
                    subtitle = "Allow hidden apps to appear in search results when typing their name",
                    checked = settings.drawerHiddenAppsSearchable,
                    onCheckedChange = { v -> onUpdate { it.copy(drawerHiddenAppsSearchable = v) } }
                )
                SettingsDivider()
                SettingsClickRow(
                    title = "Manage hidden apps",
                    subtitle = "Choose which apps are hidden from the drawer",
                    showChevron = true,
                    onClick = onOpenHiddenApps
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Automatically show keyboard",
                    subtitle = "Focus search bar and open keyboard whenever the drawer opens",
                    checked = settings.drawerAutoShowKeyboard,
                    onCheckedChange = { v -> onUpdate { it.copy(drawerAutoShowKeyboard = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Haptic feedback",
                    subtitle = "Tactile vibration when opening the drawer, switching tabs, or tapping apps",
                    checked = settings.drawerHapticFeedback,
                    onCheckedChange = { v -> onUpdate { it.copy(drawerHapticFeedback = v) } }
                )
            }
        }

        item { SettingsSectionHeader("Background, Transparency & Blur") }
        item {
            SettingsCardGroup {
                SettingsColorRow(
                    title = "Drawer background color",
                    subtitle = "#${settings.drawerBackgroundColor.toString(16).uppercase().padStart(8, '0')}",
                    argb = settings.drawerBackgroundColor,
                    onClick = { showDrawerColorPicker = true }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Background transparency",
                    subtitle = "0% solid opaque · 100% fully transparent",
                    value = settings.drawerBackgroundTransparency,
                    range = 0..100,
                    valueLabel = { "$it%" },
                    onValueChange = { v -> onUpdate { it.copy(drawerBackgroundTransparency = v) } }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Background blur intensity",
                    subtitle = "Blurs wallpaper and home screen behind the app drawer (Android 12+)",
                    value = settings.drawerBlurIntensity,
                    range = 0..100,
                    valueLabel = { "$it%" },
                    onValueChange = { v -> onUpdate { it.copy(drawerBlurIntensity = v) } }
                )
                SettingsDivider()
                SettingsColorRow(
                    title = "Tab bar background color",
                    subtitle = "#${settings.drawerTabBarBackgroundColor.toString(16).uppercase().padStart(8, '0')}",
                    argb = settings.drawerTabBarBackgroundColor,
                    onClick = { showTabBarColorPicker = true }
                )
            }
        }

        item { SettingsSectionHeader("Tabs (Personal / Work + Custom)") }
        item {
            SettingsCardGroup {
                SettingsSwitchRow(
                    title = "Show drawer tabs",
                    subtitle = "Display Personal, Work profile, and custom category tabs",
                    checked = settings.drawerShowTabs,
                    onCheckedChange = { v -> onUpdate { it.copy(drawerShowTabs = v) } }
                )
                SettingsDivider()
                SettingsClickRow(
                    title = "Add custom tab",
                    subtitle = "Create a custom category tab with hand-picked apps",
                    showChevron = true,
                    onClick = { editingTab = true to null }
                )
                customTabs.forEach { tab ->
                    SettingsDivider()
                    SettingsClickRow(
                        title = tab.name,
                        subtitle = "${tab.componentKeys.size} apps · Tap to edit or delete",
                        showChevron = true,
                        onClick = { editingTab = true to tab }
                    )
                }
            }
        }

        item { SettingsSectionHeader("Grid, Icons & Labels") }
        item {
            SettingsCardGroup {
                SettingsSliderRow(
                    title = "Columns",
                    value = settings.drawerColumns,
                    range = 3..10,
                    valueLabel = { "$it columns" },
                    onValueChange = { v -> onUpdate { it.copy(drawerColumns = v) } }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Row height",
                    value = settings.drawerRowHeightPercent,
                    range = 70..150,
                    valueLabel = { "$it%" },
                    onValueChange = { v -> onUpdate { it.copy(drawerRowHeightPercent = v) } }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Horizontal padding",
                    value = settings.drawerHorizontalPaddingDp,
                    range = 0..32,
                    valueLabel = { "${it}dp" },
                    onValueChange = { v -> onUpdate { it.copy(drawerHorizontalPaddingDp = v) } }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Top padding",
                    value = settings.drawerTopPaddingDp,
                    range = 0..48,
                    valueLabel = { "${it}dp" },
                    onValueChange = { v -> onUpdate { it.copy(drawerTopPaddingDp = v) } }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Icon size",
                    value = settings.drawerIconSizePercent,
                    range = 60..150,
                    valueLabel = { "$it%" },
                    onValueChange = { v -> onUpdate { it.copy(drawerIconSizePercent = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Show icon labels",
                    checked = settings.drawerShowLabels,
                    onCheckedChange = { v -> onUpdate { it.copy(drawerShowLabels = v) } }
                )
                if (settings.drawerShowLabels) {
                    SettingsDivider()
                    SettingsSliderRow(
                        title = "Label size",
                        value = settings.drawerLabelSizeSp,
                        range = 8..20,
                        valueLabel = { "${it}sp" },
                        onValueChange = { v -> onUpdate { it.copy(drawerLabelSizeSp = v) } }
                    )
                }
            }
        }
    }

    if (showSearchPositionSheet) {
        SettingsRadioBottomSheet(
            title = "Search bar location",
            options = SearchBarPosition.entries.map { it to it.label },
            selected = settings.drawerSearchBarPosition,
            onSelect = { pos -> onUpdate { it.copy(drawerSearchBarPosition = pos) } },
            onDismiss = { showSearchPositionSheet = false }
        )
    }

    if (showDrawerColorPicker) {
        ColorPickerDialog(
            title = "Drawer background color",
            initialArgb = settings.drawerBackgroundColor,
            onDismiss = { showDrawerColorPicker = false },
            onConfirm = { argb ->
                onUpdate { it.copy(drawerBackgroundColor = argb) }
                showDrawerColorPicker = false
            }
        )
    }

    if (showTabBarColorPicker) {
        ColorPickerDialog(
            title = "Tab bar background color",
            initialArgb = settings.drawerTabBarBackgroundColor,
            onDismiss = { showTabBarColorPicker = false },
            onConfirm = { argb ->
                onUpdate { it.copy(drawerTabBarBackgroundColor = argb) }
                showTabBarColorPicker = false
            }
        )
    }

    if (editingTab.first) {
        CustomTabEditorDialog(
            initialTab = editingTab.second,
            allApps = allApps,
            onDismiss = { editingTab = false to null },
            onSave = onSaveCustomTab,
            onDelete = onDeleteCustomTab
        )
    }
}
