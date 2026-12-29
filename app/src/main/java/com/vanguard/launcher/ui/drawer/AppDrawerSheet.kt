package com.vanguard.launcher.ui.drawer

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vanguard.launcher.data.model.CustomDrawerTab
import com.vanguard.launcher.data.model.CustomIconOverride
import com.vanguard.launcher.data.model.InstalledApp
import com.vanguard.launcher.data.model.LauncherSettings
import com.vanguard.launcher.data.model.SearchBarPosition
import com.vanguard.launcher.domain.apps.IconCache
import com.vanguard.launcher.ui.components.AppIconTile
import com.vanguard.launcher.ui.components.WindowBackgroundBlurEffect

private sealed interface DrawerTabItem {
    val id: String
    val label: String

    data object Personal : DrawerTabItem {
        override val id = "__personal__"
        override val label = "Personal"
    }

    data object Work : DrawerTabItem {
        override val id = "__work__"
        override val label = "Work"
    }

    data class Custom(val tab: CustomDrawerTab) : DrawerTabItem {
        override val id = tab.id
        override val label = tab.name
    }
}

@Composable
fun AppDrawerOverlay(
    settings: LauncherSettings,
    allApps: List<InstalledApp>,
    hasWorkProfile: Boolean,
    hiddenKeys: Set<String>,
    customTabs: List<CustomDrawerTab>,
    customIcons: Map<String, CustomIconOverride>,
    notificationBadges: Map<String, Int>,
    iconCache: IconCache,
    forceFocusSearch: Boolean,
    onDismiss: () -> Unit,
    onLaunchApp: (InstalledApp) -> Unit,
    onAppLongPress: (InstalledApp) -> Unit,
    onOpenSettings: () -> Unit,
    onAddCustomTab: () -> Unit
) {
    val view = LocalView.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    var query by remember { mutableStateOf("") }
    var selectedTabId by remember { mutableStateOf(DrawerTabItem.Personal.id) }

    val tabs = remember(hasWorkProfile, customTabs) {
        buildList<DrawerTabItem> {
            add(DrawerTabItem.Personal)
            if (hasWorkProfile) add(DrawerTabItem.Work)
            customTabs.forEach { add(DrawerTabItem.Custom(it)) }
        }
    }

    // Ensure selected tab remains valid if user deleted a custom tab
    LaunchedEffect(tabs) {
        if (tabs.none { it.id == selectedTabId }) {
            selectedTabId = DrawerTabItem.Personal.id
        }
    }

    // Haptic feedback on drawer open & auto keyboard when enabled or triggered by Open App Search
    LaunchedEffect(forceFocusSearch, settings.drawerAutoShowKeyboard) {
        if (settings.drawerHapticFeedback) {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
        val shouldFocus = forceFocusSearch || (settings.drawerShowSearchBar && settings.drawerAutoShowKeyboard)
        if (shouldFocus) {
            runCatching {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
        }
    }

    WindowBackgroundBlurEffect(
        enabled = true,
        blurIntensityPercent = settings.drawerBlurIntensity
    )

    val bgColor = Color(settings.drawerBackgroundColor.toInt())
    val tabBarBgColor = Color(settings.drawerTabBarBackgroundColor.toInt())
    val contentColor = if (bgColor.luminance() > 0.55f && bgColor.alpha > 0.5f) {
        Color(0xFF151820)
    } else {
        Color.White
    }
    val showSearch = settings.drawerShowSearchBar || forceFocusSearch
    val showTabBar = settings.drawerShowTabs && (hasWorkProfile || customTabs.isNotEmpty())

    val displayedApps = remember(
        allApps,
        hiddenKeys,
        query,
        selectedTabId,
        customTabs,
        settings.drawerHiddenAppsSearchable
    ) {
        val trimmed = query.trim().lowercase()
        if (trimmed.isNotEmpty()) {
            allApps.filter { app ->
                val isHidden = hiddenKeys.contains(app.componentKey)
                val allowed = !isHidden || settings.drawerHiddenAppsSearchable
                allowed && (app.label.lowercase().contains(trimmed) || app.packageName.lowercase().contains(trimmed))
            }
        } else {
            val nonHidden = allApps.filterNot { hiddenKeys.contains(it.componentKey) }
            when (selectedTabId) {
                DrawerTabItem.Personal.id -> nonHidden.filter { !it.isWorkProfile }
                DrawerTabItem.Work.id -> nonHidden.filter { it.isWorkProfile }
                else -> {
                    val tab = customTabs.firstOrNull { it.id == selectedTabId }
                    if (tab == null) nonHidden
                    else {
                        val set = tab.componentKeys.toSet()
                        nonHidden.filter { set.contains(it.componentKey) }
                    }
                }
            }
        }
    }

    val iconSizeDp = (52f * (settings.drawerIconSizePercent / 100f)).dp
    val cellHeightDp = (94f * (settings.drawerRowHeightPercent / 100f)).dp

    @Composable
    fun SearchBarBlock() {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        text = if (settings.drawerHiddenAppsSearchable) "Search apps (incl. hidden)" else "Search apps",
                        color = contentColor.copy(alpha = 0.65f)
                    )
                },
                leadingIcon = {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = contentColor.copy(alpha = 0.8f))
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = contentColor)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = contentColor,
                    unfocusedTextColor = contentColor,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = contentColor.copy(alpha = 0.28f),
                    focusedContainerColor = contentColor.copy(alpha = 0.08f),
                    unfocusedContainerColor = contentColor.copy(alpha = 0.06f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
            )
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = "Launcher settings", tint = contentColor)
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Outlined.Close, contentDescription = "Close drawer", tint = contentColor)
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = bgColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            if (showSearch && settings.drawerSearchBarPosition == SearchBarPosition.TOP) {
                SearchBarBlock()
            } else if (!showSearch) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = contentColor)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close drawer", tint = contentColor)
                    }
                }
            }

            // Tab bar (Personal / Work + Custom Tabs) with configurable Tab Bar Background Color
            if (showTabBar && query.isBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(tabBarBgColor)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(tabs, key = { it.id }) { tab ->
                            val selected = tab.id == selectedTabId
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        if (settings.drawerHapticFeedback) {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        }
                                        selectedTabId = tab.id
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.primary else contentColor.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onAddCustomTab,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Add,
                            contentDescription = "Add custom tab",
                            tint = contentColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // App Grid (3-10 cols, row height %, horizontal & top padding, icon & label sizing)
            if (displayedApps.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (query.isNotBlank()) "No apps match \"$query\"" else "No apps in this tab",
                        style = MaterialTheme.typography.bodyLarge,
                        color = contentColor.copy(alpha = 0.65f)
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(settings.drawerColumns.coerceIn(3, 10)),
                    contentPadding = PaddingValues(
                        start = settings.drawerHorizontalPaddingDp.dp,
                        end = settings.drawerHorizontalPaddingDp.dp,
                        top = settings.drawerTopPaddingDp.dp,
                        bottom = 24.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    items(displayedApps, key = { it.componentKey }) { app ->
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
                                showLabel = settings.drawerShowLabels,
                                labelSizeSp = settings.drawerLabelSizeSp,
                                labelColor = contentColor,
                                useTextShadow = false,
                                notificationCount = notificationBadges[app.packageName] ?: 0,
                                showNotificationDots = settings.showNotificationDots,
                                showNotificationCount = settings.showNotificationCount,
                                onClick = {
                                    if (settings.drawerHapticFeedback) {
                                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                    }
                                    keyboardController?.hide()
                                    onDismiss()
                                    onLaunchApp(app)
                                },
                                onLongClick = {
                                    if (settings.drawerHapticFeedback) {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    }
                                    onAppLongPress(app)
                                }
                            )
                        }
                    }
                }
            }

            if (showSearch && settings.drawerSearchBarPosition == SearchBarPosition.BOTTOM) {
                Spacer(modifier = Modifier.height(2.dp))
                SearchBarBlock()
            }
        }
    }
}
