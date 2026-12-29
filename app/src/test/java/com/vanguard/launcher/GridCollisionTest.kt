package com.vanguard.launcher

import com.vanguard.launcher.data.model.GridMath
import com.vanguard.launcher.data.model.HomeItem
import com.vanguard.launcher.data.model.HomeItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GridCollisionTest {

    @Test
    fun nonOverlappingVsOverlappingWidgetPlacement() {
        val existing = listOf(
            HomeItem(id = "w1", type = HomeItemType.WIDGET, page = 0, col = 0, row = 0, spanX = 3, spanY = 2)
        )
        val overlappingCandidate = HomeItem(
            id = "w2", type = HomeItemType.WIDGET, page = 0, col = 2, row = 1, spanX = 2, spanY = 2
        )

        assertFalse(GridMath.canPlace(overlappingCandidate, existing, columns = 5, rows = 6, allowOverlap = false))
        assertTrue(GridMath.canPlace(overlappingCandidate, existing, columns = 5, rows = 6, allowOverlap = true))
    }

    @Test
    fun removeWidgetSizeLimitAllows1x1AndFullGrid() {
        val widget = HomeItem(id = "w1", type = HomeItemType.WIDGET, page = 0, col = 2, row = 2, spanX = 2, spanY = 2)

        val limited = GridMath.clampWidgetResize(
            item = widget,
            newSpanX = 1,
            newSpanY = 1,
            columns = 6,
            rows = 6,
            minSpanX = 2,
            minSpanY = 2,
            maxSpanX = 4,
            maxSpanY = 4,
            removeSizeLimit = false
        )
        assertEquals(2, limited.spanX)
        assertEquals(2, limited.spanY)

        val unlimited = GridMath.clampWidgetResize(
            item = widget,
            newSpanX = 1,
            newSpanY = 1,
            columns = 6,
            rows = 6,
            minSpanX = 2,
            minSpanY = 2,
            maxSpanX = 4,
            maxSpanY = 4,
            removeSizeLimit = true
        )
        assertEquals(1, unlimited.spanX)
        assertEquals(1, unlimited.spanY)
    }

    @Test
    fun findFirstFreeCellSkipsOccupiedCells() {
        val occupied = listOf(
            HomeItem(id = "a1", type = HomeItemType.APP, page = 0, col = 0, row = 0),
            HomeItem(id = "a2", type = HomeItemType.APP, page = 0, col = 1, row = 0)
        )
        val cell = GridMath.findFirstFreeCell(page = 0, spanX = 1, spanY = 1, existing = occupied, columns = 3, rows = 3)
        assertEquals(2 to 0, cell)
    }

    @Test
    fun emptyPagesAreNotCountedWhenCompacted() {
        val sparse = com.vanguard.launcher.data.model.WorkspaceState(
            pageCount = 5,
            homeItems = listOf(
                HomeItem(id = "a1", type = HomeItemType.APP, page = 0, col = 0, row = 0),
                HomeItem(id = "w1", type = HomeItemType.WIDGET, page = 3, col = 0, row = 0, spanX = 2, spanY = 2)
            )
        ).compacted()

        assertEquals(2, sparse.pageCount)
        assertEquals(0, sparse.homeItems.first { it.id == "a1" }.page)
        assertEquals(1, sparse.homeItems.first { it.id == "w1" }.page)

        val completelyEmpty = com.vanguard.launcher.data.model.WorkspaceState(
            pageCount = 4,
            homeItems = emptyList()
        ).compacted()
        assertEquals(1, completelyEmpty.pageCount)
    }
}
