package com.vanguard.launcher.data.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import java.util.UUID

@Immutable
data class InstalledApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val userSerialNumber: Long = 0L,
    val isWorkProfile: Boolean = false
) {
    val componentKey: String get() = "$packageName/$activityName#$userSerialNumber"
    val flatComponent: String get() = "$packageName/$activityName"
}

@Serializable
enum class HomeItemType {
    APP,
    FOLDER,
    WIDGET
}

@Immutable
@Serializable
data class HomeItem(
    val id: String = UUID.randomUUID().toString(),
    val type: HomeItemType,
    val page: Int = 0,
    val col: Int = 0,
    val row: Int = 0,
    val spanX: Int = 1,
    val spanY: Int = 1,
    // For APP items
    val componentKey: String? = null,
    val packageName: String? = null,
    val activityName: String? = null,
    val customLabel: String? = null,
    // For FOLDER items
    val folderName: String? = null,
    val folderComponentKeys: List<String> = emptyList(),
    // For WIDGET items
    val appWidgetId: Int = -1,
    val widgetProvider: String? = null,
    val allowWidgetRotation: Boolean = false,
    val landscapeCol: Int? = null,
    val landscapeRow: Int? = null,
    val landscapeSpanX: Int? = null,
    val landscapeSpanY: Int? = null
)

@Immutable
@Serializable
data class CustomDrawerTab(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val componentKeys: List<String> = emptyList()
)

@Immutable
@Serializable
data class CustomIconOverride(
    val componentKey: String,
    val iconPackPackage: String? = null,
    val drawableName: String? = null,
    val customImageFileName: String? = null
)

@Immutable
@Serializable
data class WorkspaceState(
    val pageCount: Int = 1,
    val homeItems: List<HomeItem> = emptyList(),
    val hiddenComponentKeys: Set<String> = emptySet(),
    val customDrawerTabs: List<CustomDrawerTab> = emptyList(),
    val customIcons: Map<String, CustomIconOverride> = emptyMap(),
    val initialized: Boolean = false
) {
    /**
     * Re-indexes occupied pages contiguously (0, 1, ...) and drops any page that has no apps,
     * folders, or widgets. Always preserves at least page 0 so the home screen remains valid.
     */
    fun compacted(): WorkspaceState {
        if (homeItems.isEmpty()) {
            return copy(pageCount = 1)
        }
        val occupiedPages = homeItems.map { it.page.coerceAtLeast(0) }.distinct().sorted()
        val pageRemap = occupiedPages.withIndex().associate { (newIdx, oldPage) -> oldPage to newIdx }
        val remappedItems = homeItems.map { item ->
            val mapped = pageRemap[item.page.coerceAtLeast(0)] ?: 0
            if (mapped == item.page) item else item.copy(page = mapped)
        }
        return copy(
            pageCount = occupiedPages.size.coerceAtLeast(1),
            homeItems = remappedItems
        )
    }
}

@Immutable
data class FeedArticle(
    val id: String,
    val title: String,
    val summary: String,
    val link: String,
    val source: String,
    val publishedAt: String
)

/**
 * Pure grid placement, collision detection, and resize validation helpers.
 * Designed for direct JVM unit testing as well as UI drag/drop and widget resize.
 */
object GridMath {
    fun overlaps(a: HomeItem, b: HomeItem): Boolean {
        if (a.id == b.id || a.page != b.page) return false
        val aRight = a.col + a.spanX
        val aBottom = a.row + a.spanY
        val bRight = b.col + b.spanX
        val bBottom = b.row + b.spanY
        return a.col < bRight && aRight > b.col && a.row < bBottom && aBottom > b.row
    }

    fun canPlace(
        candidate: HomeItem,
        existing: List<HomeItem>,
        columns: Int,
        rows: Int,
        allowOverlap: Boolean
    ): Boolean {
        if (candidate.col < 0 || candidate.row < 0) return false
        if (candidate.spanX < 1 || candidate.spanY < 1) return false
        if (candidate.col + candidate.spanX > columns) return false
        if (candidate.row + candidate.spanY > rows) return false
        if (allowOverlap) return true
        return existing.none { overlaps(candidate, it) }
    }

    fun findFirstFreeCell(
        page: Int,
        spanX: Int,
        spanY: Int,
        existing: List<HomeItem>,
        columns: Int,
        rows: Int,
        startRow: Int = 0
    ): Pair<Int, Int>? {
        val clampedSpanX = spanX.coerceIn(1, columns)
        val clampedSpanY = spanY.coerceIn(1, rows)
        for (r in startRow.coerceAtLeast(0)..(rows - clampedSpanY)) {
            for (c in 0..(columns - clampedSpanX)) {
                val probe = HomeItem(
                    id = "__probe__",
                    type = HomeItemType.APP,
                    page = page,
                    col = c,
                    row = r,
                    spanX = clampedSpanX,
                    spanY = clampedSpanY
                )
                if (existing.none { overlaps(probe, it) }) {
                    return c to r
                }
            }
        }
        return null
    }

    fun clampWidgetResize(
        item: HomeItem,
        newSpanX: Int,
        newSpanY: Int,
        columns: Int,
        rows: Int,
        minSpanX: Int,
        minSpanY: Int,
        maxSpanX: Int,
        maxSpanY: Int,
        removeSizeLimit: Boolean
    ): HomeItem {
        val effMinX = if (removeSizeLimit) 1 else minSpanX.coerceIn(1, columns)
        val effMinY = if (removeSizeLimit) 1 else minSpanY.coerceIn(1, rows)
        val effMaxX = if (removeSizeLimit) columns else maxSpanX.coerceIn(effMinX, columns)
        val effMaxY = if (removeSizeLimit) rows else maxSpanY.coerceIn(effMinY, rows)

        val targetSpanX = newSpanX.coerceIn(effMinX, effMaxX)
        val targetSpanY = newSpanY.coerceIn(effMinY, effMaxY)
        val targetCol = item.col.coerceIn(0, (columns - targetSpanX).coerceAtLeast(0))
        val targetRow = item.row.coerceIn(0, (rows - targetSpanY).coerceAtLeast(0))
        return item.copy(col = targetCol, row = targetRow, spanX = targetSpanX, spanY = targetSpanY)
    }
}
