package com.vanguard.launcher.ui.home

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.vanguard.launcher.domain.widgets.VanguardWidgetHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class WidgetItemModel(
    val widgetLabel: String,
    val description: String?,
    val spanX: Int,
    val spanY: Int,
    val info: AppWidgetProviderInfo
) {
    val spanText: String get() = "${spanX}×${spanY}"
}

private data class AppWidgetGroup(
    val packageName: String,
    val appLabel: String,
    val widgets: List<WidgetItemModel>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetPickerSheet(
    widgetHost: VanguardWidgetHost,
    columns: Int,
    rows: Int,
    onDismiss: () -> Unit,
    onSelectWidget: (AppWidgetProviderInfo) -> Unit
) {
    val context = LocalContext.current
    val pm = context.packageManager
    val density = LocalDensity.current.density
    var query by remember { mutableStateOf("") }
    var expandedPackages by remember { mutableStateOf(emptySet<String>()) }

    val groupedApps = remember(columns, rows) {
        widgetHost.getInstalledProviders()
            .groupBy { it.provider.packageName }
            .map { (pkg, providers) ->
                val appLabel = runCatching {
                    val appInfo = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(appInfo).toString()
                }.getOrDefault(pkg)

                val widgets = providers.map { info ->
                    val label = runCatching { info.loadLabel(pm) }.getOrNull()
                        ?.takeIf { it.isNotBlank() } ?: appLabel
                    val desc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        runCatching { info.loadDescription(context)?.toString()?.trim() }.getOrNull()
                            ?.takeIf { it.isNotBlank() }
                    } else null
                    val (sx, sy) = widgetHost.computeDefaultSpans(info, columns, rows, density)
                    WidgetItemModel(
                        widgetLabel = label,
                        description = desc,
                        spanX = sx,
                        spanY = sy,
                        info = info
                    )
                }.sortedBy { it.widgetLabel.lowercase() }

                AppWidgetGroup(
                    packageName = pkg,
                    appLabel = appLabel,
                    widgets = widgets
                )
            }
            .sortedBy { it.appLabel.lowercase() }
    }

    val filteredGroups = remember(groupedApps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) groupedApps
        else groupedApps.mapNotNull { group ->
            if (group.appLabel.lowercase().contains(q)) {
                group
            } else {
                val matching = group.widgets.filter {
                    it.widgetLabel.lowercase().contains(q) ||
                        (it.description?.lowercase()?.contains(q) == true)
                }
                if (matching.isNotEmpty()) group.copy(widgets = matching) else null
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .padding(horizontal = 18.dp)
        ) {
            Text(
                text = "Widgets",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search apps or widgets") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (filteredGroups.isEmpty()) {
                Text(
                    text = "No matching widgets found.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filteredGroups, key = { it.packageName }) { group ->
                        val isExpanded = query.isNotBlank() || expandedPackages.contains(group.packageName)
                        ExpandableAppWidgetCard(
                            group = group,
                            expanded = isExpanded,
                            onToggleExpand = {
                                expandedPackages = if (expandedPackages.contains(group.packageName)) {
                                    expandedPackages - group.packageName
                                } else {
                                    expandedPackages + group.packageName
                                }
                            },
                            onSelectWidget = { info ->
                                onDismiss()
                                onSelectWidget(info)
                            }
                        )
                    }
                    item {
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandableAppWidgetCard(
    group: AppWidgetGroup,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onSelectWidget: (AppWidgetProviderInfo) -> Unit
) {
    val context = LocalContext.current
    var appIconBitmap by remember(group.packageName) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(group.packageName) {
        appIconBitmap = withContext(Dispatchers.Default) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(group.packageName)
                drawableToImageBitmap(drawable, maxSizePx = 112)
            }.getOrNull()
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // App group header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (appIconBitmap != null) {
                    Image(
                        bitmap = appIconBitmap!!,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Widgets,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.appLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (group.widgets.size == 1) "1 widget" else "${group.widgets.size} widgets",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Expanded list of widget previews for this app
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    group.widgets.forEach { widget ->
                        WidgetPreviewCard(
                            widget = widget,
                            onClick = { onSelectWidget(widget.info) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetPreviewCard(
    widget: WidgetItemModel,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val densityDpi = context.resources.displayMetrics.densityDpi
    val info = widget.info

    val hasLivePreviewLayout = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.previewLayout != 0
    var previewBitmap by remember(info.provider) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(info.provider) {
        if (!hasLivePreviewLayout) {
            previewBitmap = withContext(Dispatchers.Default) {
                loadWidgetPreviewBitmap(context, info, densityDpi)
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = widget.widgetLabel,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!widget.description.isNullOrBlank()) {
                        Text(
                            text = widget.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = widget.spanText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Visual Widget Preview Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 90.dp, max = 180.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f))
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                if (hasLivePreviewLayout && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    var inflatedOk by remember(info.provider) { mutableStateOf(true) }
                    if (inflatedOk) {
                        AndroidView(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 72.dp, max = 160.dp),
                            factory = { ctx ->
                                FrameLayout(ctx).apply {
                                    isClickable = false
                                    isFocusable = false
                                    val rendered = runCatching {
                                        val rv = RemoteViews(info.provider.packageName, info.previewLayout)
                                        rv.apply(ctx, this)
                                    }.getOrNull()
                                    if (rendered != null) {
                                        rendered.isClickable = false
                                        rendered.isFocusable = false
                                        addView(rendered)
                                    } else {
                                        inflatedOk = false
                                    }
                                }
                            }
                        )
                    } else {
                        // Fallback if RemoteViews previewLayout couldn't be inflated
                        LaunchedEffect(info.provider) {
                            previewBitmap = withContext(Dispatchers.Default) {
                                loadWidgetPreviewBitmap(context, info, densityDpi)
                            }
                        }
                        StaticWidgetPreviewImage(previewBitmap)
                    }
                } else {
                    StaticWidgetPreviewImage(previewBitmap)
                }
            }
        }
    }
}

@Composable
private fun StaticWidgetPreviewImage(bitmap: ImageBitmap?) {
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "Widget preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 70.dp, max = 156.dp)
                .clip(RoundedCornerShape(10.dp))
        )
    } else {
        Icon(
            imageVector = Icons.Outlined.Widgets,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(36.dp)
        )
    }
}

private fun loadWidgetPreviewBitmap(
    context: Context,
    info: AppWidgetProviderInfo,
    densityDpi: Int
): ImageBitmap? {
    val previewDrawable: Drawable? = runCatching {
        info.loadPreviewImage(context, densityDpi)
    }.getOrNull() ?: runCatching {
        info.loadIcon(context, densityDpi)
    }.getOrNull()
    return previewDrawable?.let { drawableToImageBitmap(it, maxSizePx = 560) }
}

private fun drawableToImageBitmap(drawable: Drawable, maxSizePx: Int): ImageBitmap? {
    return runCatching {
        val iw = drawable.intrinsicWidth.takeIf { it > 0 } ?: 240
        val ih = drawable.intrinsicHeight.takeIf { it > 0 } ?: 160
        val scale = minOf(1f, maxSizePx.toFloat() / maxOf(iw, ih).toFloat())
        val w = (iw * scale).toInt().coerceIn(48, maxSizePx)
        val h = (ih * scale).toInt().coerceIn(48, maxSizePx)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, w, h)
        drawable.draw(canvas)
        bmp.asImageBitmap()
    }.getOrNull()
}
