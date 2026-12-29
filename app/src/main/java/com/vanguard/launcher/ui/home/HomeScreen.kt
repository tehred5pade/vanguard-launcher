package com.vanguard.launcher.ui.home

import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.Surface as AndroidSurface
import android.view.WindowManager
import android.widget.Toast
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
import androidx.compose.material.icons.outlined.Add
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.vanguard.launcher.data.model.GridRect
import com.vanguard.launcher.data.model.HomeGridTransform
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
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Strictly dockless Pixel-inspired Home Screen:
 * - Stationary icon gesture cells + floating drag ghost overlay (zero coordinate oscillation or freeze)
 * - Exact wall-clock hold milestones from touch-down:
 *     • Quick tap (< 2s): launch app / open folder
 *     • Hold 2.0s: buzz + lift into live drag-and-drop
 *     • Hold 3.0s (1s after the 2s mark, without dragging): buzz + open app settings/context menu
 * - Empty pages are compacted out and never counted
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
    val configuration = LocalConfiguration.current

    fun readDisplayRotation(): Int {
        val fromView = view.display?.rotation
        if (fromView != null) return fromView
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { context.display?.rotation }.getOrNull()?.let { return it }
        }
        @Suppress("DEPRECATION")
        return runCatching {
            (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay?.rotation
        }.getOrNull() ?: AndroidSurface.ROTATION_0
    }

    var displayRotation by remember { mutableIntStateOf(readDisplayRotation()) }
    LaunchedEffect(configuration.orientation, configuration.screenWidthDp, configuration.screenHeightDp) {
        displayRotation = readDisplayRotation()
    }
    DisposableEffect(context, view) {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                val activeId = view.display?.displayId
                if (activeId == null || activeId == displayId) {
                    displayRotation = readDisplayRotation()
                }
            }
        }
        dm?.registerDisplayListener(listener, null)
        onDispose { dm?.unregisterDisplayListener(listener) }
    }

    val latestSettings by rememberUpdatedState(settings)
    val latestOnLaunchApp by rememberUpdatedState(onLaunchApp)
    val latestOnAppLongPress by rememberUpdatedState(onAppLongPress)
    val latestOnOpenFolder by rememberUpdatedState(onOpenFolder)
    val latestOnFolderLongPress by rememberUpdatedState(onFolderLongPress)
    val latestOnDropHomeItem by rememberUpdatedState(onDropHomeItem)
    val latestOnRemoveHomeItem by rememberUpdatedState(onRemoveHomeItem)
    val latestOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val latestOnSwipeUp by rememberUpdatedState(onSwipeUp)
    val latestOnSwipeDown by rememberUpdatedState(onSwipeDown)
    val latestOnTwoFingerSwipeUp by rememberUpdatedState(onTwoFingerSwipeUp)
    val latestOnTwoFingerSwipeDown by rememberUpdatedState(onTwoFingerSwipeDown)

    // Compact occupied pages so empty pages are never counted
    val compactedWorkspace = remember(workspace) { workspace.compacted() }
    val occupiedPageCount = compactedWorkspace.pageCount.coerceAtLeast(1)

    // Live icon/folder drag-and-drop state (kept strictly decoupled from parent pointerInput keys!)
    var isPressingIcon by remember { mutableStateOf(false) }
    var draggingItem by remember { mutableStateOf<HomeItem?>(null) }
    var dragOriginCol by remember { mutableIntStateOf(0) }
    var dragOriginRow by remember { mutableIntStateOf(0) }
    var dragVisualOffset by remember { mutableStateOf(Offset.Zero) }
    var hoverCol by remember { mutableIntStateOf(0) }
    var hoverRow by remember { mutableIntStateOf(0) }
    var isHoveringRemove by remember { mutableStateOf(false) }
    var isHoveringNewPage by remember { mutableStateOf(false) }
    var dragTargetPage by remember { mutableIntStateOf(0) }
    var dragEdgeDirection by remember { mutableIntStateOf(0) } // -1 = left edge, 1 = right edge, 0 = none

    val hasLeftFeed = settings.showLeftFeed
    val pageOffset = if (hasLeftFeed) 1 else 0
    // Keep pager page count steady during drags so HorizontalPager NEVER re-layouts mid-gesture
    val totalPages = occupiedPageCount + pageOffset
    val pagerState = rememberPagerState(
        initialPage = pageOffset.coerceIn(0, totalPages - 1),
        pageCount = { totalPages }
    )

    var showHomeMenu by remember { mutableStateOf(false) }
    var editingWidgetId by remember { mutableStateOf<String?>(null) }
    var widgetMovePreview by remember { mutableStateOf<Pair<Int, GridRect>?>(null) }

    // Auto-flip to existing adjacent page when holding dragged icon near left/right edge
    LaunchedEffect(draggingItem?.id, dragEdgeDirection, occupiedPageCount) {
        if (draggingItem == null || dragEdgeDirection == 0) return@LaunchedEffect
        delay(550L)
        val curLogical = (pagerState.currentPage - pageOffset).coerceIn(0, occupiedPageCount - 1)
        val nextLogical = (curLogical + dragEdgeDirection).coerceIn(0, occupiedPageCount - 1)
        if (nextLogical != curLogical) {
            dragTargetPage = nextLogical
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            pagerState.animateScrollToPage(nextLogical + pageOffset)
        }
    }

    // Keep wallpaper parallax synced with horizontal paging
    LaunchedEffect(pagerState.currentPage, pagerState.currentPageOffsetFraction, totalPages) {
        val logicalHomePage = (pagerState.currentPage - pageOffset).coerceIn(0, occupiedPageCount - 1)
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
            // Stable pointerInput(Unit) so gesture pipelines NEVER cancel mid-drag!
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        if (editingWidgetId == null && draggingItem == null && !isPressingIcon) {
                            latestOnDoubleTap()
                        }
                    },
                    onLongPress = {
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
            .pointerInput(Unit) {
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    if (editingWidgetId != null || draggingItem != null) return@awaitEachGesture
                    var maxPointers = 1
                    val startY = firstDown.position.y
                    val startX = firstDown.position.x
                    var lastY = startY
                    var lastX = startX

                    while (true) {
                        val event = awaitPointerEvent()
                        if (draggingItem != null || editingWidgetId != null) return@awaitEachGesture
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size > maxPointers) maxPointers = pressed.size
                        if (pressed.isEmpty()) break
                        val avgY = pressed.map { it.position.y }.average().toFloat()
                        val avgX = pressed.map { it.position.x }.average().toFloat()
                        lastY = avgY
                        lastX = avgX
                    }

                    if (draggingItem != null || editingWidgetId != null) return@awaitEachGesture
                    val dy = lastY - startY
                    val dx = lastX - startX
                    val threshold = 110f
                    if (abs(dy) > threshold && abs(dy) > abs(dx) * 1.25f) {
                        if (maxPointers >= 2) {
                            if (dy < 0) latestOnTwoFingerSwipeUp() else latestOnTwoFingerSwipeDown()
                        } else {
                            if (dy < 0) latestOnSwipeUp() else latestOnSwipeDown()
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
                    // Top Remove + New Page drop bar while actively dragging, else At a Glance
                    if (draggingItem != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isHoveringRemove) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.9f)
                                },
                                shadowElevation = 6.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Remove",
                                        tint = if (isHoveringRemove) {
                                            MaterialTheme.colorScheme.onError
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (isHoveringRemove) "Drop to remove" else "Remove",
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

                            Surface(
                                shape = CircleShape,
                                color = if (isHoveringNewPage) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.9f)
                                },
                                shadowElevation = 6.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = "New page",
                                        tint = if (isHoveringNewPage) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (isHoveringNewPage) "Drop for new page" else "New page",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isHoveringNewPage) {
                                            MaterialTheme.colorScheme.onPrimary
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

                    // Dockless Full-Height Grid (flips columns & rows and rotates item coordinates 90° in landscape)
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        val portraitCols = settings.homeColumns.coerceIn(3, 10)
                        val portraitRows = settings.homeRows.coerceIn(3, 10)
                        val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE || maxWidth > maxHeight
                        val activeRotation = displayRotation
                        val (cols, rows) = HomeGridTransform.displayGridSize(
                            portraitCols = portraitCols,
                            portraitRows = portraitRows,
                            isLandscape = isLandscape
                        )
                        val cellW = maxWidth / cols
                        val cellH = maxHeight / rows
                        val cellWPx = with(density) { cellW.toPx().coerceAtLeast(32f) }
                        val cellHPx = with(density) { cellH.toPx().coerceAtLeast(32f) }
                        val gridWidthPx = with(density) { maxWidth.toPx() }
                        val edgeZonePx = with(density) { 28.dp.toPx() }
                        val iconSizeDp = (minOf(cellW.value, cellH.value) * 0.62f * (settings.homeIconSizePercent / 100f))
                            .coerceIn(24f, 88f).dp
                        val iconPadH = if (isLandscape) {
                            settings.homeIconVerticalPaddingDp.dp
                        } else {
                            settings.homeIconHorizontalPaddingDp.dp
                        }
                        val iconPadV = if (isLandscape) {
                            settings.homeIconHorizontalPaddingDp.dp
                        } else {
                            settings.homeIconVerticalPaddingDp.dp
                        }

                        // Live drop-target cell highlight while dragging an icon/folder
                        val activeDrag = draggingItem
                        if (activeDrag != null && !isHoveringRemove && !isHoveringNewPage && dragTargetPage == homePageIndex) {
                            val targetOccupant = pageItems.firstOrNull { candidate ->
                                if (candidate.id == activeDrag.id || candidate.type == HomeItemType.WIDGET) {
                                    false
                                } else {
                                    val candidateRect = HomeGridTransform.portraitToDisplay(
                                        col = candidate.col,
                                        row = candidate.row,
                                        spanX = 1,
                                        spanY = 1,
                                        portraitCols = portraitCols,
                                        portraitRows = portraitRows,
                                        isLandscape = isLandscape,
                                        displayRotation = activeRotation
                                    )
                                    candidateRect.col == hoverCol && candidateRect.row == hoverRow
                                }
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

                        // Stationary Apps & Folders cells:
                        // pointerInput stays anchored on the stationary cell (NEVER moved with dragVisualOffset)
                        // so `ch.position - downPos` is 100% jitter-free and freeze-proof!
                        pageItems.filter { it.type != HomeItemType.WIDGET }.forEach { item ->
                            val displayRect = HomeGridTransform.portraitToDisplay(
                                col = item.col,
                                row = item.row,
                                spanX = 1,
                                spanY = 1,
                                portraitCols = portraitCols,
                                portraitRows = portraitRows,
                                isLandscape = isLandscape,
                                displayRotation = activeRotation
                            )
                            val clampedCol = displayRect.col
                            val clampedRow = displayRect.row
                            val isBeingDragged = draggingItem?.id == item.id

                            Box(
                                modifier = Modifier
                                    .zIndex(2f)
                                    .offset(x = cellW * clampedCol, y = cellH * clampedRow)
                                    .size(width = cellW, height = cellH)
                                    .alpha(if (isBeingDragged) 0.12f else 1f)
                                    .pointerInput(item.id, cols, rows, homePageIndex, isLandscape, activeRotation) {
                                        val touchSlop = viewConfiguration.touchSlop
                                        val dragMarkMs = 1000L
                                        val settingsMarkMs = 1500L // 0.5s after the 1s drag mark

                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val downPos = down.position
                                            val touchDownUptime = SystemClock.uptimeMillis()
                                            isPressingIcon = true
                                            try {
                                                // Phase 1 (0.0s -> 1.0s from touch-down)
                                                var releasedBeforeDrag = false
                                                var movedBeforeDrag = false
                                                while (true) {
                                                    val remaining = dragMarkMs - (SystemClock.uptimeMillis() - touchDownUptime)
                                                    if (remaining <= 0L) break
                                                    val ev = withTimeoutOrNull(remaining) {
                                                        awaitPointerEvent(PointerEventPass.Main)
                                                    } ?: break // 1.0s reached cleanly!
                                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                    if (!ch.pressed) {
                                                        releasedBeforeDrag = true
                                                        ch.consume()
                                                        break
                                                    }
                                                    if (hypot(ch.position.x - downPos.x, ch.position.y - downPos.y) > touchSlop) {
                                                        movedBeforeDrag = true
                                                        break
                                                    }
                                                }

                                                // Quick tap (< 1s) -> launch app or open folder
                                                if (releasedBeforeDrag) {
                                                    when (item.type) {
                                                        HomeItemType.APP -> appsByKey[item.componentKey]?.let { latestOnLaunchApp(it) }
                                                        HomeItemType.FOLDER -> latestOnOpenFolder(item)
                                                        HomeItemType.WIDGET -> Unit
                                                    }
                                                    return@awaitEachGesture
                                                }

                                                // Immediate swipe (< 1s) -> hand off to HorizontalPager / Home swipe
                                                if (movedBeforeDrag) {
                                                    return@awaitEachGesture
                                                }

                                                // 1.0s reached! Buzz & lift into Drag & Drop mode!
                                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                val locked = latestSettings.lockHomeScreen
                                                val originCenterX = (clampedCol + 0.5f) * cellWPx
                                                val originCenterY = (clampedRow + 0.5f) * cellHPx

                                                if (!locked) {
                                                    draggingItem = item
                                                    dragOriginCol = clampedCol
                                                    dragOriginRow = clampedRow
                                                    dragTargetPage = homePageIndex
                                                    dragVisualOffset = Offset.Zero
                                                    hoverCol = clampedCol
                                                    hoverRow = clampedRow
                                                    isHoveringRemove = false
                                                    isHoveringNewPage = false
                                                }

                                                // Phase 2 (1.0s -> 1.5s from touch-down, i.e., 0.5s after the 1s mark)
                                                var startedDragging = false
                                                var releasedBeforeSettings = false
                                                var lastDisp = Offset.Zero

                                                while (true) {
                                                    val remaining = settingsMarkMs - (SystemClock.uptimeMillis() - touchDownUptime)
                                                    if (remaining <= 0L) break
                                                    val ev = withTimeoutOrNull(remaining) {
                                                        awaitPointerEvent(PointerEventPass.Main)
                                                    } ?: break // 1.5s reached cleanly!
                                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                    ch.consume()
                                                    if (!ch.pressed) {
                                                        releasedBeforeSettings = true
                                                        break
                                                    }
                                                    val disp = ch.position - downPos
                                                    lastDisp = disp
                                                    if (!locked && hypot(disp.x, disp.y) > touchSlop) {
                                                        startedDragging = true
                                                        break
                                                    }
                                                }

                                                // Lifted between 1.0s and 1.5s without moving -> cancel drag cleanly
                                                if (releasedBeforeSettings) {
                                                    return@awaitEachGesture
                                                }

                                                // Held still to 1.5s -> open App Settings / Context Menu!
                                                if (!startedDragging) {
                                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                    draggingItem = null
                                                    dragVisualOffset = Offset.Zero
                                                    isHoveringRemove = false
                                                    isHoveringNewPage = false
                                                    dragEdgeDirection = 0

                                                    when (item.type) {
                                                        HomeItemType.APP -> appsByKey[item.componentKey]?.let {
                                                            latestOnAppLongPress(it, item)
                                                        }
                                                        HomeItemType.FOLDER -> latestOnFolderLongPress(item)
                                                        HomeItemType.WIDGET -> Unit
                                                    }

                                                    // Drain pointer events until finger release
                                                    while (true) {
                                                        val ev = awaitPointerEvent(PointerEventPass.Main)
                                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                        ch.consume()
                                                        if (!ch.pressed) break
                                                    }
                                                    return@awaitEachGesture
                                                }

                                                // Phase 3: Smooth live drag using stationary cell's `ch.position - downPos`
                                                fun updateDragPosition(disp: Offset) {
                                                    dragVisualOffset = disp
                                                    val fingerGridX = originCenterX + disp.x
                                                    val fingerGridY = originCenterY + disp.y

                                                    val inTopBar = fingerGridY < -cellHPx * 0.12f
                                                    val newRemove = inTopBar && fingerGridX < gridWidthPx * 0.5f
                                                    val newPageDrop = inTopBar && fingerGridX >= gridWidthPx * 0.5f
                                                    if (newRemove != isHoveringRemove || newPageDrop != isHoveringNewPage) {
                                                        isHoveringRemove = newRemove
                                                        isHoveringNewPage = newPageDrop
                                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                    }

                                                    val nextC = (fingerGridX / cellWPx).toInt().coerceIn(0, cols - 1)
                                                    val nextR = (fingerGridY / cellHPx).toInt().coerceIn(0, rows - 1)
                                                    if (nextC != hoverCol || nextR != hoverRow) {
                                                        hoverCol = nextC
                                                        hoverRow = nextR
                                                        if (!inTopBar) {
                                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                        }
                                                    }

                                                    dragEdgeDirection = when {
                                                        inTopBar -> 0
                                                        fingerGridX < edgeZonePx -> -1
                                                        fingerGridX > gridWidthPx - edgeZonePx -> 1
                                                        else -> 0
                                                    }
                                                }

                                                updateDragPosition(lastDisp)
                                                while (true) {
                                                    val ev = awaitPointerEvent(PointerEventPass.Main)
                                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                    ch.consume()
                                                    if (!ch.pressed) break
                                                    updateDragPosition(ch.position - downPos)
                                                }

                                                // Finger released -> commit drop!
                                                val dropRemove = isHoveringRemove
                                                val dropNewPage = isHoveringNewPage
                                                val dropPage = if (dropNewPage) occupiedPageCount else dragTargetPage
                                                val dropDisplayCol = if (dropNewPage) 0 else hoverCol
                                                val dropDisplayRow = if (dropNewPage) 0 else hoverRow

                                                draggingItem = null
                                                dragVisualOffset = Offset.Zero
                                                isHoveringRemove = false
                                                isHoveringNewPage = false
                                                dragEdgeDirection = 0

                                                if (dropRemove) {
                                                    latestOnRemoveHomeItem(item)
                                                } else if (dropNewPage) {
                                                    latestOnDropHomeItem(item, dropPage, 0, 0)
                                                } else {
                                                    val portraitTarget = HomeGridTransform.displayToPortrait(
                                                        displayCol = dropDisplayCol,
                                                        displayRow = dropDisplayRow,
                                                        displaySpanX = 1,
                                                        displaySpanY = 1,
                                                        portraitCols = portraitCols,
                                                        portraitRows = portraitRows,
                                                        isLandscape = isLandscape,
                                                        displayRotation = activeRotation
                                                    )
                                                    latestOnDropHomeItem(item, dropPage, portraitTarget.col, portraitTarget.row)
                                                }
                                            } finally {
                                                // Guaranteed cleanup even if gesture is cancelled
                                                isPressingIcon = false
                                                if (draggingItem?.id == item.id) {
                                                    draggingItem = null
                                                    dragVisualOffset = Offset.Zero
                                                    isHoveringRemove = false
                                                    isHoveringNewPage = false
                                                    dragEdgeDirection = 0
                                                }
                                            }
                                        }
                                    }
                                    .padding(
                                        horizontal = iconPadH,
                                        vertical = iconPadV
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                HomeGridItemContent(
                                    item = item,
                                    appsByKey = appsByKey,
                                    iconCache = iconCache,
                                    settings = settings,
                                    customIcons = compactedWorkspace.customIcons,
                                    notificationBadges = notificationBadges,
                                    iconSizeDp = iconSizeDp
                                )
                            }
                        }

                        // Live grid drop-target outline while actively dragging a widget
                        val movePreview = widgetMovePreview
                        if (movePreview != null && movePreview.first == homePageIndex) {
                            val rect = movePreview.second
                            Box(
                                modifier = Modifier
                                    .zIndex(12f)
                                    .offset(x = cellW * rect.col, y = cellH * rect.row)
                                    .size(width = cellW * rect.spanX, height = cellH * rect.spanY)
                                    .padding(settings.widgetPaddingDp.dp)
                                    .clip(
                                        RoundedCornerShape(
                                            if (settings.widgetRoundedCorners) settings.widgetCornerRadiusDp.dp else 8.dp
                                        )
                                    )
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                                    .border(
                                        width = 2.dp,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                        shape = RoundedCornerShape(
                                            if (settings.widgetRoundedCorners) settings.widgetCornerRadiusDp.dp else 8.dp
                                        )
                                    )
                            )
                        }

                        // Render Widgets (respects per-widget rotation lock; expands by handle overhang while editing)
                        pageItems.filter { it.type == HomeItemType.WIDGET }.forEach { item ->
                            val displayRect = HomeGridTransform.widgetToDisplay(
                                item = item,
                                portraitCols = portraitCols,
                                portraitRows = portraitRows,
                                isLandscape = isLandscape,
                                displayRotation = activeRotation
                            )
                            val wDp = cellW * displayRect.spanX
                            val hDp = cellH * displayRect.spanY
                            val isEditingThis = editingWidgetId == item.id
                            val overhang = if (isEditingThis && !settings.lockHomeScreen) {
                                WIDGET_EDIT_HANDLE_OVERHANG
                            } else {
                                0.dp
                            }

                            WidgetCellView(
                                item = item.copy(
                                    col = displayRect.col,
                                    row = displayRect.row,
                                    spanX = displayRect.spanX,
                                    spanY = displayRect.spanY
                                ),
                                widgetHost = widgetHost,
                                settings = settings,
                                gridColumns = cols,
                                gridRows = rows,
                                cellWidthDp = cellW,
                                cellHeightDp = cellH,
                                widthDp = wDp,
                                heightDp = hDp,
                                handleOverhangDp = overhang,
                                isEditing = isEditingThis,
                                onRequestEdit = { editingWidgetId = item.id },
                                onFinishEdit = {
                                    editingWidgetId = null
                                    widgetMovePreview = null
                                },
                                onResizeOrMove = { updatedDisplay ->
                                    val mapped = HomeGridTransform.applyWidgetDisplayEdit(
                                        original = item,
                                        updatedDisplay = GridRect(
                                            col = updatedDisplay.col,
                                            row = updatedDisplay.row,
                                            spanX = updatedDisplay.spanX,
                                            spanY = updatedDisplay.spanY
                                        ),
                                        portraitCols = portraitCols,
                                        portraitRows = portraitRows,
                                        isLandscape = isLandscape,
                                        displayRotation = activeRotation
                                    )
                                    onUpdateHomeItem(mapped)
                                },
                                onToggleRotationLock = {
                                    val nextAllow = !item.allowWidgetRotation
                                    val toggled = if (nextAllow) {
                                        item.copy(
                                            allowWidgetRotation = true,
                                            landscapeCol = null,
                                            landscapeRow = null,
                                            landscapeSpanX = null,
                                            landscapeSpanY = null
                                        )
                                    } else {
                                        item.copy(allowWidgetRotation = false)
                                    }
                                    onUpdateHomeItem(toggled)
                                    Toast.makeText(
                                        context,
                                        if (nextAllow) "Widget rotation unlocked" else "Widget rotation locked",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onMovePreviewChanged = { rect ->
                                    widgetMovePreview = rect?.let { homePageIndex to it }
                                },
                                onRemove = {
                                    editingWidgetId = null
                                    widgetMovePreview = null
                                    onRemoveHomeItem(item)
                                },
                                modifier = Modifier
                                    .zIndex(if (isEditingThis) 30f else 1f)
                                    .offset(
                                        x = cellW * displayRect.col - overhang,
                                        y = cellH * displayRect.row - overhang
                                    )
                                    .size(
                                        width = wDp + overhang * 2,
                                        height = hDp + overhang * 2
                                    )
                            )
                        }

                        // Floating lifted ghost of the dragged icon/folder (completely separate from pointerInput!)
                        if (activeDrag != null && dragTargetPage == homePageIndex) {
                            Box(
                                modifier = Modifier
                                    .zIndex(50f)
                                    .offset(x = cellW * dragOriginCol, y = cellH * dragOriginRow)
                                    .offset {
                                        IntOffset(
                                            dragVisualOffset.x.roundToInt(),
                                            dragVisualOffset.y.roundToInt()
                                        )
                                    }
                                    .size(width = cellW, height = cellH)
                                    .graphicsLayer {
                                        scaleX = 1.15f
                                        scaleY = 1.15f
                                        alpha = if (isHoveringRemove) 0.55f else 0.96f
                                    }
                                    .padding(
                                        horizontal = iconPadH,
                                        vertical = iconPadV
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                HomeGridItemContent(
                                    item = activeDrag,
                                    appsByKey = appsByKey,
                                    iconCache = iconCache,
                                    settings = settings,
                                    customIcons = compactedWorkspace.customIcons,
                                    notificationBadges = notificationBadges,
                                    iconSizeDp = iconSizeDp
                                )
                            }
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
private fun HomeGridItemContent(
    item: HomeItem,
    appsByKey: Map<String, InstalledApp>,
    iconCache: IconCache,
    settings: LauncherSettings,
    customIcons: Map<String, com.vanguard.launcher.data.model.CustomIconOverride>,
    notificationBadges: Map<String, Int>,
    iconSizeDp: androidx.compose.ui.unit.Dp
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
                    customIconOverride = customIcons[app.componentKey],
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
                customIcons = customIcons,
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
