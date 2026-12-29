package com.vanguard.launcher.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vanguard.launcher.data.model.CustomIconOverride
import com.vanguard.launcher.data.model.IconShape
import com.vanguard.launcher.data.model.InstalledApp
import com.vanguard.launcher.domain.apps.IconCache
import com.vanguard.launcher.ui.theme.IconShapes

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIconTile(
    app: InstalledApp,
    iconCache: IconCache,
    iconShape: IconShape,
    iconPackPackage: String?,
    monochromeEnabled: Boolean,
    customIconOverride: CustomIconOverride?,
    iconSizeDp: Dp,
    showLabel: Boolean,
    labelSizeSp: Int,
    labelColor: Color,
    useTextShadow: Boolean,
    notificationCount: Int,
    showNotificationDots: Boolean,
    showNotificationCount: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    customLabel: String? = null,
    enableBuiltInClick: Boolean = true
) {
    val monoFg = MaterialTheme.colorScheme.onPrimaryContainer.toArgb()
    val monoBg = MaterialTheme.colorScheme.primaryContainer.toArgb()

    // Synchronous memory cache fast path -> zero LaunchedEffect latency or recomposition during 120fps scroll!
    val cacheKey = remember(
        app.componentKey,
        iconShape,
        iconPackPackage,
        monochromeEnabled,
        monoFg,
        monoBg,
        customIconOverride
    ) {
        iconCache.buildCacheKey(
            componentKey = app.componentKey,
            iconShape = iconShape,
            iconPackPackage = iconPackPackage,
            monochromeEnabled = monochromeEnabled,
            monochromeFgArgb = monoFg,
            monochromeBgArgb = monoBg,
            override = customIconOverride
        )
    }

    val cachedNow = remember(cacheKey) { iconCache.getCachedIcon(cacheKey) }
    var iconBitmap by remember(cacheKey) { mutableStateOf(cachedNow) }

    if (iconBitmap == null) {
        LaunchedEffect(cacheKey) {
            iconBitmap = iconCache.getIcon(
                app = app,
                iconShape = iconShape,
                iconPackPackage = iconPackPackage,
                monochromeEnabled = monochromeEnabled,
                monochromeFgArgb = monoFg,
                monochromeBgArgb = monoBg,
                override = customIconOverride
            )
        }
    }

    val displayLabel = customLabel?.takeIf { it.isNotBlank() } ?: app.label
    val baseBodySmall = MaterialTheme.typography.bodySmall
    val labelStyle = remember(baseBodySmall, useTextShadow) {
        if (useTextShadow) {
            baseBodySmall.copy(
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.72f),
                    blurRadius = 6f
                )
            )
        } else {
            baseBodySmall
        }
    }

    Column(
        modifier = if (enableBuiltInClick) {
            modifier.combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
        } else {
            modifier
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(iconSizeDp),
            contentAlignment = Alignment.Center
        ) {
            val bmp = iconBitmap
            if (bmp != null) {
                // Shape mask is already baked into the cached bitmap off-thread -> zero per-frame GPU path clipping!
                Image(
                    bitmap = bmp,
                    contentDescription = displayLabel,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val fallbackShape = remember(iconShape) { IconShapes.toComposeShape(iconShape) }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(fallbackShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = displayLabel.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Notification Dot / Badge
            if (showNotificationDots && notificationCount > 0) {
                val badgeBg = MaterialTheme.colorScheme.primary
                val badgeFg = MaterialTheme.colorScheme.onPrimary
                if (showNotificationCount) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 3.dp, y = (-3).dp)
                            .clip(CircleShape)
                            .background(badgeBg)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (notificationCount > 99) "99+" else notificationCount.toString(),
                            color = badgeFg,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 10.sp
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 1.dp, y = (-1).dp)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(badgeBg)
                    )
                }
            }
        }

        if (showLabel) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = displayLabel,
                color = labelColor,
                fontSize = labelSizeSp.sp,
                lineHeight = (labelSizeSp + 2).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = labelStyle
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderIconTile(
    folderName: String,
    previewApps: List<InstalledApp>,
    iconCache: IconCache,
    iconShape: IconShape,
    iconPackPackage: String?,
    monochromeEnabled: Boolean,
    customIcons: Map<String, CustomIconOverride>,
    iconSizeDp: Dp,
    showLabel: Boolean,
    labelSizeSp: Int,
    labelColor: Color,
    useTextShadow: Boolean,
    totalNotifications: Int,
    showNotificationDots: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    enableBuiltInClick: Boolean = true
) {
    val shape = remember(iconShape) { IconShapes.toComposeShape(iconShape) }
    val monoFg = MaterialTheme.colorScheme.onPrimaryContainer.toArgb()
    val monoBg = MaterialTheme.colorScheme.primaryContainer.toArgb()
    val miniApps = remember(previewApps) { previewApps.take(4) }

    Column(
        modifier = if (enableBuiltInClick) {
            modifier.combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
        } else {
            modifier
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(modifier = Modifier.size(iconSizeDp)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f))
                    .padding(5.dp)
            ) {
                val miniSize = (iconSizeDp - 14.dp) / 2f
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    for (r in 0..1) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.size(width = iconSizeDp - 10.dp, height = miniSize)
                        ) {
                            for (c in 0..1) {
                                val app = miniApps.getOrNull(r * 2 + c)
                                if (app != null) {
                                    val override = customIcons[app.componentKey]
                                    val key = remember(app.componentKey, iconShape, iconPackPackage, monochromeEnabled, override) {
                                        iconCache.buildCacheKey(
                                            componentKey = app.componentKey,
                                            iconShape = iconShape,
                                            iconPackPackage = iconPackPackage,
                                            monochromeEnabled = monochromeEnabled,
                                            monochromeFgArgb = monoFg,
                                            monochromeBgArgb = monoBg,
                                            override = override
                                        )
                                    }
                                    val initial = remember(key) { iconCache.getCachedIcon(key) }
                                    var bmp by remember(key) { mutableStateOf(initial) }
                                    if (bmp == null) {
                                        LaunchedEffect(key) {
                                            bmp = iconCache.getIcon(
                                                app = app,
                                                iconShape = iconShape,
                                                iconPackPackage = iconPackPackage,
                                                monochromeEnabled = monochromeEnabled,
                                                monochromeFgArgb = monoFg,
                                                monochromeBgArgb = monoBg,
                                                override = override,
                                                iconPx = 96
                                            )
                                        }
                                    }
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp!!,
                                            contentDescription = null,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.size(miniSize)
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.size(miniSize))
                                    }
                                } else {
                                    Spacer(modifier = Modifier.size(miniSize))
                                }
                            }
                        }
                    }
                }
            }

            if (showNotificationDots && totalNotifications > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 1.dp, y = (-1).dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }

        if (showLabel) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = folderName,
                color = labelColor,
                fontSize = labelSizeSp.sp,
                lineHeight = (labelSizeSp + 2).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall.copy(
                    shadow = if (useTextShadow) {
                        Shadow(
                            color = Color.Black.copy(alpha = 0.72f),
                            blurRadius = 6f
                        )
                    } else null
                )
            )
        }
    }
}
