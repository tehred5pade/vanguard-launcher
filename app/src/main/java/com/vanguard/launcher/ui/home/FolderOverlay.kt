package com.vanguard.launcher.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vanguard.launcher.data.model.CustomIconOverride
import com.vanguard.launcher.data.model.HomeItem
import com.vanguard.launcher.data.model.InstalledApp
import com.vanguard.launcher.data.model.LauncherSettings
import com.vanguard.launcher.domain.apps.IconCache
import com.vanguard.launcher.ui.components.AppIconTile
import com.vanguard.launcher.ui.components.WindowBackgroundBlurEffect

@Composable
fun FolderOverlay(
    folder: HomeItem,
    allApps: List<InstalledApp>,
    settings: LauncherSettings,
    iconCache: IconCache,
    customIcons: Map<String, CustomIconOverride>,
    notificationBadges: Map<String, Int>,
    onDismiss: () -> Unit,
    onLaunchApp: (InstalledApp) -> Unit,
    onAppLongPress: (InstalledApp) -> Unit,
    onRenameFolder: (String) -> Unit,
    onUpdateFolderApps: (List<String>) -> Unit
) {
    val folderApps = remember(folder.folderComponentKeys, allApps) {
        val byKey = allApps.associateBy { it.componentKey }
        folder.folderComponentKeys.mapNotNull { byKey[it] }
    }
    var editingName by remember(folder.id) { mutableStateOf(false) }
    var nameDraft by remember(folder.id, folder.folderName) { mutableStateOf(folder.folderName ?: "Folder") }
    var showAppPicker by remember(folder.id) { mutableStateOf(false) }

    val baseColor = Color(settings.folderBackgroundColor.toInt())
    val effectiveAlpha = (1f - (settings.folderBackgroundTransparency.coerceIn(0, 100) / 100f))
    val bgColor = baseColor.copy(alpha = effectiveAlpha)
    val contentColor = if (baseColor.luminance() > 0.55f && effectiveAlpha > 0.45f) {
        Color(0xFF16181F)
    } else {
        Color.White
    }
    val iconSizeDp = (52f * (settings.folderIconSizePercent / 100f)).dp
    val cellHeightDp = (92f * (settings.folderRowHeightPercent / 100f)).dp

    WindowBackgroundBlurEffect(
        enabled = true,
        blurIntensityPercent = settings.folderBlurIntensity
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = (0.25f + settings.folderBlurIntensity * 0.003f).coerceAtMost(0.6f)))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .heightIn(min = 200.dp, max = 560.dp)
                .clip(RoundedCornerShape(settings.folderCornerRadiusDp.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            color = bgColor,
            shape = RoundedCornerShape(settings.folderCornerRadiusDp.dp),
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = settings.folderHorizontalPaddingDp.dp,
                        end = settings.folderHorizontalPaddingDp.dp,
                        top = settings.folderTopPaddingDp.dp,
                        bottom = 16.dp
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (editingName && !settings.lockHomeScreen) {
                        OutlinedTextField(
                            value = nameDraft,
                            onValueChange = { nameDraft = it },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            trailingIcon = {
                                IconButton(onClick = {
                                    onRenameFolder(nameDraft)
                                    editingName = false
                                }) {
                                    Icon(Icons.Outlined.Check, contentDescription = "Save name")
                                }
                            }
                        )
                    } else {
                        Text(
                            text = folder.folderName ?: "Folder",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = contentColor,
                            modifier = Modifier
                                .weight(1f)
                                .clickable(enabled = !settings.lockHomeScreen) { editingName = true }
                        )
                        if (!settings.lockHomeScreen) {
                            IconButton(onClick = { editingName = true }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Rename folder", tint = contentColor)
                            }
                            IconButton(onClick = { showAppPicker = true }) {
                                Icon(Icons.Outlined.Add, contentDescription = "Edit folder apps", tint = contentColor)
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Outlined.Close, contentDescription = "Close folder", tint = contentColor)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(settings.folderColumns),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(folderApps, key = { it.componentKey }) { app ->
                        Box(
                            modifier = Modifier.height(cellHeightDp),
                            contentAlignment = Alignment.Center
                        ) {
                            AppIconTile(
                                app = app,
                                iconCache = iconCache,
                                iconShape = settings.iconShape,
                                iconPackPackage = settings.iconPackPackage,
                                monochromeEnabled = settings.useMonochromeThemedIcons,
                                customIconOverride = customIcons[app.componentKey],
                                iconSizeDp = iconSizeDp,
                                showLabel = settings.folderShowLabels,
                                labelSizeSp = settings.folderLabelSizeSp,
                                labelColor = contentColor,
                                useTextShadow = false,
                                notificationCount = notificationBadges[app.packageName] ?: 0,
                                showNotificationDots = settings.showNotificationDots,
                                showNotificationCount = settings.showNotificationCount,
                                onClick = {
                                    onDismiss()
                                    onLaunchApp(app)
                                },
                                onLongClick = { onAppLongPress(app) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAppPicker) {
        var selected by remember(folder.folderComponentKeys) {
            mutableStateOf(folder.folderComponentKeys.toSet())
        }
        AlertDialog(
            onDismissRequest = { showAppPicker = false },
            title = { Text("Apps in ${folder.folderName ?: "Folder"}") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                    items(allApps, key = { it.componentKey }) { app ->
                        val checked = selected.contains(app.componentKey)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (checked) selected - app.componentKey else selected + app.componentKey
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selected = if (it) selected + app.componentKey else selected - app.componentKey
                                }
                            )
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateFolderApps(selected.toList())
                    showAppPicker = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAppPicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
