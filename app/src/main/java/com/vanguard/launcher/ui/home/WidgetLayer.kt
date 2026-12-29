package com.vanguard.launcher.ui.home

import android.appwidget.AppWidgetProviderInfo
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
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
    val providerInfo: AppWidgetProviderInfo? = remember(item.appWidgetId) {
        widgetHost.getWidgetInfo(item.appWidgetId)
    }
    val cornerRadiusDp = if (settings.widgetRoundedCorners) settings.widgetCornerRadiusDp.dp else 0.dp
    val cornerRadiusPx = with(density) { cornerRadiusDp.toPx() }
    val widgetPadDp = settings.widgetPaddingDp.dp
    val innerWidthDp = (widthDp - widgetPadDp * 2).coerceAtLeast(32.dp)
    val innerHeightDp = (heightDp - widgetPadDp * 2).coerceAtLeast(32.dp)

    Box(
        modifier = modifier
            .padding(widgetPadDp)
            .clip(RoundedCornerShape(cornerRadiusDp))
            .then(
                if (isEditing) {
                    Modifier.border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(cornerRadiusDp)
                    )
                } else Modifier
            )
            .combinedClickable(
                onClick = { if (isEditing) onFinishEdit() },
                onLongClick = { if (!settings.lockHomeScreen) onRequestEdit() }
            )
    ) {
        if (providerInfo != null && item.appWidgetId >= 0) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val hostView = widgetHost.createView(ctx, item.appWidgetId, providerInfo)
                    hostView.setAppWidget(item.appWidgetId, providerInfo)
                    (hostView as? VanguardAppWidgetHostView)?.setCornerRadiusPx(cornerRadiusPx)
                    hostView
                },
                update = { hostView ->
                    (hostView as? VanguardAppWidgetHostView)?.setCornerRadiusPx(cornerRadiusPx)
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
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                shape = RoundedCornerShape(cornerRadiusDp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "Widget unavailable\nLong-press to remove",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (isEditing && !settings.lockHomeScreen) {
            val canResize = widgetHost.isWidgetResizable(providerInfo, settings.enforceWidgetResizing)
            val (minSpanX, minSpanY) = widgetHost.computeMinSpans(
                info = providerInfo,
                columns = settings.homeColumns,
                rows = settings.homeRows,
                density = density.density,
                removeSizeLimit = settings.removeWidgetSizeLimit
            )
            WidgetEditControlsOverlay(
                item = item,
                canResize = canResize,
                minSpanX = minSpanX,
                minSpanY = minSpanY,
                maxCols = settings.homeColumns,
                maxRows = settings.homeRows,
                onUpdate = onResizeOrMove,
                onRemove = onRemove,
                onDone = onFinishEdit
            )
        }
    }
}

@Composable
private fun WidgetEditControlsOverlay(
    item: HomeItem,
    canResize: Boolean,
    minSpanX: Int,
    minSpanY: Int,
    maxCols: Int,
    maxRows: Int,
    onUpdate: (HomeItem) -> Unit,
    onRemove: () -> Unit,
    onDone: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f))
            .padding(6.dp)
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "${item.spanX}×${item.spanY} · (${item.col + 1},${item.row + 1})",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )

            // Move position controls
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                MiniControlButton(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Move left") {
                    if (item.col > 0) onUpdate(item.copy(col = item.col - 1))
                }
                MiniControlButton(Icons.Outlined.KeyboardArrowUp, "Move up") {
                    if (item.row > 0) onUpdate(item.copy(row = item.row - 1))
                }
                MiniControlButton(Icons.Outlined.KeyboardArrowDown, "Move down") {
                    if (item.row + item.spanY < maxRows) onUpdate(item.copy(row = item.row + 1))
                }
                MiniControlButton(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Move right") {
                    if (item.col + item.spanX < maxCols) onUpdate(item.copy(col = item.col + 1))
                }
            }

            // Resize controls (if resizable or Enforce Widget Resizing is enabled)
            if (canResize) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("W", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    MiniControlButton(Icons.Outlined.Remove, "Narrower") {
                        if (item.spanX > minSpanX) onUpdate(item.copy(spanX = item.spanX - 1))
                    }
                    MiniControlButton(Icons.Outlined.Add, "Wider") {
                        val nextW = (item.spanX + 1).coerceAtMost(maxCols)
                        val nextCol = item.col.coerceAtMost(maxCols - nextW)
                        onUpdate(item.copy(col = nextCol, spanX = nextW))
                    }
                    Text("H", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    MiniControlButton(Icons.Outlined.Remove, "Shorter") {
                        if (item.spanY > minSpanY) onUpdate(item.copy(spanY = item.spanY - 1))
                    }
                    MiniControlButton(Icons.Outlined.Add, "Taller") {
                        val nextH = (item.spanY + 1).coerceAtMost(maxRows)
                        val nextRow = item.row.coerceAtMost(maxRows - nextH)
                        onUpdate(item.copy(row = nextRow, spanY = nextH))
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniControlButton(Icons.Outlined.DeleteOutline, "Remove widget", tint = Color(0xFFFF8A80)) {
                    onRemove()
                }
                MiniControlButton(Icons.Outlined.Check, "Done editing", tint = Color(0xFFA5D6A7)) {
                    onDone()
                }
            }
        }
    }
}

@Composable
private fun MiniControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.65f))
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
    }
}
