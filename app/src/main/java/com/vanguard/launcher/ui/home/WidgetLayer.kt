package com.vanguard.launcher.ui.home

import android.appwidget.AppWidgetProviderInfo
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.vanguard.launcher.data.model.HomeItem
import com.vanguard.launcher.data.model.LauncherSettings
import com.vanguard.launcher.domain.widgets.VanguardAppWidgetHostView
import com.vanguard.launcher.domain.widgets.VanguardWidgetHost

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
    isEditing: Boolean,
    onRequestEdit: () -> Unit,
    onFinishEdit: () -> Unit,
    onResizeOrMove: (HomeItem) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val latestItem by rememberUpdatedState(item)
    val latestOnRequestEdit by rememberUpdatedState(onRequestEdit)
    val latestOnResizeOrMove by rememberUpdatedState(onResizeOrMove)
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
    val cellWPx = with(density) { cellWidthDp.toPx().coerceAtLeast(48f) }
    val cellHPx = with(density) { cellHeightDp.toPx().coerceAtLeast(48f) }

    Box(modifier = modifier) {
        // Inner widget surface
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(widgetPadDp)
                .clip(RoundedCornerShape(cornerRadiusDp))
                .then(
                    if (isEditing && !settings.lockHomeScreen) {
                        Modifier
                            .border(
                                width = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary,
                                shape = RoundedCornerShape(cornerRadiusDp)
                            )
                            .pointerInput(item.id, cellWPx, cellHPx) {
                                var accumX = 0f
                                var accumY = 0f
                                detectDragGestures(
                                    onDragEnd = {
                                        accumX = 0f
                                        accumY = 0f
                                    },
                                    onDragCancel = {
                                        accumX = 0f
                                        accumY = 0f
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        accumX += dragAmount.x
                                        accumY += dragAmount.y
                                        val cur = latestItem
                                        val maxCols = latestGridCols
                                        val maxRows = latestGridRows
                                        var nextCol = cur.col
                                        var nextRow = cur.row
                                        val stepX = (accumX / (cellWPx * 0.85f)).toInt()
                                        val stepY = (accumY / (cellHPx * 0.85f)).toInt()
                                        if (stepX != 0) {
                                            nextCol = (cur.col + stepX).coerceIn(0, (maxCols - cur.spanX).coerceAtLeast(0))
                                            accumX -= stepX * cellWPx * 0.85f
                                        }
                                        if (stepY != 0) {
                                            nextRow = (cur.row + stepY).coerceIn(0, (maxRows - cur.spanY).coerceAtLeast(0))
                                            accumY -= stepY * cellHPx * 0.85f
                                        }
                                        if (nextCol != cur.col || nextRow != cur.row) {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            latestOnResizeOrMove(cur.copy(col = nextCol, row = nextRow))
                                        }
                                    }
                                )
                            }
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

            // Floating compact toolbar (size indicator + Remove + Done) inside top of edit frame
            if (isEditing && !settings.lockHomeScreen) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.94f),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${item.spanX}×${item.spanY}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Remove widget",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable(onClick = onRemove)
                        )
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "Done resizing",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable(onClick = onFinishEdit)
                        )
                    }
                }
            }
        }

        // Draggable 4-Edge Arrow Resize Handles when touch-and-held!
        if (isEditing && !settings.lockHomeScreen) {
            val canResize = widgetHost.isWidgetResizable(providerInfo, settings.enforceWidgetResizing)
            if (canResize) {
                val (minSpanX, minSpanY) = widgetHost.computeMinSpans(
                    info = providerInfo,
                    columns = gridColumns,
                    rows = gridRows,
                    density = density.density,
                    removeSizeLimit = settings.removeWidgetSizeLimit
                )
                val maxCols = gridColumns
                val maxRows = gridRows

                // RIGHT edge draggable arrow handle (grow/shrink right)
                DraggableResizeArrowHandle(
                    icon = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = "Drag right edge to resize width",
                    isHorizontal = true,
                    cellStepPx = cellWPx * 0.7f,
                    onStep = { delta ->
                        val cur = latestItem
                        val nextSpanX = (cur.spanX + delta).coerceIn(minSpanX, maxCols - cur.col)
                        if (nextSpanX != cur.spanX) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            latestOnResizeOrMove(cur.copy(spanX = nextSpanX))
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = 6.dp)
                )

                // LEFT edge draggable arrow handle (grow/shrink left)
                DraggableResizeArrowHandle(
                    icon = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    contentDescription = "Drag left edge to resize width",
                    isHorizontal = true,
                    cellStepPx = cellWPx * 0.7f,
                    onStep = { delta ->
                        // Dragging left (delta < 0) grows spanX and shifts col left; dragging right shrinks from left
                        val cur = latestItem
                        val rightEdge = cur.col + cur.spanX
                        val desiredCol = (cur.col + delta).coerceIn(0, (rightEdge - minSpanX).coerceAtLeast(0))
                        val nextSpanX = (rightEdge - desiredCol).coerceIn(minSpanX, maxCols)
                        val finalCol = (rightEdge - nextSpanX).coerceAtLeast(0)
                        if (finalCol != cur.col || nextSpanX != cur.spanX) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            latestOnResizeOrMove(cur.copy(col = finalCol, spanX = nextSpanX))
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = (-6).dp)
                )

                // BOTTOM edge draggable arrow handle (grow/shrink bottom)
                DraggableResizeArrowHandle(
                    icon = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = "Drag bottom edge to resize height",
                    isHorizontal = false,
                    cellStepPx = cellHPx * 0.7f,
                    onStep = { delta ->
                        val cur = latestItem
                        val nextSpanY = (cur.spanY + delta).coerceIn(minSpanY, maxRows - cur.row)
                        if (nextSpanY != cur.spanY) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            latestOnResizeOrMove(cur.copy(spanY = nextSpanY))
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = 6.dp)
                )

                // TOP edge draggable arrow handle (grow/shrink top)
                DraggableResizeArrowHandle(
                    icon = Icons.Outlined.KeyboardArrowUp,
                    contentDescription = "Drag top edge to resize height",
                    isHorizontal = false,
                    cellStepPx = cellHPx * 0.7f,
                    onStep = { delta ->
                        // Dragging up (delta < 0) grows spanY and shifts row up; dragging down shrinks from top
                        val cur = latestItem
                        val bottomEdge = cur.row + cur.spanY
                        val desiredRow = (cur.row + delta).coerceIn(0, (bottomEdge - minSpanY).coerceAtLeast(0))
                        val nextSpanY = (bottomEdge - desiredRow).coerceIn(minSpanY, maxRows)
                        val finalRow = (bottomEdge - nextSpanY).coerceAtLeast(0)
                        if (finalRow != cur.row || nextSpanY != cur.spanY) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            latestOnResizeOrMove(cur.copy(row = finalRow, spanY = nextSpanY))
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-6).dp)
                )
            }
        }
    }
}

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
    var accum by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .size(34.dp)
            .shadow(elevation = 6.dp, shape = CircleShape)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .border(2.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f), CircleShape)
            .pointerInput(isHorizontal) {
                detectDragGestures(
                    onDragStart = { accum = 0f },
                    onDragEnd = { accum = 0f },
                    onDragCancel = { accum = 0f },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accum += if (isHorizontal) dragAmount.x else dragAmount.y
                        val stepSize = latestStepPx
                        val steps = (accum / stepSize).toInt()
                        if (steps != 0) {
                            accum -= steps * stepSize
                            latestOnStep(steps)
                        }
                    }
                )
            },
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
