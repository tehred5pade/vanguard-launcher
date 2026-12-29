package com.vanguard.launcher.ui.drawer

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vanguard.launcher.data.model.CustomDrawerTab
import com.vanguard.launcher.data.model.CustomIconOverride
import com.vanguard.launcher.data.model.InstalledApp
import com.vanguard.launcher.data.model.LauncherSettings
import com.vanguard.launcher.data.model.SearchBarPosition
import com.vanguard.launcher.domain.apps.IconCache
import com.vanguard.launcher.ui.components.AppIconTile
import com.vanguard.launcher.ui.components.vanguardContentBlur
import kotlinx.coroutines.launch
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
    onAddCustomTab: () -> Unit
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val gridState = rememberLazyGridState()

    var query by remember { mutableStateOf("") }
    var selectedTabId by remember { mutableStateOf(DrawerTabItem.Personal.id) }

    // Interactive swipe-down-to-close offset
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

    // NestedScrollConnection allows pulling down smoothly at the top of the app list to return Home
    val swipeDownConnection = remember(dismissThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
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
        val trimmed = query.trim().lowercase()
        if (trimmed.isNotEmpty()) {
            allApps.filter { app ->
                val isHidden = hiddenKeys.contains(app.componentKey)
                val allowed = !isHidden || settings.drawerHiddenAppsSearchable
                allowed && (app.label.lowercase().contains(trimmed) || app.packageName.lowercase().contains(trimmed))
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

    val iconSizeDp = (52f * (settings.drawerIconSizePercent / 100f)).dp
    val cellHeightDp = (94f * (settings.drawerRowHeightPercent / 100f)).dp

    /**
     * Floating borderless glass pill search bar:
     * - Background transparency driven by `drawerSearchBarTransparency` (0% opaque .. 100% transparent)
     * - Frosted glass diffusion/blur driven by `drawerSearchBarBlurIntensity` (0..100%)
     * - Magnifying glass icon on left, zero placeholder words, no settings or close icons
     */
    @Composable
    fun FloatingGlassSearchBar(modifier: Modifier = Modifier) {
        val searchAlpha = (1f - (settings.drawerSearchBarTransparency.coerceIn(0, 100) / 100f))
        val searchBlurPct = settings.drawerSearchBarBlurIntensity.coerceIn(0, 100)
        val basePillColor = if (isLightSurface) Color(0xFFF0F2F7) else Color(0xFF1B1E24)
        val frostTintColor = if (isLightSurface) {
            Color.White.copy(alpha = (searchBlurPct / 100f) * 0.28f)
        } else {
            Color.White.copy(alpha = (searchBlurPct / 100f) * 0.10f)
        }
        val pillBlurDp = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && searchBlurPct > 0) {
            (searchBlurPct * 0.22f).dp
        } else {
            0.dp
        }

        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .height(50.dp)
                .clip(CircleShape)
        ) {
            // Frosted translucent backdrop layer (blurred independently so icon & typed text stay crisp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (pillBlurDp > 0.dp) {
                            Modifier.vanguardContentBlur(blurIntensityPercent = searchBlurPct, crossWindowBlurActive = false)
                        } else Modifier
                    )
                    .background(basePillColor.copy(alpha = searchAlpha))
                    .background(frostTintColor)
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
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
                        onValueChange = { query = it },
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
    }

    val topOverlayReserveDp = if (showSearch && settings.drawerSearchBarPosition == SearchBarPosition.TOP) 72.dp else 0.dp
    val bottomOverlayReserveDp = if (showSearch && settings.drawerSearchBarPosition == SearchBarPosition.BOTTOM) 76.dp else 24.dp

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
            .nestedScroll(swipeDownConnection)
            .pointerInput(Unit) {
                // Direct vertical drag on header / empty space also swipes down to return Home
                detectVerticalDragGestures(
                    onDragEnd = { settleOrDismiss() },
                    onDragCancel = { settleOrDismiss() },
                    onVerticalDrag = { change, dragAmount ->
                        if (dragAmount > 0f || dragOffsetY.value > 0f) {
                            change.consume()
                            scope.launch {
                                dragOffsetY.snapTo((dragOffsetY.value + dragAmount).coerceAtLeast(0f))
                            }
                        }
                    }
                )
            },
        color = bgColor
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Subtle top spacer if search bar floats at top + tab bar sits beneath it
                if (showTabBar && query.isBlank()) {
                    if (topOverlayReserveDp > 0.dp) {
                        Spacer(modifier = Modifier.height(topOverlayReserveDp))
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

                // App Grid (scrolls smoothly beneath the floating frosted-glass search bar!)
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
                        if (showTabBar && query.isBlank()) 0.dp else topOverlayReserveDp

                    LazyVerticalGrid(
                        state = gridState,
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
                        items(displayedApps, key = { it.componentKey }) { app ->
                            Box(
                                modifier = Modifier.height(cellHeightDp),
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
                                    onClick = {
                                        if (settings.drawerHapticFeedback) {
                                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                        }
                                        keyboardController?.hide()
                                        onDismiss()
                                        onLaunchApp(app)
                                    },
                                    onLongClick = {
                                        if (settings.drawerHapticFeedback) {
                                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        }
                                        onAppLongPress(app)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Floating Frosted Glass Search Pill (Top or Bottom) — zero words, no settings/close icons!
            if (showSearch) {
                FloatingGlassSearchBar(
                    modifier = Modifier.align(
                        if (settings.drawerSearchBarPosition == SearchBarPosition.TOP) {
                            Alignment.TopCenter
                        } else {
                            Alignment.BottomCenter
                        }
                    )
                )
            }
        }
    }
}
