package com.vanguard.launcher.ui.settings

import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.vanguard.launcher.VanguardApp
import kotlinx.coroutines.launch

@Composable
fun SettingsNavHost(
    app: VanguardApp,
    startRoute: String = "root",
    onFinish: () -> Unit
) {
    val navController = rememberNavController()
    val settings by app.settingsRepository.settings.collectAsState()
    val workspace by app.workspaceRepository.workspace.collectAsState()
    val installedApps by app.appRepository.apps.collectAsState()
    val scope = rememberCoroutineScope()

    val updateSettings: ((com.vanguard.launcher.data.model.LauncherSettings) -> com.vanguard.launcher.data.model.LauncherSettings) -> Unit = { transform ->
        scope.launch { app.settingsRepository.update(transform) }
    }

    NavHost(
        navController = navController,
        startDestination = startRoute
    ) {
        composable("root") {
            SettingsRootScreen(
                hiddenCount = workspace.hiddenComponentKeys.size,
                onNavigate = { route -> navController.navigate(route) },
                onBack = onFinish
            )
        }
        composable("home") {
            HomeSettingsScreen(
                settings = settings,
                onUpdate = updateSettings,
                onBack = { navController.popBackStack() }
            )
        }
        composable("widgets") {
            WidgetSettingsScreen(
                settings = settings,
                onUpdate = updateSettings,
                onBack = { navController.popBackStack() }
            )
        }
        composable("drawer") {
            DrawerSettingsScreen(
                settings = settings,
                allApps = installedApps,
                customTabs = workspace.customDrawerTabs,
                onUpdate = updateSettings,
                onSaveCustomTab = { tab -> scope.launch { app.workspaceRepository.addOrUpdateCustomTab(tab) } },
                onDeleteCustomTab = { id -> scope.launch { app.workspaceRepository.deleteCustomTab(id) } },
                onOpenHiddenApps = { navController.navigate("hidden_apps") },
                onBack = { navController.popBackStack() }
            )
        }
        composable("folders") {
            FolderSettingsScreen(
                settings = settings,
                onUpdate = updateSettings,
                onBack = { navController.popBackStack() }
            )
        }
        composable("gestures") {
            GesturesSettingsScreen(
                settings = settings,
                installedApps = installedApps,
                onUpdate = updateSettings,
                onBack = { navController.popBackStack() }
            )
        }
        composable("appearance") {
            AppearanceSettingsScreen(
                settings = settings,
                customIconCount = workspace.customIcons.size,
                iconPackManager = app.iconPackManager,
                fontManager = app.fontManager,
                onUpdate = updateSettings,
                onResetCustomIcons = {
                    scope.launch {
                        app.workspaceRepository.resetAllCustomIcons()
                        app.iconCache.clear()
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }
        composable("hidden_apps") {
            HiddenAppsScreen(
                allApps = installedApps,
                hiddenKeys = workspace.hiddenComponentKeys,
                onToggleHidden = { key, hide ->
                    scope.launch { app.workspaceRepository.setAppHidden(key, hide) }
                },
                onBack = { navController.popBackStack() }
            )
        }
        composable("backup") {
            BackupRestoreScreen(
                settings = settings,
                workspace = workspace,
                onApplyRestore = { restoredSettings, restoredWorkspace ->
                    app.settingsRepository.replaceAll(restoredSettings)
                    app.workspaceRepository.replaceAll(restoredWorkspace)
                    app.iconCache.clear()
                },
                onResetDefaults = {
                    app.settingsRepository.resetDefaults()
                    app.iconCache.clear()
                },
                onBack = { navController.popBackStack() }
            )
        }
        composable("updates") {
            UpdatesAboutScreen(
                settings = settings,
                tokenStore = app.secureTokenStore,
                onUpdate = updateSettings,
                onBack = { navController.popBackStack() }
            )
        }
    }
}

@Composable
private fun SettingsRootScreen(
    hiddenCount: Int,
    onNavigate: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {}

    val isDefaultHome = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val rm = context.getSystemService(RoleManager::class.java)
        rm?.isRoleHeld(RoleManager.ROLE_HOME) == true
    } else false

    SettingsScaffold(title = "Vanguard Settings", onBack = onBack) {
        if (!isDefaultHome) {
            item {
                SettingsCardGroup {
                    SettingsClickRow(
                        title = "Set Vanguard as default launcher",
                        subtitle = "Make Vanguard Launcher your home screen",
                        icon = Icons.Outlined.Home,
                        showChevron = true,
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                val rm = context.getSystemService(RoleManager::class.java)
                                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                                    roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME))
                                    return@SettingsClickRow
                                }
                            }
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    )
                }
            }
        }

        item { SettingsSectionHeader("Customization") }
        item {
            SettingsCardGroup {
                SettingsClickRow(
                    title = "Home screen",
                    subtitle = "Dockless grid 3–10, padding, labels, status bar, At a Glance, left feed",
                    icon = Icons.Outlined.Home,
                    showChevron = true,
                    onClick = { onNavigate("home") }
                )
                SettingsDivider()
                SettingsClickRow(
                    title = "Widgets",
                    subtitle = "Overlap, rounded corners, remove size limit, enforce resizing, padding",
                    icon = Icons.Outlined.Widgets,
                    showChevron = true,
                    onClick = { onNavigate("widgets") }
                )
                SettingsDivider()
                SettingsClickRow(
                    title = "App drawer",
                    subtitle = "Search bar, blur intensity, colors, tabs, grid, row height, haptics",
                    icon = Icons.Outlined.Apps,
                    showChevron = true,
                    onClick = { onNavigate("drawer") }
                )
                SettingsDivider()
                SettingsClickRow(
                    title = "Folders",
                    subtitle = "Background color, blur intensity, grid, padding, icons, labels",
                    icon = Icons.Outlined.Folder,
                    showChevron = true,
                    onClick = { onNavigate("folders") }
                )
                SettingsDivider()
                SettingsClickRow(
                    title = "Gestures",
                    subtitle = "Double tap, swipes, two-finger swipes, Home/Back buttons, Sleep mode",
                    icon = Icons.Outlined.Gesture,
                    showChevron = true,
                    onClick = { onNavigate("gestures") }
                )
                SettingsDivider()
                SettingsClickRow(
                    title = "Appearance & Display",
                    subtitle = "FPS refresh rate, theme, icon packs, shapes, reset icons, fonts, dots",
                    icon = Icons.Outlined.Palette,
                    showChevron = true,
                    onClick = { onNavigate("appearance") }
                )
                SettingsDivider()
                SettingsClickRow(
                    title = "Hidden apps",
                    subtitle = if (hiddenCount == 0) "No apps hidden" else "$hiddenCount apps hidden",
                    icon = Icons.Outlined.VisibilityOff,
                    showChevron = true,
                    onClick = { onNavigate("hidden_apps") }
                )
            }
        }

        item { SettingsSectionHeader("Data & Updates") }
        item {
            SettingsCardGroup {
                SettingsClickRow(
                    title = "Backup & restore",
                    subtitle = "Export and restore verified launcher backups",
                    icon = Icons.Outlined.Backup,
                    showChevron = true,
                    onClick = { onNavigate("backup") }
                )
                SettingsDivider()
                SettingsClickRow(
                    title = "Updates & About",
                    subtitle = "Auto-check GitHub releases, private repo token, version",
                    icon = Icons.Outlined.SystemUpdate,
                    showChevron = true,
                    onClick = { onNavigate("updates") }
                )
            }
        }
    }
}
