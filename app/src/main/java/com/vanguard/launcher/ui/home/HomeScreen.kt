package com.vanguard.launcher.ui.home

import android.app.WallpaperManager
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.outlined.DeleteOutline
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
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
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Strictly dockless Pixel-inspired Home Screen:
 * - Touch-and-hold + drag live drag-and-drop for icons & folders (move, swap, merge into folder,
 *   drag to top Remove bar, or drag to screen edge to move across pages)
 * - Touch-and-hold without dragging opens the Pixel-style app context menu
 * - Only counts occupied home pages (empty pages without apps/folders/widgets are never counted)
 * - Customizable Page Indicator (Dots, Sliding bar, Expanding pill, Line segments + color & size)
 * - Interactive touch-and-hold Widget Resize Frame with draggable 4-edge arrow handles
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
    onDropHomeItem: (item: HomeItem, targetPage: Int, targetCol: Int, targetRow: Int) -> Unit,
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
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val latestSettings by rememberUpdatedState(settings)
    val latestOnLaunchApp by rememberUpdatedState(onLaunchApp)
    val latestOnAppLongPress by rememberUpdatedState(onAppLongPress)
    val latestOnOpenFolder by rememberUpdatedState(onOpenFolder)
    val latestOnFolderLongPress by rememberUpdatedState(onFolderLongPress)
    val latestOnDropHomeItem by rememberUpdatedState(onDropHomeItem)
    val latestOnRemoveHomeItem by rememberUpdatedState(onRemoveHomeItem)

    // Compact occupied pages so empty pages are never counted
    val compactedWorkspace = remember(workspace) { workspace.compacted() }
    val occupiedPageCount = compactedWorkspace.pageCount.coerceAtLeast(1)

    // Live icon/folder drag-and-drop state
    var isPressingIcon by remember { mutableStateOf(false) }
    var draggingItem by remember { mutableStateOf<HomeItem?>(null) }
    var dragVisualOffset by remember { mutableStateOf(Offset.Zero) }
    var hoverCol by remember { mutableIntStateOf(0) }
    var hoverRow by remember { mutableIntStateOf(0) }
    var isHoveringRemove by remember { mutableStateOf(false) }
    var dragTargetPage by remember { mutableIntStateOf(0) }
    var dragEdgeDirection by remember { mutableIntStateOf(0) } // -1 = left edge, 1 = right edge, 0 = none

    val hasLeftFeed = settings.showLeftFeed
    val pageOffset = if (hasLeftFeed) 1 else 0
    // While actively dragging an icon, allow flipping onto one extra new page on the right!
    val effectiveHomePages = if (draggingItem != null) occupiedPageCount + 1 else occupiedPageCount
    val totalPages = effectiveHomePages + pageOffset
    val pagerState = rememberPagerState(
        initialPage = pageOffset.coerceIn(0, totalPages - 1),
        pageCount = { totalPages }
    )

    var showHomeMenu by remember { mutableStateOf(false) }
    var editingWidgetId by remember { mutableStateOf<String?>(null) }

    // Auto-flip page when holding a dragged icon near the left/right screen edge
    LaunchedEffect(draggingItem?.id, dragEdgeDirection) {
        if (draggingItem == null || dragEdgeDirection == 0) return@LaunchedEffect
        delay(520L)
        val curLogical = (pagerState.currentPage - pageOffset).coerceAtLeast(0)
        val nextLogical = (curLogical + dragEdgeDirection).coerceIn(0, occupiedPageCount)
        if (nextLogical != curLogical) {
            dragTargetPage = nextLogical
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            pagerState.animateScrollToPage(nextLogical + pageOffset)
        }
    }

    // Keep wallpaper parallax synced with horizontal paging
    LaunchedEffect(pagerState.currentPage, pagerState.currentPageOffsetFraction, totalPages) {
        val logicalHomePage = (pagerState.currentPage - pageOffset).coerceIn(0, effectiveHomePages - 1)
        onCurrentPageChanged(logicalHomePage)
        if (draggingItem != null) {
            dragTargetPage = logicalHomePage
        }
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
            .pointerInput(settings.lockHomeScreen, editingWidgetId, draggingItem?.id) {
                detectTapGestures(
                    onDoubleTap = {
                        if (editingWidgetId == null && draggingItem == null && !isPressingIcon) onDoubleTap()
                    },
                    onLongPress = {
                        // Never pop the Home menu while the user is holding down an app icon or folder
                        if (draggingItem == null && !isPressingIcon) {
                            editingWidgetId = null
                            showHomeMenu = true
                        }
                    },
                    onTap = {
                        if (editingWidgetId != null) editingWidgetId = null
                    }
                )
            }
            .pointerInput(editingWidgetId, draggingItem?.id) {
                if (editingWidgetId != null || draggingItem != null) return@pointerInput
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    var maxPointers = 1
                    val startY = firstDown.position.y
                    val startX = firstDown.position.x
                    var lastY = startY
                    var lastX = startX

                    while (true) {
                        val event = awaitPointerEvent()
                        if (draggingItem != null) return@awaitEachGesture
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
            userScrollEnabled = editingWidgetId == null && draggingItem == null,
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
                    // Top Remove drop zone while actively dragging an icon/folder, else At a Glance
                    if (draggingItem != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isHoveringRemove) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.88f)
                                },
                                shadowElevation = 6.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Remove",
                                        tint = if (isHoveringRemove) {
                                            MaterialTheme.colorScheme.onError
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = if (isHoveringRemove) "Release to remove" else "Remove",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isHoveringRemove) {
                                            MaterialTheme.colorScheme.onError
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }
                    } else if (homePageIndex == 0 && settings.showAtAGlance) {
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
                        val cellWPx = with(density) { cellW.toPx().coerceAtLeast(32f) }
                        val cellHPx = with(density) { cellH.toPx().coerceAtLeast(32f) }
                        val gridWidthPx = with(density) { maxWidth.toPx() }
                        val edgeZonePx = with(density) { 28.dp.toPx() }
                        val iconSizeDp = (minOf(cellW.value, cellH.value) * 0.62f * (settings.homeIconSizePercent / 100f))
                            .coerceIn(24f, 88f).dp

                        // Live drop-target cell highlight while dragging an icon/folder
                        val activeDrag = draggingItem
                        if (activeDrag != null && !isHoveringRemove && dragTargetPage == homePageIndex) {
                            val targetOccupant = pageItems.firstOrNull {
                                it.id != activeDrag.id &&
                                    it.type != HomeItemType.WIDGET &&
                                    it.col == hoverCol &&
                                    it.row == hoverRow
                            }
                            val willMergeFolder = activeDrag.type == HomeItemType.APP && targetOccupant != null

                            Box(
                                modifier = Modifier
                                    .offset(x = cellW * hoverCol, y = cellH * hoverRow)
                                    .size(width = cellW, height = cellH)
                                    .padding(4.dp)
                                    .clip(if (willMergeFolder) CircleShape else RoundedCornerShape(16.dp))
                                    .background(
                                        if (willMergeFolder) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                        } else {
                                            Color.White.copy(alpha = 0.16f)
                                        }
                                    )
                                    .border(
                                        width = 2.dp,
                                        color = if (willMergeFolder) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            Color.White.copy(alpha = 0.48f)
                                        },
                                        shape = if (willMergeFolder) CircleShape else RoundedCornerShape(16.dp)
                                    )
                            )
                        }

                        // Render Apps & Folders:
                        // - Quick tap -> Launch app / open folder
                        // - Touch & hold 2 seconds -> Lift into live Drag & Drop mode
                        // - Keep holding still until 3 seconds -> Open App Settings / Context Menu
                        pageItems.filter { it.type != HomeItemType.WIDGET }.forEach { item ->
                            val clampedCol = item.col.coerceIn(0, cols - 1)
                            val clampedRow = item.row.coerceIn(0, rows - 1)
                            val isBeingDragged = draggingItem?.id == item.id

                            Box(
                                modifier = Modifier
                                    .zIndex(if (isBeingDragged) 20f else 2f)
                                    .offset(x = cellW * clampedCol, y = cellH * clampedRow)
                                    .then(
                                        if (isBeingDragged) {
                                            Modifier
                                                .offset {
                                                    IntOffset(
                                                        dragVisualOffset.x.roundToInt(),
                                                        dragVisualOffset.y.roundToInt()
                                                    )
                                                }
                                                .graphicsLayer {
                                                    scaleX = 1.15f
                                                    scaleY = 1.15f
                                                    alpha = if (isHoveringRemove) 0.55f else 0.96f
                                                }
                                        } else Modifier
                                    )
                                    .size(width = cellW, height = cellH)
                                    .pointerInput(item.id, cols, rows, cellWPx, cellHPx, homePageIndex) {
                                        val touchSlop = viewConfiguration.touchSlop
                                        val dragHoldMs = 2000L
                                        val extraHoldForSettingsMs = 1000L // 2s + 1s = 3s total

                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val downPos = down.position
                                            isPressingIcon = true
                                            try {
                                                var movedBefore2s = false
                                                var releasedBefore2s = false

                                                // Phase 1 (0s -> 2s): Wait for 2-second hold
                                                withTimeoutOrNull(dragHoldMs) {
                                                    while (true) {
                                                        val ev = awaitPointerEvent(PointerEventPass.Main)
                                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                        if (!ch.pressed) {
                                                            releasedBefore2s = true
                                                            ch.consume()
                                                            break
                                                        }
                                                        val dist = hypot(
                                                            ch.position.x - downPos.x,
                                                            ch.position.y - downPos.y
                                                        )
                                                        if (dist > touchSlop) {
                                                            movedBefore2s = true
                                                            break
                                                        }
                                                    }
                                                }

                                                // Quick tap (< 2s) -> Launch app or open folder
                                                if (releasedBefore2s) {
                                                    when (item.type) {
                                                        HomeItemType.APP -> {
                                                            appsByKey[item.componentKey]?.let { latestOnLaunchApp(it) }
                                                        }
                                                        HomeItemType.FOLDER -> latestOnOpenFolder(item)
                                                        HomeItemType.WIDGET -> Unit
                                                    }
                                                    return@awaitEachGesture
                                                }

                                                // Immediate swipe (< 2s) -> Let HorizontalPager / home gestures handle it
                                                if (movedBefore2s) {
                                                    return@awaitEachGesture
                                                }

                                                // 2.0 seconds reached! Buzz & lift into Drag & Drop mode!
                                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                val locked = latestSettings.lockHomeScreen
                                                val originCenterX = (clampedCol + 0.5f) * cellWPx
                                                val originCenterY = (clampedRow + 0.5f) * cellHPx
                                                var totalDrag = Offset.Zero

                                                if (!locked) {
                                                    draggingItem = item
                                                    dragTargetPage = homePageIndex
                                                    dragVisualOffset = Offset.Zero
                                                    hoverCol = clampedCol
                                                    hoverRow = clampedRow
                                                    isHoveringRemove = false
                                                }

                                                // Phase 2 (2s -> 3s): Wait for either drag movement OR 3-second hold for App Settings
                                                var startedDragging = false
                                                var releasedBefore3s = false

                                                withTimeoutOrNull(extraHoldForSettingsMs) {
                                                    while (true) {
                                                        val ev = awaitPointerEvent(PointerEventPass.Main)
                                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                        ch.consume()
                                                        if (!ch.pressed) {
                                                            releasedBefore3s = true
                                                            break
                                                        }
                                                        val delta = ch.position - ch.previousPosition
                                                        totalDrag += delta
                                                        if (!locked && hypot(totalDrag.x, totalDrag.y) > touchSlop) {
                                                            startedDragging = true
                                                            break
                                                        }
                                                    }
                                                }

                                                // Released between 2s and 3s without moving -> cancel drag cleanly
                                                if (releasedBefore3s) {
                                                    draggingItem = null
                                                    dragVisualOffset = Offset.Zero
                                                    isHoveringRemove = false
                                                    dragEdgeDirection = 0
                                                    return@awaitEachGesture
                                                }

                                                // 3.0 seconds reached without dragging -> open App Settings / Context Menu!
                                                if (!startedDragging) {
                                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                    draggingItem = null
                                                    dragVisualOffset = Offset.Zero
                                                    isHoveringRemove = false
                                                    dragEdgeDirection = 0

                                                    when (item.type) {
                                                        HomeItemType.APP -> {
                                                            appsByKey[item.componentKey]?.let {
                                                                latestOnAppLongPress(it, item)
                                                            }
                                                        }
                                                        HomeItemType.FOLDER -> latestOnFolderLongPress(item)
                                                        HomeItemType.WIDGET -> Unit
                                                    }

                                                    // Drain remaining pointer events until release
                                                    while (true) {
                                                        val ev = awaitPointerEvent(PointerEventPass.Main)
                                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                        ch.consume()
                                                        if (!ch.pressed) break
                                                    }
                                                    return@awaitEachGesture
                                                }

                                                // Phase 3: Active Live Drag & Drop until finger release!
                                                while (true) {
                                                    dragVisualOffset = totalDrag
                                                    val fingerGridX = originCenterX + totalDrag.x
                                                    val fingerGridY = originCenterY + totalDrag.y

                                                    val newRemove = fingerGridY < -cellHPx * 0.15f
                                                    if (newRemove != isHoveringRemove) {
                                                        isHoveringRemove = newRemove
                                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                    }

                                                    val nextC = (fingerGridX / cellWPx).toInt().coerceIn(0, cols - 1)
                                                    val nextR = (fingerGridY / cellHPx).toInt().coerceIn(0, rows - 1)
                                                    if (nextC != hoverCol || nextR != hoverRow) {
                                                        hoverCol = nextC
                                                        hoverRow = nextR
                                                        if (!newRemove) {
                                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                        }
                                                    }

                                                    dragEdgeDirection = when {
                                                        fingerGridX < edgeZonePx -> -1
                                                        fingerGridX > gridWidthPx - edgeZonePx -> 1
                                                        else -> 0
                                                    }

                                                    val ev = awaitPointerEvent(PointerEventPass.Main)
                                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                    ch.consume()
                                                    if (!ch.pressed) break
                                                    totalDrag += (ch.position - ch.previousPosition)
                                                }

                                                // Finger released -> Drop item!
                                                val dropRemove = isHoveringRemove
                                                val dropPage = dragTargetPage
                                                val dropCol = hoverCol
                                                val dropRow = hoverRow

                                                draggingItem = null
                                                dragVisualOffset = Offset.Zero
                                                isHoveringRemove = false
                                                dragEdgeDirection = 0

                                                if (dropRemove) {
                                                    latestOnRemoveHomeItem(item)
                                                } else {
                                                    latestOnDropHomeItem(item, dropPage, dropCol, dropRow)
                                                }
                                            } finally {
                                                isPressingIcon = false
                                            }
                                        }
                                    }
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
                                                onClick = {},
                                                onLongClick = {},
                                                enableBuiltInClick = false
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
                                            onClick = {},
                                            onLongClick = {},
                                            enableBuiltInClick = false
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
                                    .zIndex(if (isEditingThis) 15f else 1f)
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
