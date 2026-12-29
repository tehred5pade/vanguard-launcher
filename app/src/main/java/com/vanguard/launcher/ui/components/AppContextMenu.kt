package com.vanguard.launcher.ui.components

import android.content.pm.ShortcutInfo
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
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vanguard.launcher.data.model.InstalledApp
import com.vanguard.launcher.service.NotificationPreview

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppContextSheet(
    app: InstalledApp,
    shortcuts: List<ShortcutInfo>,
    notifications: List<NotificationPreview>,
    isOnHomeScreen: Boolean,
    isHomeLocked: Boolean,
    onDismiss: () -> Unit,
    onShortcutClick: (ShortcutInfo) -> Unit,
    onAddToHome: (() -> Unit)? = null,
    onRemoveFromHome: (() -> Unit)? = null,
    onCreateFolderWithApp: (() -> Unit)? = null,
    onEditIcon: () -> Unit,
    onToggleHide: () -> Unit,
    isHidden: Boolean,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
            Text(
                text = app.label,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Active notifications preview
            if (notifications.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (n.text.isNotBlank()) {
                                    Text(
                                        text = n.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Dynamic / Manifest App Shortcuts
            if (shortcuts.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        shortcuts.forEachIndexed { idx, shortcut ->
                            SheetActionRow(
                                icon = Icons.AutoMirrored.Outlined.OpenInNew,
                                label = (shortcut.shortLabel ?: shortcut.longLabel ?: "Shortcut").toString(),
                                onClick = {
                                    onDismiss()
                                    onShortcutClick(shortcut)
                                }
                            )
                            if (idx < shortcuts.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
            }

            // Primary launcher actions
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    if (!isOnHomeScreen && onAddToHome != null && !isHomeLocked) {
                        SheetActionRow(
                            icon = Icons.AutoMirrored.Outlined.AddToHomeScreen,
                            label = "Add to Home screen",
                            onClick = { onDismiss(); onAddToHome() }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                    if (isOnHomeScreen && onRemoveFromHome != null && !isHomeLocked) {
                        SheetActionRow(
                            icon = Icons.Outlined.RemoveCircleOutline,
                            label = "Remove from Home screen",
                            onClick = { onDismiss(); onRemoveFromHome() }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                    if (onCreateFolderWithApp != null && !isHomeLocked) {
                        SheetActionRow(
                            icon = Icons.Outlined.CreateNewFolder,
                            label = "Place in new folder",
                            onClick = { onDismiss(); onCreateFolderWithApp() }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                    SheetActionRow(
                        icon = Icons.Outlined.Edit,
                        label = "Customize icon",
                        onClick = { onDismiss(); onEditIcon() }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    SheetActionRow(
                        icon = Icons.Outlined.VisibilityOff,
                        label = if (isHidden) "Unhide app" else "Hide from drawer",
                        onClick = { onDismiss(); onToggleHide() }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    SheetActionRow(
                        icon = Icons.Outlined.Info,
                        label = "App info",
                        onClick = { onDismiss(); onAppInfo() }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    SheetActionRow(
                        icon = Icons.Outlined.DeleteOutline,
                        label = "Uninstall",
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
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
