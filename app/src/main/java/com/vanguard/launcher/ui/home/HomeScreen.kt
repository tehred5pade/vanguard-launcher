package com.vanguard.launcher.ui.home

import android.app.WallpaperManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.vanguard.launcher.data.model.HomeItem
import com.vanguard.launcher.data.model.HomeItemType
import com.vanguard.launcher.data.model.InstalledApp
import com.vanguard.launcher.data.model.LauncherSettings
import com.vanguard.launcher.data.model.PageIndicatorStyle
import com.vanguard.launcher.data.model.WorkspaceState
import com.vanguard.launcher.domain.apps.IconCache
import com.vanguard.launcher.domain.ataglance.AtAGlanceProvider
import com.vanguard.launcher.domain.widgets.VanguardWidgetHost
import com.vanguard.launcher.ui.components.AppIconTile
import com.vanguard.launcher.ui.components.FolderIconTile
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * Strictly dockless Pixel-inspired Home Screen:
 * - Only counts occupied home pages (empty pages without apps/folders/widgets are never counted)
 * - Customizable Page Indicator (Dots, Sliding bar, Expanding pill, Line segments + color & size)
 * - Interactive touch-and-hold Widget Resize Frame with draggable 4-edge arrow handles
 * - Optional toggleable left news/Discover page & At a Glance widget
 * - Touch gestures: double-tap, swipe up/down, two-finger swipe up/down, long-press menu
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    settings: LauncherSettings,
    workspace: WorkspaceState,
    installedApps: List<InstalledApp>,
    iconCache: IconCache,
    widgetHost: VanguardWidgetHost,
    notificationBadges: Map<String, Int>,
    onCurrentPageChanged: (Int) -> Unit,
    onLaunchApp: (InstalledApp) -> Unit,
    onAppLongPress: (InstalledApp, HomeItem) -> Unit,
    onOpenFolder: (HomeItem) -> Unit,
    onFolderLongPress: (HomeItem) -> Unit,
    onUpdateHomeItem: (HomeItem) -> Unit,
    onRemoveHomeItem: (HomeItem) -> Unit,
    onDoubleTap: () -> Unit,
    onSwipeUp: () -> Unit,
    onSwipeDown: () -> Unit,
    onTwoFingerSwipeUp: () -> Unit,
    onTwoFingerSwipeDown: () -> Unit,
    onOpenWallpaperPicker: () -> Unit,
    onOpenWidgetPicker: () -> Unit,
    onAddFolder: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current

    // Compact occupied pages so empty pages are never counted
    val compactedWorkspace = remember(workspace) { workspace.compacted() }
    val occupiedPageCount = compactedWorkspace.pageCount.coerceAtLeast(1)

    val hasLeftFeed = settings.showLeftFeed
    val pageOffset = if (hasLeftFeed) 1 else 0
    val totalPages = occupiedPageCount + pageOffset
    val pagerState = rememberPagerState(
        initialPage = pageOffset.coerceIn(0, totalPages - 1),
        pageCount = { totalPages }
    )

    var showHomeMenu by remember { mutableStateOf(false) }
    var editingWidgetId by remember { mutableStateOf<String?>(null) }
    var movingItem by remember { mutableStateOf<HomeItem?>(null) }

    // Keep wallpaper parallax synced with horizontal paging
    LaunchedEffect(pagerState.currentPage, pagerState.currentPageOffsetFraction, totalPages) {
        val logicalHomePage = (pagerState.currentPage - pageOffset).coerceIn(0, occupiedPageCount - 1)
        onCurrentPageChanged(logicalHomePage)
        val token = view.windowToken
        if (token != null && totalPages > 1) {
            val wm = runCatching { WallpaperManager.getInstance(context) }.getOrNull()
            val progress = ((pagerState.currentPage + pagerState.currentPageOffsetFraction) /
                (totalPages - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
            runCatching {
                wm?.setWallpaperOffsetSteps(1f / (totalPages - 1).coerceAtLeast(1), 1f)
                wm?.setWallpaperOffsets(token, progress, 0.5f)
            }
        }
    }

    // Periodic At a Glance refresh
    var glanceState by remember { mutableStateOf(AtAGlanceProvider.load(context)) }
    LaunchedEffect(settings.showAtAGlance) {
        while (settings.showAtAGlance) {
            glanceState = AtAGlanceProvider.load(context)
            delay(30_000L)
        }
    }

    val appsByKey = remember(installedApps) { installedApps.associateBy { it.componentKey } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(settings.lockHomeScreen, editingWidgetId) {
                detectTapGestures(
                    onDoubleTap = {
                        if (editingWidgetId == null) onDoubleTap()
                    },
                    onLongPress = {
                        editingWidgetId = null
                        movingItem = null
                        showHomeMenu = true
                    },
                    onTap = {
                        if (editingWidgetId != null) editingWidgetId = null
                    }
                )
            }
            .pointerInput(editingWidgetId) {
                // Skip home swipe gestures while actively dragging widget resize handles
                if (editingWidgetId != null) return@pointerInput
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    var maxPointers = 1
                    val startY = firstDown.position.y
                    val startX = firstDown.position.x
                    var lastY = startY
                    var lastX = startX

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size > maxPointers) maxPointers = pressed.size
                        if (pressed.isEmpty()) break
                        val avgY = pressed.map { it.position.y }.average().toFloat()
                        val avgX = pressed.map { it.position.x }.average().toFloat()
                        lastY = avgY
                        lastX = avgX
                    }

                    val dy = lastY - startY
                    val dx = lastX - startX
                    val threshold = 110f
                    if (abs(dy) > threshold && abs(dy) > abs(dx) * 1.25f) {
                        if (maxPointers >= 2) {
                            if (dy < 0) onTwoFingerSwipeUp() else onTwoFingerSwipeDown()
                        } else {
                            if (dy < 0) onSwipeUp() else onSwipeDown()
                        }
                    }
                }
            }
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = editingWidgetId == null,
            modifier = Modifier.fillMaxSize()
        ) { pagerIndex ->
            if (hasLeftFeed && pagerIndex == 0) {
                LeftFeedPage(
                    settings = settings,
                    onOpenSettings = onOpenSettings
                )
            } else {
                val homePageIndex = pagerIndex - pageOffset
                val pageItems = remember(compactedWorkspace.homeItems, homePageIndex) {
                    compactedWorkspace.homeItems.filter { it.page == homePageIndex }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (settings.showStatusBar) Modifier.statusBarsPadding() else Modifier)
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    // Optional At a Glance widget on primary home page
                    if (homePageIndex == 0 && settings.showAtAGlance) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { AtAGlanceProvider.openCalendar(context) }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = glanceState.dateLine,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                                maxLines = 1
                            )
                            Text(
                                text = glanceState.subtitle,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    shadow = Shadow(color = Color.Black.copy(alpha = 0.65f), blurRadius = 6f)
                                ),
                                color = Color.White.copy(alpha = 0.92f),
                                maxLines = 1
                            )
                        }
                    }

                    // Active Move banner if user chose to relocate an icon/folder
                    val activeMove = movingItem
                    if (activeMove != null && !settings.lockHomeScreen) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Tap any cell to place",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        text = "New page",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.clickable {
                                            val target = movingItem!!
                                            onUpdateHomeItem(target.copy(page = occupiedPageCount, col = 0, row = 0))
                                            movingItem = null
                                        }
                                    )
                                    Text(
                                        text = "Cancel",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.clickable { movingItem = null }
                                    )
                                }
                            }
                        }
                    }

                    // Dockless Full-Height Grid (3-10 columns x 3-10 rows)
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        val cols = settings.homeColumns.coerceIn(3, 10)
                        val rows = settings.homeRows.coerceIn(3, 10)
                        val cellW = maxWidth / cols
                        val cellH = maxHeight / rows
                        val iconSizeDp = (minOf(cellW.value, cellH.value) * 0.62f * (settings.homeIconSizePercent / 100f))
                            .coerceIn(24f, 88f).dp

                        // Tap-to-place target grid when moving an item
                        if (movingItem != null && !settings.lockHomeScreen) {
                            for (r in 0 until rows) {
                                for (c in 0 until cols) {
                                    Box(
                                        modifier = Modifier
                                            .offset(x = cellW * c, y = cellH * r)
                                            .size(width = cellW, height = cellH)
                                            .padding(2.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.White.copy(alpha = 0.12f))
                                            .clickable {
                                                val target = movingItem!!
                                                onUpdateHomeItem(target.copy(page = homePageIndex, col = c, row = r))
                                                movingItem = null
                                            }
                                    )
                                }
                            }
                        }

                        // Render Apps & Folders
                        pageItems.filter { it.type != HomeItemType.WIDGET }.forEach { item ->
                            val clampedCol = item.col.coerceIn(0, cols - 1)
                            val clampedRow = item.row.coerceIn(0, rows - 1)
                            Box(
                                modifier = Modifier
                                    .offset(x = cellW * clampedCol, y = cellH * clampedRow)
                                    .size(width = cellW, height = cellH)
                                    .padding(
                                        horizontal = settings.homeIconHorizontalPaddingDp.dp,
                                        vertical = settings.homeIconVerticalPaddingDp.dp
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                when (item.type) {
                                    HomeItemType.APP -> {
                                        val app = appsByKey[item.componentKey]
                                        if (app != null) {
                                            AppIconTile(
                                                app = app,
                                                iconCache = iconCache,
                                                iconShape = settings.iconShape,
                                                iconPackPackage = settings.iconPackPackage,
                                                monochromeEnabled = settings.useMonochromeThemedIcons,
                                                customIconOverride = compactedWorkspace.customIcons[app.componentKey],
                                                iconSizeDp = iconSizeDp,
                                                showLabel = settings.homeShowLabels,
                                                labelSizeSp = settings.homeLabelSizeSp,
                                                labelColor = Color.White,
                                                useTextShadow = true,
                                                notificationCount = notificationBadges[app.packageName] ?: 0,
                                                showNotificationDots = settings.showNotificationDots,
                                                showNotificationCount = settings.showNotificationCount,
                                                customLabel = item.customLabel,
                                                onClick = { onLaunchApp(app) },
                                                onLongClick = { onAppLongPress(app, item) }
                                            )
                                        }
                                    }
                                    HomeItemType.FOLDER -> {
                                        val folderApps = item.folderComponentKeys.mapNotNull { appsByKey[it] }
                                        val totalNotifs = folderApps.sumOf { notificationBadges[it.packageName] ?: 0 }
                                        FolderIconTile(
                                            folderName = item.folderName ?: "Folder",
                                            previewApps = folderApps,
                                            iconCache = iconCache,
                                            iconShape = settings.iconShape,
                                            iconPackPackage = settings.iconPackPackage,
                                            monochromeEnabled = settings.useMonochromeThemedIcons,
                                            customIcons = compactedWorkspace.customIcons,
                                            iconSizeDp = iconSizeDp,
                                            showLabel = settings.homeShowLabels,
                                            labelSizeSp = settings.homeLabelSizeSp,
                                            labelColor = Color.White,
                                            useTextShadow = true,
                                            totalNotifications = totalNotifs,
                                            showNotificationDots = settings.showNotificationDots,
                                            onClick = { onOpenFolder(item) },
                                            onLongClick = {
                                                if (!settings.lockHomeScreen) {
                                                    movingItem = item
                                                }
                                                onFolderLongPress(item)
                                            }
                                        )
                                    }
                                    HomeItemType.WIDGET -> Unit
                                }
                            }
                        }

                        // Render Widgets (active editing widget floats above via zIndex so resize arrows are unobstructed)
                        pageItems.filter { it.type == HomeItemType.WIDGET }.forEach { item ->
                            val clampedCol = item.col.coerceIn(0, cols - 1)
                            val clampedRow = item.row.coerceIn(0, rows - 1)
                            val spanX = item.spanX.coerceIn(1, cols - clampedCol)
                            val spanY = item.spanY.coerceIn(1, rows - clampedRow)
                            val wDp = cellW * spanX
                            val hDp = cellH * spanY
                            val isEditingThis = editingWidgetId == item.id

                            WidgetCellView(
                                item = item.copy(col = clampedCol, row = clampedRow, spanX = spanX, spanY = spanY),
                                widgetHost = widgetHost,
                                settings = settings,
                                cellWidthDp = cellW,
                                cellHeightDp = cellH,
                                widthDp = wDp,
                                heightDp = hDp,
                                isEditing = isEditingThis,
                                onRequestEdit = { editingWidgetId = item.id },
                                onFinishEdit = { editingWidgetId = null },
                                onResizeOrMove = { updated -> onUpdateHomeItem(updated) },
                                onRemove = {
                                    editingWidgetId = null
                                    onRemoveHomeItem(item)
                                },
                                modifier = Modifier
                                    .zIndex(if (isEditingThis) 10f else 1f)
                                    .offset(x = cellW * clampedCol, y = cellH * clampedRow)
                                    .size(width = wDp, height = hDp)
                            )
                        }
                    }

                    // Customizable Page Indicator (strictly dockless!)
                    if (settings.showPageIndicator && occupiedPageCount > 1) {
                        val fractionalHomePage = (
                            (pagerState.currentPage - pageOffset) + pagerState.currentPageOffsetFraction
                            ).coerceIn(0f, (occupiedPageCount - 1).toFloat())
                        PageIndicatorBar(
                            pageCount = occupiedPageCount,
                            currentPageFraction = fractionalHomePage,
                            style = settings.pageIndicatorStyle,
                            color = Color(settings.pageIndicatorColor.toInt()),
                            sizeDp = settings.pageIndicatorSizeDp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp, top = 4.dp)
                        )
                    }
                }
            }
        }
    }

    // Long-press Home Menu Sheet
    if (showHomeMenu) {
        ModalBottomSheet(
            onDismissRequest = { showHomeMenu = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Vanguard Home",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (settings.lockHomeScreen) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Locked",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        HomeMenuItem(Icons.Outlined.Wallpaper, "Wallpaper & style") {
                            showHomeMenu = false
                            onOpenWallpaperPicker()
                        }
                        if (!settings.lockHomeScreen) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            HomeMenuItem(Icons.Outlined.Widgets, "Widgets") {
                                showHomeMenu = false
                                onOpenWidgetPicker()
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            HomeMenuItem(Icons.Outlined.CreateNewFolder, "New folder") {
                                showHomeMenu = false
                                onAddFolder()
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        HomeMenuItem(Icons.Outlined.Settings, "Home settings") {
                            showHomeMenu = false
                            onOpenSettings()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PageIndicatorBar(
    pageCount: Int,
    currentPageFraction: Float,
    style: PageIndicatorStyle,
    color: Color,
    sizeDp: Int,
    modifier: Modifier = Modifier
) {
    val activeColor = color
    val inactiveColor = color.copy(alpha = (color.alpha * 0.35f).coerceIn(0.18f, 0.5f))
    val baseSize = sizeDp.coerceIn(4, 12).dp

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        when (style) {
            PageIndicatorStyle.DOTS -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activeIdx = (currentPageFraction + 0.5f).toInt().coerceIn(0, pageCount - 1)
                    repeat(pageCount) { idx ->
                        val active = idx == activeIdx
                        Box(
                            modifier = Modifier
                                .size(if (active) baseSize + 2.dp else baseSize)
                                .clip(CircleShape)
                                .background(if (active) activeColor else inactiveColor)
                        )
                    }
                }
            }

            PageIndicatorStyle.SLIDING_BAR -> {
                val trackWidth = (pageCount * 28).coerceIn(64, 180).dp
                val thumbWidth = trackWidth / pageCount
                val maxTravel = trackWidth - thumbWidth
                val progress = if (pageCount <= 1) 0f else (currentPageFraction / (pageCount - 1)).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .width(trackWidth)
                        .height(baseSize)
                        .clip(CircleShape)
                        .background(inactiveColor)
                ) {
                    Box(
                        modifier = Modifier
                            .offset(x = maxTravel * progress)
                            .width(thumbWidth)
                            .height(baseSize)
                            .clip(CircleShape)
                            .background(activeColor)
                    )
                }
            }

            PageIndicatorStyle.PILL_DOTS -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(pageCount) { idx ->
                        val closeness = (1f - abs(currentPageFraction - idx)).coerceIn(0f, 1f)
                        val width = baseSize + (baseSize * 2.4f * closeness)
                        Box(
                            modifier = Modifier
                                .width(width)
                                .height(baseSize)
                                .clip(CircleShape)
                                .background(
                                    if (closeness > 0.3f) activeColor.copy(alpha = 0.5f + 0.5f * closeness)
                                    else inactiveColor
                                )
                        )
                    }
                }
            }

            PageIndicatorStyle.LINE_SEGMENTS -> {
                val segWidth = (120 / pageCount).coerceIn(14, 34).dp
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activeIdx = (currentPageFraction + 0.5f).toInt().coerceIn(0, pageCount - 1)
                    repeat(pageCount) { idx ->
                        Box(
                            modifier = Modifier
                                .width(segWidth)
                                .height((baseSize * 0.65f).coerceAtLeast(3.dp))
                                .clip(CircleShape)
                                .background(if (idx == activeIdx) activeColor else inactiveColor)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeMenuItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(14.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}
