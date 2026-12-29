package com.vanguard.launcher.ui.components

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.vanguard.launcher.data.model.InstalledApp
import com.vanguard.launcher.service.NotificationPreview

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppContextSheet(
    app: InstalledApp,
    notifications: List<NotificationPreview>,
    drawerBackgroundColor: Long,
    drawerBackgroundTransparency: Int,
    drawerBlurIntensity: Int,
    isOnHomeScreen: Boolean,
    isHomeLocked: Boolean,
    onDismiss: () -> Unit,
    onAddToHome: (() -> Unit)? = null,
    onRemoveFromHome: (() -> Unit)? = null,
    onCreateFolderWithApp: (() -> Unit)? = null,
    onEditIcon: () -> Unit,
    onToggleHide: () -> Unit,
    isHidden: Boolean,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit
) {
    // Follow the App Drawer's exact background color, transparency, and blur intensity
    val baseBgColor = Color(drawerBackgroundColor.toInt())
    val effectiveAlpha = (1f - (drawerBackgroundTransparency.coerceIn(0, 100) / 100f))
    val sheetContainerColor = baseBgColor.copy(alpha = effectiveAlpha)
    val isLightSurface = baseBgColor.luminance() > 0.55f && effectiveAlpha > 0.45f
    val contentColor = if (isLightSurface) Color(0xFF151820) else Color.White
    val secondaryContentColor = contentColor.copy(alpha = 0.72f)
    val cardColor = if (isLightSurface) {
        Color.Black.copy(alpha = 0.06f)
    } else {
        Color.White.copy(alpha = 0.08f)
    }
    val dividerColor = contentColor.copy(alpha = 0.12f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetContainerColor,
        contentColor = contentColor,
        scrimColor = Color.Black.copy(alpha = 0.32f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        // Apply drawer blur intensity to the bottom sheet's Dialog window on Android 12+
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            if (dialogWindow != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val radiusPx = if (drawerBlurIntensity > 0) {
                    (drawerBlurIntensity.coerceIn(0, 100) * 0.8f).toInt().coerceAtLeast(1)
                } else 0
                runCatching {
                    val lp = dialogWindow.attributes
                    if (radiusPx > 0) {
                        dialogWindow.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        if (lp.blurBehindRadius != radiusPx) {
                            lp.blurBehindRadius = radiusPx
                            dialogWindow.attributes = lp
                        }
                    } else {
                        dialogWindow.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        if (lp.blurBehindRadius != 0) {
                            lp.blurBehindRadius = 0
                            dialogWindow.attributes = lp
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Active notifications preview
            if (notifications.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardColor,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Outlined.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Notifications (${notifications.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        notifications.forEach { n ->
                            Column {
                                if (n.title.isNotBlank()) {
                                    Text(
                                        text = n.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = contentColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (n.text.isNotBlank()) {
                                    Text(
                                        text = n.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = secondaryContentColor,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Primary launcher actions (app shortcuts intentionally removed)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cardColor,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    if (!isOnHomeScreen && onAddToHome != null && !isHomeLocked) {
                        SheetActionRow(
                            icon = Icons.AutoMirrored.Outlined.AddToHomeScreen,
                            label = "Add to Home screen",
                            iconTint = secondaryContentColor,
                            labelColor = contentColor,
                            onClick = { onDismiss(); onAddToHome() }
                        )
                        HorizontalDivider(color = dividerColor)
                    }
                    if (isOnHomeScreen && onRemoveFromHome != null && !isHomeLocked) {
                        SheetActionRow(
                            icon = Icons.Outlined.RemoveCircleOutline,
                            label = "Remove from Home screen",
                            iconTint = secondaryContentColor,
                            labelColor = contentColor,
                            onClick = { onDismiss(); onRemoveFromHome() }
                        )
                        HorizontalDivider(color = dividerColor)
                    }
                    if (onCreateFolderWithApp != null && !isHomeLocked) {
                        SheetActionRow(
                            icon = Icons.Outlined.CreateNewFolder,
                            label = "Place in new folder",
                            iconTint = secondaryContentColor,
                            labelColor = contentColor,
                            onClick = { onDismiss(); onCreateFolderWithApp() }
                        )
                        HorizontalDivider(color = dividerColor)
                    }
                    SheetActionRow(
                        icon = Icons.Outlined.Edit,
                        label = "Customize icon",
                        iconTint = secondaryContentColor,
                        labelColor = contentColor,
                        onClick = { onDismiss(); onEditIcon() }
                    )
                    HorizontalDivider(color = dividerColor)
                    SheetActionRow(
                        icon = Icons.Outlined.VisibilityOff,
                        label = if (isHidden) "Unhide app" else "Hide from drawer",
                        iconTint = secondaryContentColor,
                        labelColor = contentColor,
                        onClick = { onDismiss(); onToggleHide() }
                    )
                    HorizontalDivider(color = dividerColor)
                    SheetActionRow(
                        icon = Icons.Outlined.Info,
                        label = "App info",
                        iconTint = secondaryContentColor,
                        labelColor = contentColor,
                        onClick = { onDismiss(); onAppInfo() }
                    )
                    HorizontalDivider(color = dividerColor)
                    SheetActionRow(
                        icon = Icons.Outlined.DeleteOutline,
                        label = "Uninstall",
                        iconTint = secondaryContentColor,
                        labelColor = contentColor,
                        onClick = { onDismiss(); onUninstall() }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    iconTint: Color,
    labelColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = labelColor
        )
    }
}
