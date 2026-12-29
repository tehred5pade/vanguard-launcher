package com.vanguard.launcher.ui.home

import android.appwidget.AppWidgetProviderInfo
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.vanguard.launcher.data.model.GridRect
import com.vanguard.launcher.data.model.HomeItem
import com.vanguard.launcher.data.model.LauncherSettings
import com.vanguard.launcher.domain.widgets.VanguardAppWidgetHostView
import com.vanguard.launcher.domain.widgets.VanguardWidgetHost
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

val WIDGET_EDIT_HANDLE_OVERHANG: Dp = 24.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WidgetCellView(
    item: HomeItem,
    widgetHost: VanguardWidgetHost,
    settings: LauncherSettings,
    gridColumns: Int,
    gridRows: Int,
    cellWidthDp: Dp,
    cellHeightDp: Dp,
    widthDp: Dp,
    heightDp: Dp,
    handleOverhangDp: Dp,
    isEditing: Boolean,
    onRequestEdit: () -> Unit,
    onFinishEdit: () -> Unit,
    onResizeOrMove: (HomeItem) -> Unit,
    onToggleRotationLock: () -> Unit,
    onMovePreviewChanged: (GridRect?) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val latestItem by rememberUpdatedState(item)
    val latestOnRequestEdit by rememberUpdatedState(onRequestEdit)
    val latestOnResizeOrMove by rememberUpdatedState(onResizeOrMove)
    val latestOnToggleRotationLock by rememberUpdatedState(onToggleRotationLock)
    val latestOnMovePreviewChanged by rememberUpdatedState(onMovePreviewChanged)
    val latestSettings by rememberUpdatedState(settings)
    val latestGridCols by rememberUpdatedState(gridColumns)
    val latestGridRows by rememberUpdatedState(gridRows)

    val providerInfo: AppWidgetProviderInfo? = remember(item.appWidgetId) {
        widgetHost.getWidgetInfo(item.appWidgetId)
    }
    val cornerRadiusDp = if (settings.widgetRoundedCorners) settings.widgetCornerRadiusDp.dp else 0.dp
    val cornerRadiusPx = with(density) { cornerRadiusDp.toPx() }
    val widgetPadDp = settings.widgetPaddingDp.dp
    val innerWidthDp = (widthDp - widgetPadDp * 2).coerceAtLeast(32.dp)
    val innerHeightDp = (heightDp - widgetPadDp * 2).coerceAtLeast(32.dp)
    val cellWPx = with(density) { cellWidthDp.toPx().coerceAtLeast(36f) }
    val cellHPx = with(density) { cellHeightDp.toPx().coerceAtLeast(36f) }
    val latestCellWPx by rememberUpdatedState(cellWPx)
    val latestCellHPx by rememberUpdatedState(cellHPx)

    // Smooth 1:1 visual glide offset while dragging the widget body (window-space delta, zero jitter!)
    var liveMoveOffset by remember(item.id, isEditing) { mutableStateOf(Offset.Zero) }
    var isActivelyMoving by remember(item.id, isEditing) { mutableStateOf(false) }

    Box(
        modifier = modifier.graphicsLayer {
            translationX = liveMoveOffset.x
            translationY = liveMoveOffset.y
            if (isActivelyMoving) {
                scaleX = 1.03f
                scaleY = 1.03f
                alpha = 0.92f
            }
        }
    ) {
        // Inner widget surface (inset by handleOverhangDp so 48dp handles stay 100% inside hit bounds!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(handleOverhangDp)
                .padding(widgetPadDp)
                .clip(RoundedCornerShape(cornerRadiusDp))
                .then(
                    if (isEditing && !settings.lockHomeScreen) {
                        Modifier.border(
                            width = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(cornerRadiusDp)
                        )
                    } else Modifier
                )
        ) {
            if (providerInfo != null && item.appWidgetId >= 0) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val hostView = widgetHost.createView(ctx, item.appWidgetId, providerInfo)
                        hostView.setAppWidget(item.appWidgetId, providerInfo)
                        (hostView as? VanguardAppWidgetHostView)?.apply {
                            setCornerRadiusPx(cornerRadiusPx)
                            interceptAllTouchesForEdit = isEditing
                            onWidgetLongPress = {
                                if (!latestSettings.lockHomeScreen) {
                                    latestOnRequestEdit()
                                }
                            }
                        }
                        hostView
                    },
                    update = { hostView ->
                        (hostView as? VanguardAppWidgetHostView)?.apply {
                            setCornerRadiusPx(cornerRadiusPx)
                            interceptAllTouchesForEdit = isEditing
                            onWidgetLongPress = {
                                if (!latestSettings.lockHomeScreen) {
                                    latestOnRequestEdit()
                                }
                            }
                        }
                        val wDpInt = innerWidthDp.value.toInt().coerceAtLeast(24)
                        val hDpInt = innerHeightDp.value.toInt().coerceAtLeast(24)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            hostView.updateAppWidgetSize(
                                Bundle(),
                                listOf(SizeF(wDpInt.toFloat(), hDpInt.toFloat()))
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            hostView.updateAppWidgetSize(null, wDpInt, hDpInt, wDpInt, hDpInt)
                        }
                    }
                )
            } else {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .combinedClickable(
                            onClick = { if (isEditing) onFinishEdit() },
                            onLongClick = { if (!settings.lockHomeScreen) onRequestEdit() }
                        ),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(cornerRadiusDp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Widget unavailable\nTouch & hold to remove",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Dedicated Compose Move-Capture Overlay ABOVE AndroidView while editing:
            // AndroidView can never steal touches; dragging anywhere inside glides smoothly 1:1!
            if (isEditing && !settings.lockHomeScreen) {
                var overlayCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(5f)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                        .onGloballyPositioned { overlayCoords = it }
                        .pointerInput(item.id) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val coordsAtDown = overlayCoords ?: return@awaitEachGesture
                                val startWin = coordsAtDown.localToWindow(down.position)
                                val startItem = latestItem
                                val maxCols = latestGridCols
                                val maxRows = latestGridRows
                                val cW = latestCellWPx
                                val cH = latestCellHPx
                                val touchSlop = viewConfiguration.touchSlop

                                var started = false
                                var targetCol = startItem.col
                                var targetRow = startItem.row

                                try {
                                    while (true) {
                                        val ev = awaitPointerEvent(PointerEventPass.Main)
                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!ch.pressed) {
                                            if (started) ch.consume()
                                            break
                                        }
                                        val currentCoords = overlayCoords ?: break
                                        val curWin = currentCoords.localToWindow(ch.position)
                                        val dx = curWin.x - startWin.x
                                        val dy = curWin.y - startWin.y

                                        if (!started && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                                            started = true
                                            isActivelyMoving = true
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        }
                                        if (started) {
                                            ch.consume()
                                            val minDx = -startItem.col * cW
                                            val maxDx = (maxCols - startItem.spanX - startItem.col).coerceAtLeast(0) * cW
                                            val minDy = -startItem.row * cH
                                            val maxDy = (maxRows - startItem.spanY - startItem.row).coerceAtLeast(0) * cH
                                            val clampedDx = dx.coerceIn(minDx, maxDx)
                                            val clampedDy = dy.coerceIn(minDy, maxDy)
                                            liveMoveOffset = Offset(clampedDx, clampedDy)

                                            val nextCol = (startItem.col + (clampedDx / cW).roundToInt())
                                                .coerceIn(0, (maxCols - startItem.spanX).coerceAtLeast(0))
                                            val nextRow = (startItem.row + (clampedDy / cH).roundToInt())
                                                .coerceIn(0, (maxRows - startItem.spanY).coerceAtLeast(0))
                                            if (nextCol != targetCol || nextRow != targetRow) {
                                                targetCol = nextCol
                                                targetRow = nextRow
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            }
                                            latestOnMovePreviewChanged(
                                                GridRect(targetCol, targetRow, startItem.spanX, startItem.spanY)
                                            )
                                        }
                                    }

                                    if (started && (targetCol != startItem.col || targetRow != startItem.row)) {
                                        latestOnResizeOrMove(startItem.copy(col = targetCol, row = targetRow))
                                    }
                                } finally {
                                    isActivelyMoving = false
                                    liveMoveOffset = Offset.Zero
                                    latestOnMovePreviewChanged(null)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (!isActivelyMoving && innerHeightDp >= 72.dp && innerWidthDp >= 120.dp) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.86f),
                            shadowElevation = 3.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.OpenWith,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Drag to move",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Floating Top-Right Toolbar: Size badge + Rotation Lock toggle + Remove + Done
            if (isEditing && !settings.lockHomeScreen) {
                val rotationLocked = !item.allowWidgetRotation
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.96f),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .zIndex(25f)
                        .padding(6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${item.spanX}×${item.spanY}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )

                        // Per-widget Rotation Lock button (lock with circling arrow: unlocked = can rotate, locked = blocked)
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(
                                    if (rotationLocked) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                    } else {
                                        Color.Transparent
                                    }
                                )
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    latestOnToggleRotationLock()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            WidgetRotationLockIcon(
                                locked = rotationLocked,
                                tint = if (rotationLocked) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onRemove),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Remove widget",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onFinishEdit),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = "Done resizing",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Draggable 4-Edge Arrow Resize Handles (48dp touch targets 100% INSIDE hit bounds, window-space tracking!)
        if (isEditing && !settings.lockHomeScreen && !isActivelyMoving) {
            val canResize = widgetHost.isWidgetResizable(providerInfo, settings.enforceWidgetResizing)
            if (canResize) {
                val (minSpanX, minSpanY) = widgetHost.computeMinSpans(
                    info = providerInfo,
                    columns = gridColumns,
                    rows = gridRows,
                    density = density.density,
                    removeSizeLimit = settings.removeWidgetSizeLimit
                )

                // RIGHT edge handle
                DraggableResizeArrowHandle(
                    icon = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = "Drag right edge to resize width",
                    isHorizontal = true,
                    cellStepPx = cellWPx,
                    onStep = { delta ->
                        val cur = latestItem
                        val nextSpanX = (cur.spanX + delta).coerceIn(minSpanX, latestGridCols - cur.col)
                        if (nextSpanX != cur.spanX) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            latestOnResizeOrMove(cur.copy(spanX = nextSpanX))
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .zIndex(20f)
                )

                // LEFT edge handle
                DraggableResizeArrowHandle(
                    icon = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    contentDescription = "Drag left edge to resize width",
                    isHorizontal = true,
                    cellStepPx = cellWPx,
                    onStep = { delta ->
                        val cur = latestItem
                        val rightEdge = cur.col + cur.spanX
                        val desiredCol = (cur.col + delta).coerceIn(0, (rightEdge - minSpanX).coerceAtLeast(0))
                        val nextSpanX = (rightEdge - desiredCol).coerceIn(minSpanX, latestGridCols)
                        val finalCol = (rightEdge - nextSpanX).coerceAtLeast(0)
                        if (finalCol != cur.col || nextSpanX != cur.spanX) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            latestOnResizeOrMove(cur.copy(col = finalCol, spanX = nextSpanX))
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .zIndex(20f)
                )

                // BOTTOM edge handle
                DraggableResizeArrowHandle(
                    icon = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = "Drag bottom edge to resize height",
                    isHorizontal = false,
                    cellStepPx = cellHPx,
                    onStep = { delta ->
                        val cur = latestItem
                        val nextSpanY = (cur.spanY + delta).coerceIn(minSpanY, latestGridRows - cur.row)
                        if (nextSpanY != cur.spanY) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            latestOnResizeOrMove(cur.copy(spanY = nextSpanY))
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(20f)
                )

                // TOP edge handle
                DraggableResizeArrowHandle(
                    icon = Icons.Outlined.KeyboardArrowUp,
                    contentDescription = "Drag top edge to resize height",
                    isHorizontal = false,
                    cellStepPx = cellHPx,
                    onStep = { delta ->
                        val cur = latestItem
                        val bottomEdge = cur.row + cur.spanY
                        val desiredRow = (cur.row + delta).coerceIn(0, (bottomEdge - minSpanY).coerceAtLeast(0))
                        val nextSpanY = (bottomEdge - desiredRow).coerceIn(minSpanY, latestGridRows)
                        val finalRow = (bottomEdge - nextSpanY).coerceAtLeast(0)
                        if (finalRow != cur.row || nextSpanY != cur.spanY) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            latestOnResizeOrMove(cur.copy(row = finalRow, spanY = nextSpanY))
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .zIndex(20f)
                )
            }
        }
    }
}

/**
 * Custom vector-crisp Canvas icon: padlock inside circling rotation arrows.
 * - [locked] == true: closed padlock shackle (widget rotation blocked)
 * - [locked] == false: open/unlocked padlock shackle (widget can rotate)
 */
@Composable
fun WidgetRotationLockIcon(
    locked: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier.semantics {
            contentDescription = if (locked) {
                "Widget rotation locked (tap to allow rotation)"
            } else {
                "Widget rotation unlocked (tap to lock rotation)"
            }
        }
    ) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val strokeW = (w * 0.085f).coerceAtLeast(1.5f)
        val arcStroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Outer circling arrows (top-right and bottom-left arcs)
        val radius = w * 0.42f
        val arcTopLeft = Offset(cx - radius, cy - radius)
        val arcSize = Size(radius * 2f, radius * 2f)

        // Top arc: from 215° sweep +130° (ends at 345°)
        drawArc(
            color = tint,
            startAngle = 210f,
            sweepAngle = 132f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = arcStroke
        )
        // Arrowhead at end of top arc (~342°)
        run {
            val rad = (342.0 * PI / 180.0).toFloat()
            val tip = Offset(cx + radius * cos(rad), cy + radius * sin(rad))
            val headLen = w * 0.14f
            val path = Path().apply {
                moveTo(tip.x - headLen * 0.95f, tip.y - headLen * 0.25f)
                lineTo(tip.x, tip.y)
                lineTo(tip.x + headLen * 0.22f, tip.y - headLen * 0.95f)
            }
            drawPath(path, color = tint, style = arcStroke)
        }

        // Bottom arc: from 30° sweep +132° (ends at 162°)
        drawArc(
            color = tint,
            startAngle = 30f,
            sweepAngle = 132f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = arcStroke
        )
        // Arrowhead at end of bottom arc (~162°)
        run {
            val rad = (162.0 * PI / 180.0).toFloat()
            val tip = Offset(cx + radius * cos(rad), cy + radius * sin(rad))
            val headLen = w * 0.14f
            val path = Path().apply {
                moveTo(tip.x + headLen * 0.95f, tip.y + headLen * 0.25f)
                lineTo(tip.x, tip.y)
                lineTo(tip.x - headLen * 0.22f, tip.y + headLen * 0.95f)
            }
            drawPath(path, color = tint, style = arcStroke)
        }

        // Center padlock body
        val bodyW = w * 0.34f
        val bodyH = h * 0.26f
        val bodyLeft = cx - bodyW * 0.5f
        val bodyTop = cy + h * 0.01f
        drawRoundRect(
            color = tint,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
            style = if (locked) androidx.compose.ui.graphics.drawscope.Fill else Stroke(width = strokeW * 0.95f)
        )

        // Padlock shackle: closed when locked, lifted/open on right side when unlocked!
        val shackleR = bodyW * 0.31f
        val shackleStroke = Stroke(width = strokeW * 0.95f, cap = StrokeCap.Round)
        if (locked) {
            val shacklePath = Path().apply {
                moveTo(cx - shackleR, bodyTop)
                lineTo(cx - shackleR, bodyTop - h * 0.07f)
                cubicTo(
                    cx - shackleR, bodyTop - h * 0.22f,
                    cx + shackleR, bodyTop - h * 0.22f,
                    cx + shackleR, bodyTop - h * 0.07f
                )
                lineTo(cx + shackleR, bodyTop)
            }
            drawPath(shacklePath, color = tint, style = shackleStroke)
        } else {
            // Unlocked shackle: attached on left, arched higher & clearly open on the right!
            val shacklePath = Path().apply {
                moveTo(cx - shackleR, bodyTop)
                lineTo(cx - shackleR, bodyTop - h * 0.11f)
                cubicTo(
                    cx - shackleR, bodyTop - h * 0.25f,
                    cx + shackleR * 1.15f, bodyTop - h * 0.25f,
                    cx + shackleR * 1.15f, bodyTop - h * 0.12f
                )
            }
            drawPath(shacklePath, color = tint, style = shackleStroke)
        }
    }
}

/**
 * 48dp touch-target resize handle using window-space pointer tracking so dragging
 * ANY edge (including left & top edges that shift layout origin) is 100% smooth and jitter-free.
 */
@Composable
private fun DraggableResizeArrowHandle(
    icon: ImageVector,
    contentDescription: String,
    isHorizontal: Boolean,
    cellStepPx: Float,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestOnStep by rememberUpdatedState(onStep)
    val latestStepPx by rememberUpdatedState(cellStepPx.coerceAtLeast(36f))
    var handleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var isPressed by remember { mutableStateOf(false) }

    // Generous 48dp touch zone centered over the visible 36dp circle handle
    Box(
        modifier = modifier
            .size(48.dp)
            .onGloballyPositioned { handleCoords = it }
            .pointerInput(isHorizontal) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val coordsAtDown = handleCoords ?: return@awaitEachGesture
                    var anchorWin = coordsAtDown.localToWindow(down.position)
                    isPressed = true
                    try {
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Main)
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            ch.consume()
                            if (!ch.pressed) break
                            val coords = handleCoords ?: break
                            val curWin = coords.localToWindow(ch.position)
                            val stepSize = latestStepPx
                            val delta = if (isHorizontal) curWin.x - anchorWin.x else curWin.y - anchorWin.y
                            // Trigger cleanly once finger moves ~65% of a cell
                            val steps = when {
                                delta >= stepSize * 0.65f -> ((delta + stepSize * 0.35f) / stepSize).toInt().coerceAtLeast(1)
                                delta <= -stepSize * 0.65f -> -(((-delta) + stepSize * 0.35f) / stepSize).toInt().coerceAtLeast(1)
                                else -> 0
                            }
                            if (steps != 0) {
                                anchorWin = if (isHorizontal) {
                                    Offset(anchorWin.x + steps * stepSize, anchorWin.y)
                                } else {
                                    Offset(anchorWin.x, anchorWin.y + steps * stepSize)
                                }
                                latestOnStep(steps)
                            }
                        }
                    } finally {
                        isPressed = false
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(if (isPressed) 40.dp else 36.dp)
                .shadow(elevation = if (isPressed) 8.dp else 5.dp, shape = CircleShape)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .border(2.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
