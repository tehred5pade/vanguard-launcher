package com.vanguard.launcher.ui.drawer

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.vanguard.launcher.data.model.CustomDrawerTab
import com.vanguard.launcher.data.model.CustomIconOverride
import com.vanguard.launcher.data.model.InstalledApp
import com.vanguard.launcher.data.model.LauncherSettings
import com.vanguard.launcher.data.model.SearchBarPosition
import com.vanguard.launcher.domain.apps.IconCache
import com.vanguard.launcher.ui.components.AppIconTile
import com.vanguard.launcher.ui.home.HomeGridMetrics
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

private sealed interface DrawerTabItem {
    val id: String
    val label: String

    data object Personal : DrawerTabItem {
        override val id = "__personal__"
        override val label = "Personal"
    }

    data object Work : DrawerTabItem {
        override val id = "__work__"
        override val label = "Work"
    }

    data class Custom(val tab: CustomDrawerTab) : DrawerTabItem {
        override val id = tab.id
        override val label = tab.name
    }
}

@Composable
fun AppDrawerOverlay(
    settings: LauncherSettings,
    allApps: List<InstalledApp>,
    hasWorkProfile: Boolean,
    hiddenKeys: Set<String>,
    customTabs: List<CustomDrawerTab>,
    customIcons: Map<String, CustomIconOverride>,
    notificationBadges: Map<String, Int>,
    iconCache: IconCache,
    forceFocusSearch: Boolean,
    onDismiss: () -> Unit,
    onLaunchApp: (InstalledApp) -> Unit,
    onAppLongPress: (InstalledApp) -> Unit,
    onAddCustomTab: () -> Unit,
    onUserScrollOrTouch: () -> Unit = {},
    fallbackBottomInsetDp: Dp = 0.dp,
    homeGridMetrics: HomeGridMetrics = HomeGridMetrics(),
    onDraggingToHomeStateChanged: (Boolean) -> Unit = {},
    onDrawerDragHoverCellChanged: (Pair<Int, Int>?) -> Unit = {},
    onDropAppToHome: (app: InstalledApp, displayCol: Int, displayRow: Int) -> Unit = { _, _, _ -> }
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val gridState = rememberLazyGridState()
    val latestOnActivity by rememberUpdatedState(onUserScrollOrTouch)
    val latestHomeMetrics by rememberUpdatedState(homeGridMetrics)
    val latestOnDraggingOut by rememberUpdatedState(onDraggingToHomeStateChanged)
    val latestOnHoverCell by rememberUpdatedState(onDrawerDragHoverCellChanged)
    val latestOnDropToHome by rememberUpdatedState(onDropAppToHome)
    val latestOnLaunchApp by rememberUpdatedState(onLaunchApp)
    val latestOnAppLongPress by rememberUpdatedState(onAppLongPress)
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestSettings by rememberUpdatedState(settings)

    var query by remember { mutableStateOf("") }
    var selectedTabId by remember { mutableStateOf(DrawerTabItem.Personal.id) }

    // Lawnchair drag-out-to-home state: when dragging an app from drawer, fade drawer out so Home Screen shines through!
    var draggingOutApp by remember { mutableStateOf<InstalledApp?>(null) }
    var draggingOutFingerRootPx by remember { mutableStateOf(Offset.Zero) }
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    // RenderThread-only swipe-down-to-close offset (zero layout invalidation during drag)
    val dragOffsetY = remember { Animatable(0f) }
    val dismissThresholdPx = with(density) { 100.dp.toPx() }

    fun dismissDrawer() {
        if (settings.drawerHapticFeedback) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        keyboardController?.hide()
        onDismiss()
    }

    fun settleOrDismiss(velocityY: Float = 0f) {
        val current = dragOffsetY.value
        if (current >= dismissThresholdPx || (velocityY > 650f && current > 12f)) {
            dismissDrawer()
        } else if (current > 0f) {
            scope.launch {
                dragOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                )
            }
        }
    }

    // NestedScrollConnection keeps refresh rate boosted during scroll/fling & handles pull-down-to-close
    val swipeDownConnection = remember(dismissThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                latestOnActivity()
                if (source == NestedScrollSource.UserInput && available.y < 0f && dragOffsetY.value > 0f) {
                    val consumedY = available.y.coerceAtLeast(-dragOffsetY.value)
                    scope.launch { dragOffsetY.snapTo((dragOffsetY.value + consumedY).coerceAtLeast(0f)) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    val atTop = gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0
                    if (atTop || dragOffsetY.value > 0f) {
                        scope.launch { dragOffsetY.snapTo((dragOffsetY.value + available.y).coerceAtLeast(0f)) }
                        return Offset(0f, available.y)
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                latestOnActivity()
                if (dragOffsetY.value > 0f) {
                    settleOrDismiss(velocityY = available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (dragOffsetY.value > 0f) {
                    settleOrDismiss(velocityY = available.y)
                }
                return Velocity.Zero
            }
        }
    }

    val tabs = remember(hasWorkProfile, customTabs) {
        buildList<DrawerTabItem> {
            add(DrawerTabItem.Personal)
            if (hasWorkProfile) add(DrawerTabItem.Work)
            customTabs.forEach { add(DrawerTabItem.Custom(it)) }
        }
    }

    LaunchedEffect(tabs) {
        if (tabs.none { it.id == selectedTabId }) {
            selectedTabId = DrawerTabItem.Personal.id
        }
    }

    LaunchedEffect(forceFocusSearch, settings.drawerAutoShowKeyboard) {
        if (settings.drawerHapticFeedback) {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
        val shouldFocus = forceFocusSearch || (settings.drawerShowSearchBar && settings.drawerAutoShowKeyboard)
        if (shouldFocus) {
            runCatching {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
        }
    }

    // Combine chosen drawer color with the dedicated transparency slider (0% opaque .. 100% transparent)
    val baseBgColor = Color(settings.drawerBackgroundColor.toInt())
    val effectiveAlpha = (1f - (settings.drawerBackgroundTransparency.coerceIn(0, 100) / 100f))
    val bgColor = baseBgColor.copy(alpha = effectiveAlpha)
    val tabBarBgColor = Color(settings.drawerTabBarBackgroundColor.toInt())
    val isLightSurface = baseBgColor.luminance() > 0.55f && effectiveAlpha > 0.45f
    val contentColor = if (isLightSurface) Color(0xFF151820) else Color.White

    val showSearch = settings.drawerShowSearchBar || forceFocusSearch
    val showTabBar = settings.drawerShowTabs && (hasWorkProfile || customTabs.isNotEmpty())

    val displayedApps = remember(
        allApps,
        hiddenKeys,
        query,
        selectedTabId,
        customTabs,
        settings.drawerHiddenAppsSearchable
    ) {
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            allApps.filter { app ->
                val isHidden = hiddenKeys.contains(app.componentKey)
                val allowed = !isHidden || settings.drawerHiddenAppsSearchable
                allowed && app.label.trim().startsWith(trimmed, ignoreCase = true)
            }
        } else {
            val nonHidden = allApps.filterNot { hiddenKeys.contains(it.componentKey) }
            when (selectedTabId) {
                DrawerTabItem.Personal.id -> nonHidden.filter { !it.isWorkProfile }
                DrawerTabItem.Work.id -> nonHidden.filter { it.isWorkProfile }
                else -> {
                    val tab = customTabs.firstOrNull { it.id == selectedTabId }
                    if (tab == null) nonHidden
                    else {
                        val set = tab.componentKeys.toSet()
                        nonHidden.filter { set.contains(it.componentKey) }
                    }
                }
            }
        }
    }

    val iconSizeDp = remember(settings.drawerIconSizePercent) {
        (52f * (settings.drawerIconSizePercent / 100f)).dp
    }
    val minSafeCellHeightDp = remember(iconSizeDp, settings.drawerShowLabels, settings.drawerLabelSizeSp) {
        iconSizeDp + if (settings.drawerShowLabels) (settings.drawerLabelSizeSp + 16).dp else 12.dp
    }
    val cellHeightDp = remember(settings.drawerRowHeightPercent, minSafeCellHeightDp) {
        maxOf((94f * (settings.drawerRowHeightPercent / 100f)).dp, minSafeCellHeightDp)
    }

    val dialogStatusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val dialogBottomInsetDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val safeBottomInsetDp = maxOf(dialogBottomInsetDp, fallbackBottomInsetDp)

    // Precomputed zero-overhead frosted glass brush for the floating search bar (zero extra RenderNode blur pass!)
    val searchAlpha = (1f - (settings.drawerSearchBarTransparency.coerceIn(0, 100) / 100f))
    val searchFrost = (settings.drawerSearchBarBlurIntensity.coerceIn(0, 100) / 100f)
    val searchPillBrush = remember(isLightSurface, searchAlpha, searchFrost) {
        val base = if (isLightSurface) Color(0xFFF0F2F7) else Color(0xFF1B1E24)
        val topTint = if (isLightSurface) {
            Color.White.copy(alpha = (searchAlpha * 0.25f + searchFrost * 0.30f).coerceIn(0f, 0.85f))
        } else {
            Color.White.copy(alpha = (searchFrost * 0.14f).coerceIn(0f, 0.22f))
        }
        Brush.verticalGradient(
            colors = listOf(
                Color(
                    red = (base.red + topTint.red * topTint.alpha).coerceIn(0f, 1f),
                    green = (base.green + topTint.green * topTint.alpha).coerceIn(0f, 1f),
                    blue = (base.blue + topTint.blue * topTint.alpha).coerceIn(0f, 1f),
                    alpha = (searchAlpha + searchFrost * 0.12f * (1f - searchAlpha)).coerceIn(0f, 1f)
                ),
                base.copy(alpha = searchAlpha)
            )
        )
    }

    val topOverlayReserveDp = if (showSearch && settings.drawerSearchBarPosition == SearchBarPosition.TOP) 72.dp else 0.dp
    // Generous bottom scroll clearance (+ system navigation bar inset) so bottom-row labels are never cut off
    val bottomOverlayReserveDp = (if (showSearch && settings.drawerSearchBarPosition == SearchBarPosition.BOTTOM) 96.dp else 48.dp) + safeBottomInsetDp

    val isDraggingOut = draggingOutApp != null

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootCoords = it }
            .graphicsLayer { translationY = if (isDraggingOut) 0f else dragOffsetY.value }
            .nestedScroll(swipeDownConnection)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { latestOnActivity() },
                    onDragEnd = { if (draggingOutApp == null) settleOrDismiss() },
                    onDragCancel = { if (draggingOutApp == null) settleOrDismiss() },
                    onVerticalDrag = { change, dragAmount ->
                        if (draggingOutApp != null) return@detectVerticalDragGestures
                        latestOnActivity()
                        if (dragAmount > 0f || dragOffsetY.value > 0f) {
                            change.consume()
                            scope.launch {
                                dragOffsetY.snapTo((dragOffsetY.value + dragAmount).coerceAtLeast(0f))
                            }
                        }
                    }
                )
            },
        color = if (isDraggingOut) Color.Transparent else bgColor
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (isDraggingOut) 0f else 1f)
            ) {
                if (showTabBar && query.isBlank()) {
                    val tabTopSpacer = dialogStatusBarTopDp + topOverlayReserveDp
                    if (tabTopSpacer > 0.dp) {
                        Spacer(modifier = Modifier.height(tabTopSpacer))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(tabBarBgColor)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(tabs, key = { it.id }) { tab ->
                                val selected = tab.id == selectedTabId
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                            else Color.Transparent
                                        )
                                        .clickable {
                                            latestOnActivity()
                                            if (settings.drawerHapticFeedback) {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            }
                                            selectedTabId = tab.id
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) MaterialTheme.colorScheme.primary else contentColor.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onAddCustomTab,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Add,
                                contentDescription = "Add custom tab",
                                tint = contentColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // 120fps-optimized App Grid
                if (displayedApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (query.isNotBlank()) "No apps match \"$query\"" else "No apps in this tab",
                            style = MaterialTheme.typography.bodyLarge,
                            color = contentColor.copy(alpha = 0.65f)
                        )
                    }
                } else {
                    val gridTopPad = settings.drawerTopPaddingDp.dp +
                        if (showTabBar && query.isBlank()) 0.dp else (dialogStatusBarTopDp + topOverlayReserveDp)

                    LazyVerticalGrid(
                        state = gridState,
                        userScrollEnabled = !isDraggingOut,
                        columns = GridCells.Fixed(settings.drawerColumns.coerceIn(3, 10)),
                        contentPadding = PaddingValues(
                            start = settings.drawerHorizontalPaddingDp.dp,
                            end = settings.drawerHorizontalPaddingDp.dp,
                            top = gridTopPad,
                            bottom = bottomOverlayReserveDp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        items(
                            items = displayedApps,
                            key = { it.componentKey },
                            contentType = { "drawer_app" }
                        ) { app ->
                            var cellCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                            Box(
                                modifier = Modifier
                                    .height(cellHeightDp)
                                    .onGloballyPositioned { cellCoords = it }
                                    .pointerInput(app.componentKey) {
                                        val touchSlop = viewConfiguration.touchSlop
                                        val longPressMs = viewConfiguration.longPressTimeoutMillis.coerceIn(350L, 450L)

                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val downPos = down.position
                                            val touchDownUptime = SystemClock.uptimeMillis()

                                            // Phase 1 (0 -> ~400ms): tap to launch, swipe to scroll, hold for menu or drag-to-home
                                            var releasedQuickly = false
                                            var swipedToScroll = false
                                            while (true) {
                                                val remaining = longPressMs - (SystemClock.uptimeMillis() - touchDownUptime)
                                                if (remaining <= 0L) break
                                                val ev = withTimeoutOrNull(remaining) {
                                                    awaitPointerEvent(PointerEventPass.Main)
                                                } ?: break
                                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                if (!ch.pressed) {
                                                    releasedQuickly = true
                                                    ch.consume()
                                                    break
                                                }
                                                if (hypot(ch.position.x - downPos.x, ch.position.y - downPos.y) > touchSlop) {
                                                    swipedToScroll = true
                                                    break
                                                }
                                            }

                                            if (releasedQuickly) {
                                                if (latestSettings.drawerHapticFeedback) {
                                                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                                }
                                                keyboardController?.hide()
                                                latestOnDismiss()
                                                latestOnLaunchApp(app)
                                                return@awaitEachGesture
                                            }
                                            if (swipedToScroll) {
                                                return@awaitEachGesture
                                            }

                                            // ~400ms reached -> buzz! Lift without moving for context menu, OR drag to place on Home!
                                            if (latestSettings.drawerHapticFeedback) {
                                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                            }
                                            val canDragToHome = !latestSettings.lockHomeScreen
                                            var didDragToHome = false
                                            var lastHoverCell: Pair<Int, Int>? = null

                                            fun computeHomeCell(winPos: Offset): Pair<Int, Int>? {
                                                val m = latestHomeMetrics
                                                if (m.widthPx <= 0f || m.heightPx <= 0f) return null
                                                val cellW = m.widthPx / m.displayCols.coerceAtLeast(1)
                                                val cellH = m.heightPx / m.displayRows.coerceAtLeast(1)
                                                val c = ((winPos.x - m.topLeftWindowPx.x) / cellW).toInt()
                                                    .coerceIn(0, m.displayCols - 1)
                                                val r = ((winPos.y - m.topLeftWindowPx.y) / cellH).toInt()
                                                    .coerceIn(0, m.displayRows - 1)
                                                return c to r
                                            }

                                            try {
                                                while (true) {
                                                    val ev = awaitPointerEvent(PointerEventPass.Main)
                                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                    ch.consume()
                                                    if (!ch.pressed) break

                                                    val disp = ch.position - downPos
                                                    if (!didDragToHome && canDragToHome && hypot(disp.x, disp.y) > touchSlop) {
                                                        didDragToHome = true
                                                        keyboardController?.hide()
                                                        draggingOutApp = app
                                                        latestOnDraggingOut(true)
                                                    }
                                                    if (didDragToHome) {
                                                        val cCoords = cellCoords
                                                        val rCoords = rootCoords
                                                        if (cCoords != null && rCoords != null) {
                                                            val winPos = cCoords.localToWindow(ch.position)
                                                            draggingOutFingerRootPx = rCoords.windowToLocal(winPos)
                                                            val hover = computeHomeCell(winPos)
                                                            if (hover != lastHoverCell) {
                                                                lastHoverCell = hover
                                                                latestOnHoverCell(hover)
                                                                if (hover != null && latestSettings.drawerHapticFeedback) {
                                                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }

                                                if (!didDragToHome) {
                                                    latestOnAppLongPress(app)
                                                } else {
                                                    val dropCell = lastHoverCell ?: (0 to 0)
                                                    draggingOutApp = null
                                                    latestOnHoverCell(null)
                                                    latestOnDraggingOut(false)
                                                    latestOnDropToHome(app, dropCell.first, dropCell.second)
                                                    latestOnDismiss()
                                                }
                                            } finally {
                                                if (draggingOutApp?.componentKey == app.componentKey) {
                                                    draggingOutApp = null
                                                    latestOnHoverCell(null)
                                                    latestOnDraggingOut(false)
                                                }
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                AppIconTile(
                                    app = app,
                                    iconCache = iconCache,
                                    iconShape = settings.iconShape,
                                    iconPackPackage = settings.iconPackPackage,
                                    monochromeEnabled = settings.useMonochromeThemedIcons,
                                    customIconOverride = customIcons[app.componentKey],
                                    iconSizeDp = iconSizeDp,
                                    showLabel = settings.drawerShowLabels,
                                    labelSizeSp = settings.drawerLabelSizeSp,
                                    labelColor = contentColor,
                                    useTextShadow = false,
                                    notificationCount = notificationBadges[app.packageName] ?: 0,
                                    showNotificationDots = settings.showNotificationDots,
                                    showNotificationCount = settings.showNotificationCount,
                                    onClick = {},
                                    onLongClick = {},
                                    enableBuiltInClick = false
                                )
                            }
                        }
                    }
                }
            }

            // Floating Borderless Frosted Pill Search Bar (zero words, no settings/close icons, 120fps)
            if (showSearch && !isDraggingOut) {
                val isBottomSearch = settings.drawerSearchBarPosition == SearchBarPosition.BOTTOM
                Row(
                    modifier = Modifier
                        .align(
                            if (isBottomSearch) Alignment.BottomCenter else Alignment.TopCenter
                        )
                        .fillMaxWidth()
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = if (!isBottomSearch) 10.dp + dialogStatusBarTopDp else 10.dp,
                            bottom = if (isBottomSearch) 10.dp + safeBottomInsetDp else 10.dp
                        )
                        .height(50.dp)
                        .clip(CircleShape)
                        .background(searchPillBrush)
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "Search",
                        tint = contentColor.copy(alpha = 0.85f),
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = query,
                            onValueChange = {
                                latestOnActivity()
                                query = it
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = contentColor,
                                fontSize = 16.sp
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear search",
                                tint = contentColor.copy(alpha = 0.8f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Floating lifted app icon gliding 1:1 under finger while dragging out to the Home Screen!
            val liftedApp = draggingOutApp
            if (liftedApp != null) {
                val ghostSizeDp = iconSizeDp + 28.dp
                val halfGhostPx = with(density) { (ghostSizeDp / 2).toPx() }
                Box(
                    modifier = Modifier
                        .zIndex(100f)
                        .offset {
                            IntOffset(
                                (draggingOutFingerRootPx.x - halfGhostPx).roundToInt(),
                                (draggingOutFingerRootPx.y - halfGhostPx).roundToInt()
                            )
                        }
                        .size(ghostSizeDp)
                        .graphicsLayer {
                            scaleX = 1.15f
                            scaleY = 1.15f
                            alpha = 0.96f
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AppIconTile(
                        app = liftedApp,
                        iconCache = iconCache,
                        iconShape = settings.iconShape,
                        iconPackPackage = settings.iconPackPackage,
                        monochromeEnabled = settings.useMonochromeThemedIcons,
                        customIconOverride = customIcons[liftedApp.componentKey],
                        iconSizeDp = iconSizeDp,
                        showLabel = settings.homeShowLabels,
                        labelSizeSp = settings.homeLabelSizeSp,
                        labelColor = Color.White,
                        useTextShadow = true,
                        notificationCount = notificationBadges[liftedApp.packageName] ?: 0,
                        showNotificationDots = settings.showNotificationDots,
                        showNotificationCount = settings.showNotificationCount,
                        onClick = {},
                        onLongClick = {},
                        enableBuiltInClick = false
                    )
                }
            }
        }
    }
}
