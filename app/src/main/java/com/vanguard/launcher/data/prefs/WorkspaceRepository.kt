package com.vanguard.launcher.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vanguard.launcher.data.model.CustomDrawerTab
import com.vanguard.launcher.data.model.CustomIconOverride
import com.vanguard.launcher.data.model.GridMath
import com.vanguard.launcher.data.model.HomeItem
import com.vanguard.launcher.data.model.HomeItemType
import com.vanguard.launcher.data.model.InstalledApp
import com.vanguard.launcher.data.model.WorkspaceState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

private val Context.workspaceDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vanguard_workspace"
)

class WorkspaceRepository(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    private val keyWorkspaceJson = stringPreferencesKey("workspace_json")

    val workspace: StateFlow<WorkspaceState> = context.workspaceDataStore.data
        .catch { e ->
            if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw e
        }
        .map { prefs ->
            val raw = prefs[keyWorkspaceJson]
            if (raw.isNullOrBlank()) {
                WorkspaceState()
            } else {
                runCatching { json.decodeFromString<WorkspaceState>(raw).compacted() }
                    .getOrElse { WorkspaceState() }
            }
        }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = WorkspaceState()
        )

    private suspend fun mutate(compact: Boolean = true, transform: (WorkspaceState) -> WorkspaceState) {
        context.workspaceDataStore.edit { prefs ->
            val current = prefs[keyWorkspaceJson]?.let { raw ->
                runCatching { json.decodeFromString<WorkspaceState>(raw) }.getOrNull()
            } ?: WorkspaceState()
            val updated = transform(current).let { if (compact) it.compacted() else it }
            prefs[keyWorkspaceJson] = json.encodeToString(updated)
        }
    }

    suspend fun replaceAll(state: WorkspaceState) {
        context.workspaceDataStore.edit { prefs ->
            prefs[keyWorkspaceJson] = json.encodeToString(state.compacted())
        }
    }

    /**
     * Populates a clean Pixel-style initial home page (dockless) on very first launch.
     * Starts with only 1 occupied page (never creates an empty trailing page).
     */
    suspend fun ensureInitialized(installedApps: List<InstalledApp>, columns: Int, rows: Int) {
        if (workspace.value.initialized || installedApps.isEmpty()) return
        mutate { current ->
            if (current.initialized) return@mutate current
            val preferredPackages = listOf(
                "com.google.android.dialer",
                "com.android.dialer",
                "com.google.android.apps.messaging",
                "com.android.chrome",
                "com.google.android.GoogleCamera",
                "com.android.camera2",
                "com.google.android.gm",
                "com.google.android.apps.maps",
                "com.google.android.apps.photos",
                "com.android.settings"
            )
            val chosen = mutableListOf<InstalledApp>()
            for (pkg in preferredPackages) {
                val match = installedApps.firstOrNull { it.packageName == pkg && !it.isWorkProfile }
                if (match != null && chosen.none { it.componentKey == match.componentKey }) {
                    chosen += match
                }
            }
            for (app in installedApps) {
                if (chosen.size >= (columns * 2).coerceAtMost(8)) break
                if (!app.isWorkProfile && chosen.none { it.componentKey == app.componentKey }) {
                    chosen += app
                }
            }

            // Place cleanly near the bottom rows (leaving top open for At a Glance & wallpaper)
            val startRow = (rows - 2).coerceAtLeast(1)
            val items = mutableListOf<HomeItem>()
            var r = startRow
            var c = 0
            for (app in chosen) {
                if (r >= rows) break
                items += HomeItem(
                    type = HomeItemType.APP,
                    page = 0,
                    col = c,
                    row = r,
                    spanX = 1,
                    spanY = 1,
                    componentKey = app.componentKey,
                    packageName = app.packageName,
                    activityName = app.activityName
                )
                c++
                if (c >= columns) {
                    c = 0
                    r++
                }
            }
            current.copy(
                pageCount = 1,
                homeItems = items,
                initialized = true
            )
        }
    }

    suspend fun addAppToHome(
        app: InstalledApp,
        page: Int,
        columns: Int,
        rows: Int,
        allowOverlap: Boolean,
        preferredCol: Int? = null,
        preferredRow: Int? = null
    ): Boolean {
        var placed = false
        mutate { state ->
            var targetPage = page.coerceAtLeast(0)
            var cell = if (preferredCol != null && preferredRow != null) {
                val probe = HomeItem(
                    id = "__probe__",
                    type = HomeItemType.APP,
                    page = targetPage,
                    col = preferredCol,
                    row = preferredRow
                )
                if (GridMath.canPlace(probe, state.homeItems, columns, rows, allowOverlap)) {
                    preferredCol to preferredRow
                } else {
                    GridMath.findFirstFreeCell(targetPage, 1, 1, state.homeItems, columns, rows)
                }
            } else {
                GridMath.findFirstFreeCell(targetPage, 1, 1, state.homeItems, columns, rows)
            }

            // If current page is full, automatically place on a new page!
            if (cell == null) {
                targetPage = (state.homeItems.maxOfOrNull { it.page } ?: -1) + 1
                cell = 0 to 0
            }

            placed = true
            val newItem = HomeItem(
                type = HomeItemType.APP,
                page = targetPage,
                col = cell.first,
                row = cell.second,
                spanX = 1,
                spanY = 1,
                componentKey = app.componentKey,
                packageName = app.packageName,
                activityName = app.activityName
            )
            state.copy(homeItems = state.homeItems + newItem)
        }
        return placed
    }

    suspend fun addWidgetToHome(
        appWidgetId: Int,
        providerFlat: String,
        page: Int,
        spanX: Int,
        spanY: Int,
        columns: Int,
        rows: Int,
        allowOverlap: Boolean
    ): HomeItem? {
        var created: HomeItem? = null
        mutate { state ->
            var targetPage = page.coerceAtLeast(0)
            val clampedX = spanX.coerceIn(1, columns)
            val clampedY = spanY.coerceIn(1, rows)
            var cell = GridMath.findFirstFreeCell(targetPage, clampedX, clampedY, state.homeItems, columns, rows)
            if (cell == null) {
                if (allowOverlap) {
                    cell = 0 to 0
                } else {
                    // Current page doesn't have room -> cleanly place widget on a fresh page!
                    targetPage = (state.homeItems.maxOfOrNull { it.page } ?: -1) + 1
                    cell = 0 to 0
                }
            }
            val item = HomeItem(
                type = HomeItemType.WIDGET,
                page = targetPage,
                col = cell.first,
                row = cell.second,
                spanX = clampedX,
                spanY = clampedY,
                appWidgetId = appWidgetId,
                widgetProvider = providerFlat
            )
            created = item
            state.copy(homeItems = state.homeItems + item)
        }
        return created
    }

    suspend fun updateHomeItem(updated: HomeItem, columns: Int, rows: Int, allowOverlap: Boolean): Boolean {
        var success = false
        mutate { state ->
            val others = state.homeItems.filterNot { it.id == updated.id }
            if (GridMath.canPlace(updated, others, columns, rows, allowOverlap)) {
                success = true
                state.copy(homeItems = others + updated)
            } else {
                state
            }
        }
        return success
    }

    suspend fun removeHomeItem(itemId: String) {
        mutate { state ->
            state.copy(homeItems = state.homeItems.filterNot { it.id == itemId })
        }
    }

    suspend fun createFolderFromApps(
        firstItemId: String,
        secondAppComponentKey: String,
        folderName: String = "Folder"
    ) {
        mutate { state ->
            val first = state.homeItems.firstOrNull { it.id == firstItemId } ?: return@mutate state
            val existingKeys = when (first.type) {
                HomeItemType.APP -> listOfNotNull(first.componentKey)
                HomeItemType.FOLDER -> first.folderComponentKeys
                HomeItemType.WIDGET -> return@mutate state
            }
            val merged = (existingKeys + secondAppComponentKey).distinct()
            val folder = first.copy(
                type = HomeItemType.FOLDER,
                componentKey = null,
                packageName = null,
                activityName = null,
                folderName = first.folderName ?: folderName,
                folderComponentKeys = merged
            )
            state.copy(homeItems = state.homeItems.map { if (it.id == firstItemId) folder else it })
        }
    }

    suspend fun createEmptyOrPopulatedFolder(
        page: Int,
        folderName: String,
        componentKeys: List<String>,
        columns: Int,
        rows: Int,
        allowOverlap: Boolean
    ): Boolean {
        var created = false
        mutate { state ->
            val targetPage = page.coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
            val cell = GridMath.findFirstFreeCell(targetPage, 1, 1, state.homeItems, columns, rows)
                ?: if (allowOverlap) 0 to 0 else null
            if (cell != null) {
                created = true
                val folder = HomeItem(
                    type = HomeItemType.FOLDER,
                    page = targetPage,
                    col = cell.first,
                    row = cell.second,
                    spanX = 1,
                    spanY = 1,
                    folderName = folderName.ifBlank { "Folder" },
                    folderComponentKeys = componentKeys.distinct()
                )
                state.copy(homeItems = state.homeItems + folder)
            } else {
                state
            }
        }
        return created
    }

    suspend fun renameFolder(folderId: String, newName: String) {
        mutate { state ->
            state.copy(
                homeItems = state.homeItems.map {
                    if (it.id == folderId && it.type == HomeItemType.FOLDER) {
                        it.copy(folderName = newName.trim().ifBlank { "Folder" })
                    } else it
                }
            )
        }
    }

    suspend fun updateFolderApps(folderId: String, componentKeys: List<String>) {
        mutate { state ->
            val clean = componentKeys.distinct()
            val updatedItems = state.homeItems.mapNotNull { item ->
                if (item.id == folderId && item.type == HomeItemType.FOLDER) {
                    if (clean.isEmpty()) null else item.copy(folderComponentKeys = clean)
                } else item
            }
            state.copy(homeItems = updatedItems)
        }
    }

    suspend fun addPage() {
        mutate { state ->
            state.copy(pageCount = (state.pageCount + 1).coerceAtMost(9))
        }
    }

    suspend fun removeLastEmptyPage() {
        mutate { state ->
            if (state.pageCount <= 1) return@mutate state
            val lastPage = state.pageCount - 1
            if (state.homeItems.none { it.page == lastPage }) {
                state.copy(pageCount = lastPage)
            } else {
                state
            }
        }
    }

    suspend fun setAppHidden(componentKey: String, hidden: Boolean) {
        mutate { state ->
            val next = if (hidden) state.hiddenComponentKeys + componentKey else state.hiddenComponentKeys - componentKey
            state.copy(hiddenComponentKeys = next)
        }
    }

    suspend fun addOrUpdateCustomTab(tab: CustomDrawerTab) {
        mutate { state ->
            val existingIndex = state.customDrawerTabs.indexOfFirst { it.id == tab.id }
            val updated = if (existingIndex >= 0) {
                state.customDrawerTabs.toMutableList().apply { set(existingIndex, tab) }
            } else {
                state.customDrawerTabs + tab
            }
            state.copy(customDrawerTabs = updated)
        }
    }

    suspend fun deleteCustomTab(tabId: String) {
        mutate { state ->
            state.copy(customDrawerTabs = state.customDrawerTabs.filterNot { it.id == tabId })
        }
    }

    suspend fun setCustomIcon(override: CustomIconOverride) {
        mutate { state ->
            state.copy(customIcons = state.customIcons + (override.componentKey to override))
        }
    }

    suspend fun removeCustomIcon(componentKey: String) {
        mutate { state ->
            val removed = state.customIcons[componentKey]
            removed?.customImageFileName?.let { fileName ->
                runCatching { File(File(context.filesDir, "custom_icons"), fileName).delete() }
            }
            state.copy(customIcons = state.customIcons - componentKey)
        }
    }

    /**
     * Implements the "Reset custom icons" button: deletes all custom icon files and overrides.
     */
    suspend fun resetAllCustomIcons() {
        runCatching {
            val dir = File(context.filesDir, "custom_icons")
            if (dir.exists()) dir.deleteRecursively()
        }
        mutate { state ->
            state.copy(customIcons = emptyMap())
        }
    }

    suspend fun pruneUninstalledPackage(packageName: String) {
        mutate { state ->
            val updatedItems = state.homeItems.mapNotNull { item ->
                when (item.type) {
                    HomeItemType.APP -> if (item.packageName == packageName) null else item
                    HomeItemType.FOLDER -> {
                        val remaining = item.folderComponentKeys.filterNot { it.startsWith("$packageName/") }
                        if (remaining.isEmpty()) null else item.copy(folderComponentKeys = remaining)
                    }
                    HomeItemType.WIDGET -> item
                }
            }
            val updatedHidden = state.hiddenComponentKeys.filterNot { it.startsWith("$packageName/") }.toSet()
            val updatedTabs = state.customDrawerTabs.map { tab ->
                tab.copy(componentKeys = tab.componentKeys.filterNot { it.startsWith("$packageName/") })
            }
            state.copy(
                homeItems = updatedItems,
                hiddenComponentKeys = updatedHidden,
                customDrawerTabs = updatedTabs
            )
        }
    }
}
