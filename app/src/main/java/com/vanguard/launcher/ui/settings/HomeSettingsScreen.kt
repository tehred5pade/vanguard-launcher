package com.vanguard.launcher.ui.settings

import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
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
import com.vanguard.launcher.data.model.LauncherSettings
import com.vanguard.launcher.data.model.LeftFeedMode
import com.vanguard.launcher.data.model.PageIndicatorStyle
import com.vanguard.launcher.ui.components.ColorPickerDialog

@Composable
fun HomeSettingsScreen(
    settings: LauncherSettings,
    onUpdate: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var showFeedModeSheet by remember { mutableStateOf(false) }
    var showRssEditor by remember { mutableStateOf(false) }
    var showIndicatorStyleSheet by remember { mutableStateOf(false) }
    var showIndicatorColorPicker by remember { mutableStateOf(false) }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {}

    fun requestDefaultLauncher() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME))
                return
            }
        }
        runCatching {
            context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    SettingsScaffold(title = "Home screen", onBack = onBack) {
        item { SettingsSectionHeader("Launcher & Wallpaper") }
        item {
            SettingsCardGroup {
                SettingsClickRow(
                    title = "Set as default launcher",
                    subtitle = "Choose Vanguard Launcher as your system Home app (strictly dockless)",
                    showChevron = true,
                    onClick = { requestDefaultLauncher() }
                )
                SettingsDivider()
                SettingsClickRow(
                    title = "Wallpaper & style",
                    subtitle = "Pick a static or live system wallpaper",
                    showChevron = true,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Choose wallpaper")
                            )
                        }
                    }
                )
            }
        }

        item { SettingsSectionHeader("Grid & Icon layout") }
        item {
            SettingsCardGroup {
                SettingsSliderRow(
                    title = "Columns",
                    value = settings.homeColumns,
                    range = 3..10,
                    valueLabel = { "$it columns" },
                    onValueChange = { v -> onUpdate { it.copy(homeColumns = v) } }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Rows",
                    value = settings.homeRows,
                    range = 3..10,
                    valueLabel = { "$it rows" },
                    onValueChange = { v -> onUpdate { it.copy(homeRows = v) } }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Horizontal icon padding",
                    value = settings.homeIconHorizontalPaddingDp,
                    range = 0..24,
                    valueLabel = { "${it}dp" },
                    onValueChange = { v -> onUpdate { it.copy(homeIconHorizontalPaddingDp = v) } }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Vertical icon padding",
                    value = settings.homeIconVerticalPaddingDp,
                    range = 0..24,
                    valueLabel = { "${it}dp" },
                    onValueChange = { v -> onUpdate { it.copy(homeIconVerticalPaddingDp = v) } }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Icon size",
                    value = settings.homeIconSizePercent,
                    range = 60..150,
                    valueLabel = { "$it%" },
                    onValueChange = { v -> onUpdate { it.copy(homeIconSizePercent = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Show icon labels",
                    checked = settings.homeShowLabels,
                    onCheckedChange = { v -> onUpdate { it.copy(homeShowLabels = v) } }
                )
                if (settings.homeShowLabels) {
                    SettingsDivider()
                    SettingsSliderRow(
                        title = "Label size",
                        value = settings.homeLabelSizeSp,
                        range = 8..20,
                        valueLabel = { "${it}sp" },
                        onValueChange = { v -> onUpdate { it.copy(homeLabelSizeSp = v) } }
                    )
                }
            }
        }

        item { SettingsSectionHeader("Page indicator") }
        item {
            SettingsCardGroup {
                SettingsSwitchRow(
                    title = "Show page indicator",
                    subtitle = "Display page dots or a sliding bar when you have multiple occupied pages",
                    checked = settings.showPageIndicator,
                    onCheckedChange = { v -> onUpdate { it.copy(showPageIndicator = v) } }
                )
                if (settings.showPageIndicator) {
                    SettingsDivider()
                    SettingsClickRow(
                        title = "Indicator style",
                        subtitle = settings.pageIndicatorStyle.label,
                        onClick = { showIndicatorStyleSheet = true }
                    )
                    SettingsDivider()
                    SettingsSliderRow(
                        title = "Indicator size",
                        value = settings.pageIndicatorSizeDp,
                        range = 4..12,
                        valueLabel = { "${it}dp" },
                        onValueChange = { v -> onUpdate { it.copy(pageIndicatorSizeDp = v) } }
                    )
                    SettingsDivider()
                    SettingsColorRow(
                        title = "Indicator color",
                        subtitle = "#${settings.pageIndicatorColor.toString(16).uppercase().padStart(8, '0')}",
                        argb = settings.pageIndicatorColor,
                        onClick = { showIndicatorColorPicker = true }
                    )
                }
            }
        }

        item { SettingsSectionHeader("Pixel features & News page") }
        item {
            SettingsCardGroup {
                SettingsSwitchRow(
                    title = "At a Glance widget",
                    subtitle = "Show date, upcoming calendar event, and status on the main page",
                    checked = settings.showAtAGlance,
                    onCheckedChange = { v -> onUpdate { it.copy(showAtAGlance = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Left-swipe news page",
                    subtitle = if (settings.showLeftFeed) "Enabled · Swipe right from home to open" else "Hidden when swiping to the left",
                    checked = settings.showLeftFeed,
                    onCheckedChange = { v -> onUpdate { it.copy(showLeftFeed = v) } }
                )
                if (settings.showLeftFeed) {
                    SettingsDivider()
                    SettingsClickRow(
                        title = "Left page source",
                        subtitle = settings.leftFeedMode.label,
                        onClick = { showFeedModeSheet = true }
                    )
                    SettingsDivider()
                    SettingsClickRow(
                        title = "RSS feed URLs (HTTPS)",
                        subtitle = "${settings.rssFeedUrls.size} active feeds",
                        onClick = { showRssEditor = true }
                    )
                }
            }
        }

        item { SettingsSectionHeader("Status bar & Protection") }
        item {
            SettingsCardGroup {
                SettingsSwitchRow(
                    title = "Show status bar",
                    subtitle = "Hide for an immersive full-screen home layout",
                    checked = settings.showStatusBar,
                    onCheckedChange = { v -> onUpdate { it.copy(showStatusBar = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Dark status bar icons",
                    subtitle = "Use dark status bar icons for light wallpapers",
                    checked = settings.darkStatusBar,
                    onCheckedChange = { v -> onUpdate { it.copy(darkStatusBar = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Allow screen rotation",
                    subtitle = "Rotate home screen to landscape and flip grid rows & columns automatically",
                    checked = settings.allowScreenRotation,
                    onCheckedChange = { v -> onUpdate { it.copy(allowScreenRotation = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Lock home screen",
                    subtitle = "Prevent moving, adding, resizing, or removing home screen items",
                    checked = settings.lockHomeScreen,
                    onCheckedChange = { v -> onUpdate { it.copy(lockHomeScreen = v) } }
                )
            }
        }
    }

    if (showIndicatorStyleSheet) {
        SettingsRadioBottomSheet(
            title = "Indicator style",
            options = PageIndicatorStyle.entries.map { it to it.label },
            selected = settings.pageIndicatorStyle,
            onSelect = { style -> onUpdate { it.copy(pageIndicatorStyle = style) } },
            onDismiss = { showIndicatorStyleSheet = false }
        )
    }

    if (showIndicatorColorPicker) {
        ColorPickerDialog(
            title = "Page indicator color",
            initialArgb = settings.pageIndicatorColor,
            onDismiss = { showIndicatorColorPicker = false },
            onConfirm = { argb ->
                onUpdate { it.copy(pageIndicatorColor = argb) }
                showIndicatorColorPicker = false
            }
        )
    }

    if (showFeedModeSheet) {
        SettingsRadioBottomSheet(
            title = "Left page source",
            options = LeftFeedMode.entries.map { it to it.label },
            selected = settings.leftFeedMode,
            onSelect = { mode -> onUpdate { it.copy(leftFeedMode = mode) } },
            onDismiss = { showFeedModeSheet = false }
        )
    }

    if (showRssEditor) {
        var text by remember(settings.rssFeedUrls) {
            mutableStateOf(settings.rssFeedUrls.joinToString("\n"))
        }
        AlertDialog(
            onDismissRequest = { showRssEditor = false },
            title = { Text("HTTPS RSS Feed URLs") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter one https:// RSS or Atom feed URL per line:")
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val urls = text.lines().map { it.trim() }.filter { it.startsWith("https://", ignoreCase = true) }
                    onUpdate { it.copy(rssFeedUrls = urls.ifEmpty { LauncherSettings.DEFAULT_RSS_FEEDS }) }
                    showRssEditor = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRssEditor = false }) { Text("Cancel") }
            }
        )
    }
}
