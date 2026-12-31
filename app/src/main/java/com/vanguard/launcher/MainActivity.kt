package com.vanguard.launcher

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.vanguard.launcher.data.model.HomeGridTransform
import com.vanguard.launcher.data.model.HomeItem
import com.vanguard.launcher.data.model.InstalledApp
import com.vanguard.launcher.domain.display.RefreshRateController
import com.vanguard.launcher.domain.gestures.GestureHostCallbacks
import com.vanguard.launcher.service.VanguardNotificationListener
import com.vanguard.launcher.ui.components.AppContextSheet
import com.vanguard.launcher.ui.components.BlurredWallpaperOverlayDialog
import com.vanguard.launcher.ui.components.CustomIconPickerDialog
import com.vanguard.launcher.ui.components.vanguardContentBlur
import com.vanguard.launcher.ui.drawer.AppDrawerOverlay
import com.vanguard.launcher.ui.drawer.CustomTabEditorDialog
import com.vanguard.launcher.ui.home.FolderOverlay
import com.vanguard.launcher.ui.home.HomeGridMetrics
import com.vanguard.launcher.ui.home.HomeScreen
import com.vanguard.launcher.ui.home.WidgetPickerSheet
import com.vanguard.launcher.ui.theme.VanguardTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val vanguardApp: VanguardApp get() = application as VanguardApp
    private lateinit var refreshRateController: RefreshRateController
    private var statusBarHeightPx: Int = 0

    // Overlay UI state driven by Activity callbacks (Home button, Back button, Screen Timeout Sleep)
    private var isDrawerOpen by mutableStateOf(false)
    private var focusDrawerSearch by mutableStateOf(false)
    private var openFolderId by mutableStateOf<String?>(null)
    private var isScreenTimeoutSleep by mutableStateOf(false)
    private var currentHomePage by mutableIntStateOf(0)

    // Pending widget bind/configure state
    private var pendingWidgetId: Int = -1
    private var pendingWidgetInfo: AppWidgetProviderInfo? = null

    private val bindWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val id = pendingWidgetId
        val info = pendingWidgetInfo
        if (result.resultCode == RESULT_OK && id >= 0 && info != null) {
            configureOrAttachWidget(id, info)
        } else {
            if (id >= 0) vanguardApp.widgetHost.deleteAppWidgetId(id)
            clearPendingWidget()
        }
    }

    private val configureWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val id = pendingWidgetId
        val info = pendingWidgetInfo
        if (result.resultCode == RESULT_OK && id >= 0 && info != null) {
            attachWidgetToWorkspace(id, info)
        } else {
            if (id >= 0) vanguardApp.widgetHost.deleteAppWidgetId(id)
        }
        clearPendingWidget()
    }

    private val gestureCallbacks = object : GestureHostCallbacks {
        override fun onOpenAppDrawer(focusSearch: Boolean) {
            openFolderId = null
            focusDrawerSearch = focusSearch
            isDrawerOpen = true
        }

        override fun onEnterScreenTimeoutSleep() {
            isScreenTimeoutSleep = true
            setDimBrightness(dim = true)
        }

        override fun onShowMessage(message: String) {
            Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // Ignore touches strictly within the top status bar band so status bar activity never boosts FPS
        if (::refreshRateController.isInitialized && ev.y > statusBarHeightPx) {
            refreshRateController.notifyLauncherActivity()
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        refreshRateController = RefreshRateController(this)
        window.decorView.post {
            val content = findViewById<android.view.View>(android.R.id.content)
            if (content != null) {
                refreshRateController.attachToContentView(content)
            }
            val insets = ViewCompat.getRootWindowInsets(window.decorView)
            statusBarHeightPx = insets?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0
        }

        // Back button handling: close overlays first, otherwise run configured Back button gesture
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    isScreenTimeoutSleep -> exitScreenTimeoutSleep()
                    openFolderId != null -> openFolderId = null
                    isDrawerOpen -> {
                        isDrawerOpen = false
                        focusDrawerSearch = false
                    }
                    else -> {
                        val s = vanguardApp.settingsRepository.settings.value
                        vanguardApp.gestureExecutor.execute(
                            binding = s.gestureBackButton,
                            sleepMode = s.sleepMode,
                            callbacks = gestureCallbacks
                        )
                    }
                }
            }
        })

        setContent {
            val settings by vanguardApp.settingsRepository.settings.collectAsState()
            val workspace by vanguardApp.workspaceRepository.workspace.collectAsState()
            val installedApps by vanguardApp.appRepository.apps.collectAsState()
            val hasWorkProfile by vanguardApp.appRepository.hasWorkProfile.collectAsState()
            val notificationBadges by VanguardNotificationListener.badges.collectAsState()
            val notificationPreviews by VanguardNotificationListener.previews.collectAsState()
            val scope = rememberCoroutineScope()

            var showWidgetPicker by remember { mutableStateOf(false) }
            var showCustomTabDialog by remember { mutableStateOf(false) }
            var contextMenuTarget by remember { mutableStateOf<Pair<InstalledApp, HomeItem?>?>(null) }
            var iconCustomizeApp by remember { mutableStateOf<InstalledApp?>(null) }

            // Apply status bar visibility & light/dark icon tinting live
            LaunchedEffect(settings.showStatusBar, settings.darkStatusBar) {
                applySystemBarSettings(
                    showStatusBar = settings.showStatusBar,
                    darkStatusBar = settings.darkStatusBar
                )
            }

            // Apply screen rotation preference live (Portrait-locked vs User auto-rotate)
            LaunchedEffect(settings.allowScreenRotation) {
                requestedOrientation = if (settings.allowScreenRotation) {
                    ActivityInfo.SCREEN_ORIENTATION_USER
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
            }

            // Apply FPS / Refresh Rate mode live
            LaunchedEffect(settings.refreshRateMode) {
                refreshRateController.setRefreshRateMode(settings.refreshRateMode)
            }

            // Populate clean dockless starter layout once apps finish loading on first run
            LaunchedEffect(installedApps, workspace.initialized) {
                if (!workspace.initialized && installedApps.isNotEmpty()) {
                    vanguardApp.workspaceRepository.ensureInitialized(
                        installedApps = installedApps,
                        columns = settings.homeColumns,
                        rows = settings.homeRows
                    )
                }
            }

            var homeGridMetrics by remember { mutableStateOf(HomeGridMetrics()) }
            var drawerDragHoverCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }
            var isDraggingFromDrawer by remember { mutableStateOf(false) }

            val activeFolder = remember(workspace.homeItems, openFolderId) {
                openFolderId?.let { id -> workspace.homeItems.firstOrNull { it.id == id } }
            }
            val activeBlurPercent = when {
                isDrawerOpen && !isDraggingFromDrawer -> settings.drawerBlurIntensity
                activeFolder != null -> settings.folderBlurIntensity
                else -> 0
            }
            val crossWindowBlurSupported = remember(activeBlurPercent) {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    runCatching { windowManager.isCrossWindowBlurEnabled }.getOrDefault(false)
            }

            VanguardTheme(settings = settings, fontManager = vanguardApp.fontManager) {
                // Pre-warm all installed app icons into LRU memory off the main thread for 120fps drawer scroll!
                val monoFg = MaterialTheme.colorScheme.onPrimaryContainer.toArgb()
                val monoBg = MaterialTheme.colorScheme.primaryContainer.toArgb()
                LaunchedEffect(
                    installedApps,
                    settings.iconShape,
                    settings.iconPackPackage,
                    settings.useMonochromeThemedIcons,
                    monoFg,
                    monoBg,
                    workspace.customIcons
                ) {
                    if (installedApps.isNotEmpty()) {
                        vanguardApp.iconCache.prewarmIcons(
                            apps = installedApps,
                            iconShape = settings.iconShape,
                            iconPackPackage = settings.iconPackPackage,
                            monochromeEnabled = settings.useMonochromeThemedIcons,
                            monochromeFgArgb = monoFg,
                            monochromeBgArgb = monoBg,
                            customIcons = workspace.customIcons
                        )
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    HomeScreen(
                        settings = settings,
                        workspace = workspace,
                        installedApps = installedApps,
                        iconCache = vanguardApp.iconCache,
                        widgetHost = vanguardApp.widgetHost,
                        notificationBadges = notificationBadges,
                        onCurrentPageChanged = { currentHomePage = it },
                        onLaunchApp = { app -> vanguardApp.appRepository.launchApp(app) },
                        onAppLongPress = { app, item -> contextMenuTarget = app to item },
                        onOpenFolder = { folder -> openFolderId = folder.id },
                        onFolderLongPress = { folder ->
                            if (settings.lockHomeScreen) {
                                Toast.makeText(this@MainActivity, "Home screen is locked", Toast.LENGTH_SHORT).show()
                            } else {
                                openFolderId = folder.id
                            }
                        },
                        onUpdateHomeItem = { updated ->
                            if (settings.lockHomeScreen) {
                                Toast.makeText(this@MainActivity, "Home screen is locked", Toast.LENGTH_SHORT).show()
                            } else {
                                scope.launch {
                                    val ok = vanguardApp.workspaceRepository.updateHomeItem(
                                        updated = updated,
                                        columns = settings.homeColumns,
                                        rows = settings.homeRows,
                                        allowOverlap = settings.allowOverlappingWidgets
                                    )
                                    if (!ok) {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Space occupied (enable overlapping widgets to stack items)",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        },
                        onDropHomeItem = { item, targetPage, targetCol, targetRow ->
                            if (!settings.lockHomeScreen) {
                                scope.launch {
                                    val ok = vanguardApp.workspaceRepository.dropHomeItem(
                                        draggedId = item.id,
                                        targetPage = targetPage,
                                        targetCol = targetCol,
                                        targetRow = targetRow,
                                        columns = settings.homeColumns,
                                        rows = settings.homeRows,
                                        allowOverlap = settings.allowOverlappingWidgets
                                    )
                                    if (!ok) {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Cannot drop here (occupied by widget)",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        },
                        onRemoveHomeItem = { item ->
                            if (!settings.lockHomeScreen) {
                                if (item.appWidgetId >= 0) {
                                    vanguardApp.widgetHost.deleteAppWidgetId(item.appWidgetId)
                                }
                                scope.launch { vanguardApp.workspaceRepository.removeHomeItem(item.id) }
                            }
                        },
                        onDoubleTap = {
                            vanguardApp.gestureExecutor.execute(
                                settings.gestureDoubleTap,
                                settings.sleepMode,
                                gestureCallbacks
                            )
                        },
                        onSwipeUp = {
                            vanguardApp.gestureExecutor.execute(
                                settings.gestureSwipeUp,
                                settings.sleepMode,
                                gestureCallbacks
                            )
                        },
                        onSwipeDown = {
                            vanguardApp.gestureExecutor.execute(
                                settings.gestureSwipeDown,
                                settings.sleepMode,
                                gestureCallbacks
                            )
                        },
                        onTwoFingerSwipeUp = {
                            vanguardApp.gestureExecutor.execute(
                                settings.gestureTwoFingerSwipeUp,
                                settings.sleepMode,
                                gestureCallbacks
                            )
                        },
                        onTwoFingerSwipeDown = {
                            vanguardApp.gestureExecutor.execute(
                                settings.gestureTwoFingerSwipeDown,
                                settings.sleepMode,
                                gestureCallbacks
                            )
                        },
                        onOpenWallpaperPicker = { openWallpaperPicker() },
                        onOpenWidgetPicker = { showWidgetPicker = true },
                        onAddFolder = {
                            scope.launch {
                                val starterKeys = installedApps.take(4).map { it.componentKey }
                                vanguardApp.workspaceRepository.createEmptyOrPopulatedFolder(
                                    page = currentHomePage,
                                    folderName = "Folder",
                                    componentKeys = starterKeys,
                                    columns = settings.homeColumns,
                                    rows = settings.homeRows,
                                    allowOverlap = settings.allowOverlappingWidgets
                                )
                            }
                        },
                        onOpenSettings = { openSettings() },
                        drawerDragHoverCell = drawerDragHoverCell,
                        onGridMetricsChanged = { metrics -> homeGridMetrics = metrics },
                        modifier = Modifier.vanguardContentBlur(
                            blurIntensityPercent = activeBlurPercent,
                            crossWindowBlurActive = crossWindowBlurSupported
                        )
                    )

                    val hostBottomInsetDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

                    // App Drawer hosted in dedicated 120fps SurfaceFlinger blur-behind Dialog
                    if (isDrawerOpen) {
                        BlurredWallpaperOverlayDialog(
                            blurIntensityPercent = if (isDraggingFromDrawer) 0 else settings.drawerBlurIntensity,
                            refreshRateController = refreshRateController,
                            showStatusBar = settings.showStatusBar,
                            darkStatusBar = settings.darkStatusBar,
                            onDismissRequest = {
                                isDraggingFromDrawer = false
                                drawerDragHoverCell = null
                                isDrawerOpen = false
                                focusDrawerSearch = false
                            }
                        ) {
                            AppDrawerOverlay(
                                settings = settings,
                                allApps = installedApps,
                                hasWorkProfile = hasWorkProfile,
                                hiddenKeys = workspace.hiddenComponentKeys,
                                customTabs = workspace.customDrawerTabs,
                                customIcons = workspace.customIcons,
                                notificationBadges = notificationBadges,
                                iconCache = vanguardApp.iconCache,
                                forceFocusSearch = focusDrawerSearch,
                                onDismiss = {
                                    isDraggingFromDrawer = false
                                    drawerDragHoverCell = null
                                    isDrawerOpen = false
                                    focusDrawerSearch = false
                                },
                                onLaunchApp = { app -> vanguardApp.appRepository.launchApp(app) },
                                onAppLongPress = { app -> contextMenuTarget = app to null },
                                onAddCustomTab = { showCustomTabDialog = true },
                                onUserScrollOrTouch = { refreshRateController.notifyLauncherActivity() },
                                fallbackBottomInsetDp = hostBottomInsetDp,
                                homeGridMetrics = homeGridMetrics,
                                onDraggingToHomeStateChanged = { draggingOut ->
                                    isDraggingFromDrawer = draggingOut
                                    if (!draggingOut) drawerDragHoverCell = null
                                },
                                onDrawerDragHoverCellChanged = { cell ->
                                    drawerDragHoverCell = cell
                                },
                                onDropAppToHome = { app, displayCol, displayRow ->
                                    val m = homeGridMetrics
                                    val portraitRect = HomeGridTransform.displayToPortrait(
                                        displayCol = displayCol,
                                        displayRow = displayRow,
                                        displaySpanX = 1,
                                        displaySpanY = 1,
                                        portraitCols = m.portraitCols,
                                        portraitRows = m.portraitRows,
                                        isLandscape = m.isLandscape,
                                        displayRotation = m.displayRotation
                                    )
                                    scope.launch {
                                        val placed = vanguardApp.workspaceRepository.dropNewAppOnHome(
                                            app = app,
                                            targetPage = currentHomePage,
                                            targetCol = portraitRect.col,
                                            targetRow = portraitRect.row,
                                            columns = settings.homeColumns,
                                            rows = settings.homeRows,
                                            allowOverlap = settings.allowOverlappingWidgets
                                        )
                                        if (!placed) {
                                            Toast.makeText(
                                                this@MainActivity,
                                                "No free space on this page",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            )
                        }
                    }

                    // Expanded Folder hosted in dedicated 120fps SurfaceFlinger blur-behind Dialog
                    if (activeFolder != null) {
                        BlurredWallpaperOverlayDialog(
                            blurIntensityPercent = settings.folderBlurIntensity,
                            refreshRateController = refreshRateController,
                            showStatusBar = settings.showStatusBar,
                            darkStatusBar = settings.darkStatusBar,
                            onDismissRequest = { openFolderId = null }
                        ) {
                            FolderOverlay(
                                folder = activeFolder,
                                allApps = installedApps,
                                settings = settings,
                                iconCache = vanguardApp.iconCache,
                                customIcons = workspace.customIcons,
                                notificationBadges = notificationBadges,
                                onDismiss = { openFolderId = null },
                                onLaunchApp = { app -> vanguardApp.appRepository.launchApp(app) },
                                onAppLongPress = { app -> contextMenuTarget = app to null },
                                onRenameFolder = { newName ->
                                    scope.launch {
                                        vanguardApp.workspaceRepository.renameFolder(activeFolder.id, newName)
                                    }
                                },
                                onUpdateFolderApps = { keys ->
                                    scope.launch {
                                        vanguardApp.workspaceRepository.updateFolderApps(activeFolder.id, keys)
                                        if (keys.isEmpty()) openFolderId = null
                                    }
                                }
                            )
                        }
                    }

                    // Widget Picker Sheet
                    if (showWidgetPicker) {
                        WidgetPickerSheet(
                            widgetHost = vanguardApp.widgetHost,
                            columns = settings.homeColumns,
                            rows = settings.homeRows,
                            onDismiss = { showWidgetPicker = false },
                            onSelectWidget = { info -> beginAddWidget(info) }
                        )
                    }

                    // Custom Drawer Tab Creator
                    if (showCustomTabDialog) {
                        CustomTabEditorDialog(
                            initialTab = null,
                            allApps = installedApps,
                            onDismiss = { showCustomTabDialog = false },
                            onSave = { tab ->
                                scope.launch { vanguardApp.workspaceRepository.addOrUpdateCustomTab(tab) }
                            }
                        )
                    }

                    // App Long-Press Context Sheet
                    val menuTarget = contextMenuTarget
                    if (menuTarget != null) {
                        val (app, homeItem) = menuTarget
                        val notifs = notificationPreviews[app.packageName].orEmpty()
                        val isHidden = workspace.hiddenComponentKeys.contains(app.componentKey)

                        AppContextSheet(
                            app = app,
                            notifications = notifs,
                            drawerBackgroundColor = settings.drawerBackgroundColor,
                            drawerBackgroundTransparency = settings.drawerBackgroundTransparency,
                            drawerBlurIntensity = settings.drawerBlurIntensity,
                            isOnHomeScreen = homeItem != null,
                            isHomeLocked = settings.lockHomeScreen,
                            onDismiss = { contextMenuTarget = null },
                            onAddToHome = if (homeItem == null) {
                                {
                                    scope.launch {
                                        val placed = vanguardApp.workspaceRepository.addAppToHome(
                                            app = app,
                                            page = currentHomePage,
                                            columns = settings.homeColumns,
                                            rows = settings.homeRows,
                                            allowOverlap = settings.allowOverlappingWidgets
                                        )
                                        if (placed) {
                                            isDrawerOpen = false
                                            Toast.makeText(this@MainActivity, "Added ${app.label} to Home", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(this@MainActivity, "No free space on this page", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            } else null,
                            onRemoveFromHome = if (homeItem != null) {
                                {
                                    scope.launch { vanguardApp.workspaceRepository.removeHomeItem(homeItem.id) }
                                }
                            } else null,
                            onCreateFolderWithApp = {
                                scope.launch {
                                    if (homeItem != null) {
                                        vanguardApp.workspaceRepository.createFolderFromApps(
                                            firstItemId = homeItem.id,
                                            secondAppComponentKey = app.componentKey,
                                            folderName = app.label
                                        )
                                    } else {
                                        vanguardApp.workspaceRepository.createEmptyOrPopulatedFolder(
                                            page = currentHomePage,
                                            folderName = app.label,
                                            componentKeys = listOf(app.componentKey),
                                            columns = settings.homeColumns,
                                            rows = settings.homeRows,
                                            allowOverlap = settings.allowOverlappingWidgets
                                        )
                                        isDrawerOpen = false
                                    }
                                }
                            },
                            onEditIcon = { iconCustomizeApp = app },
                            onToggleHide = {
                                scope.launch {
                                    vanguardApp.workspaceRepository.setAppHidden(app.componentKey, !isHidden)
                                }
                            },
                            isHidden = isHidden,
                            onAppInfo = { vanguardApp.appRepository.openAppInfo(app) },
                            onUninstall = { vanguardApp.appRepository.requestUninstall(app) }
                        )
                    }

                    // Per-app Icon Customizer Dialog
                    val editingApp = iconCustomizeApp
                    if (editingApp != null) {
                        CustomIconPickerDialog(
                            app = editingApp,
                            iconPackManager = vanguardApp.iconPackManager,
                            iconCache = vanguardApp.iconCache,
                            hasExistingOverride = workspace.customIcons.containsKey(editingApp.componentKey),
                            onDismiss = { iconCustomizeApp = null },
                            onSelectOverride = { override ->
                                scope.launch { vanguardApp.workspaceRepository.setCustomIcon(override) }
                            },
                            onResetOverride = {
                                scope.launch {
                                    vanguardApp.workspaceRepository.removeCustomIcon(editingApp.componentKey)
                                    vanguardApp.iconCache.clear()
                                }
                            }
                        )
                    }

                    // Screen-timeout sleep black scrim (tap anywhere to wake)
                    if (isScreenTimeoutSleep) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black)
                                .clickable { exitScreenTimeoutSleep() }
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching { vanguardApp.widgetHost.startListening() }
    }

    override fun onStop() {
        super.onStop()
        runCatching { vanguardApp.widgetHost.stopListening() }
        if (isScreenTimeoutSleep) exitScreenTimeoutSleep()
    }

    override fun onDestroy() {
        if (::refreshRateController.isInitialized) {
            refreshRateController.detach()
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            if (isScreenTimeoutSleep) {
                exitScreenTimeoutSleep()
                return
            }
            if (isDrawerOpen || openFolderId != null) {
                isDrawerOpen = false
                focusDrawerSearch = false
                openFolderId = null
            } else {
                // Already resting on Home screen -> execute configured Home Button gesture
                val s = vanguardApp.settingsRepository.settings.value
                vanguardApp.gestureExecutor.execute(
                    binding = s.gestureHomeButton,
                    sleepMode = s.sleepMode,
                    callbacks = gestureCallbacks
                )
            }
        }
    }

    private fun applySystemBarSettings(showStatusBar: Boolean, darkStatusBar: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (showStatusBar) {
            controller.show(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.statusBars())
        }
        // darkStatusBar = true -> dark status bar icons (light appearance flag = true)
        controller.isAppearanceLightStatusBars = darkStatusBar
    }

    private fun setDimBrightness(dim: Boolean) {
        val lp = window.attributes
        lp.screenBrightness = if (dim) 0.01f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
    }

    private fun exitScreenTimeoutSleep() {
        isScreenTimeoutSleep = false
        setDimBrightness(dim = false)
    }

    private fun openWallpaperPicker() {
        val intent = Intent(Intent.ACTION_SET_WALLPAPER)
        runCatching { startActivity(Intent.createChooser(intent, "Choose wallpaper")) }
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private fun beginAddWidget(info: AppWidgetProviderInfo) {
        val host = vanguardApp.widgetHost
        val widgetId = host.allocateAppWidgetId()
        pendingWidgetId = widgetId
        pendingWidgetInfo = info

        val bound = host.appWidgetManager.bindAppWidgetIdIfAllowed(widgetId, info.provider)
        if (bound) {
            configureOrAttachWidget(widgetId, info)
        } else {
            val bindIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            }
            bindWidgetLauncher.launch(bindIntent)
        }
    }

    private fun configureOrAttachWidget(widgetId: Int, info: AppWidgetProviderInfo) {
        if (info.configure != null) {
            val configIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                component = info.configure
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            }
            runCatching { configureWidgetLauncher.launch(configIntent) }
                .onFailure {
                    attachWidgetToWorkspace(widgetId, info)
                    clearPendingWidget()
                }
        } else {
            attachWidgetToWorkspace(widgetId, info)
            clearPendingWidget()
        }
    }

    private fun attachWidgetToWorkspace(widgetId: Int, info: AppWidgetProviderInfo) {
        val s = vanguardApp.settingsRepository.settings.value
        val (spanX, spanY) = vanguardApp.widgetHost.computeDefaultSpans(
            info = info,
            columns = s.homeColumns,
            rows = s.homeRows,
            density = resources.displayMetrics.density
        )
        lifecycleScope.launch {
            vanguardApp.workspaceRepository.addWidgetToHome(
                appWidgetId = widgetId,
                providerFlat = info.provider.flattenToString(),
                page = currentHomePage,
                spanX = spanX,
                spanY = spanY,
                columns = s.homeColumns,
                rows = s.homeRows,
                allowOverlap = s.allowOverlappingWidgets
            )
        }
    }

    private fun clearPendingWidget() {
        pendingWidgetId = -1
        pendingWidgetInfo = null
    }
}
