package com.vanguard.launcher

import android.view.Surface
import com.vanguard.launcher.data.model.GridRect
import com.vanguard.launcher.data.model.HomeGridTransform
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeGridTransformTest {

    @Test
    fun landscapeSwapsPortraitColumnsAndRows() {
        assertEquals(5 to 10, HomeGridTransform.displayGridSize(5, 10, isLandscape = false))
        assertEquals(10 to 5, HomeGridTransform.displayGridSize(5, 10, isLandscape = true))
    }

    @Test
    fun rotation90KeepsCornersInExactPhysicalLocationAndRoundTrips() {
        // Portrait 5 cols x 10 rows -> Landscape 10 cols x 5 rows (90° CCW, top of phone on left)
        // Portrait top-left (0, 0) -> Landscape bottom-left (0, 4)
        assertEquals(
            GridRect(col = 0, row = 4, spanX = 1, spanY = 1),
            HomeGridTransform.portraitToDisplay(0, 0, 1, 1, 5, 10, isLandscape = true, Surface.ROTATION_90)
        )
        // Portrait top-right (4, 0) -> Landscape top-left (0, 0)
        assertEquals(
            GridRect(col = 0, row = 0, spanX = 1, spanY = 1),
            HomeGridTransform.portraitToDisplay(4, 0, 1, 1, 5, 10, isLandscape = true, Surface.ROTATION_90)
        )
        // Portrait bottom-right (4, 9) -> Landscape top-right (9, 0)
        assertEquals(
            GridRect(col = 9, row = 0, spanX = 1, spanY = 1),
            HomeGridTransform.portraitToDisplay(4, 9, 1, 1, 5, 10, isLandscape = true, Surface.ROTATION_90)
        )

        // Multi-span widget round-trip
        val original = GridRect(col = 1, row = 2, spanX = 3, spanY = 4)
        val disp = HomeGridTransform.portraitToDisplay(
            original.col, original.row, original.spanX, original.spanY,
            portraitCols = 5, portraitRows = 10, isLandscape = true, displayRotation = Surface.ROTATION_90
        )
        assertEquals(GridRect(col = 2, row = 1, spanX = 4, spanY = 3), disp)
        val back = HomeGridTransform.displayToPortrait(
            disp.col, disp.row, disp.spanX, disp.spanY,
            portraitCols = 5, portraitRows = 10, isLandscape = true, displayRotation = Surface.ROTATION_90
        )
        assertEquals(original, back)
    }

    @Test
    fun rotation270KeepsCornersInExactPhysicalLocationAndRoundTrips() {
        // Portrait 5 cols x 10 rows -> Landscape 10 cols x 5 rows (90° CW, top of phone on right)
        // Portrait top-left (0, 0) -> Landscape top-right (9, 0)
        assertEquals(
            GridRect(col = 9, row = 0, spanX = 1, spanY = 1),
            HomeGridTransform.portraitToDisplay(0, 0, 1, 1, 5, 10, isLandscape = true, Surface.ROTATION_270)
        )
        // Portrait bottom-left (0, 9) -> Landscape top-left (0, 0)
        assertEquals(
            GridRect(col = 0, row = 0, spanX = 1, spanY = 1),
            HomeGridTransform.portraitToDisplay(0, 9, 1, 1, 5, 10, isLandscape = true, Surface.ROTATION_270)
        )

        // Multi-span widget round-trip
        val original = GridRect(col = 1, row = 2, spanX = 2, spanY = 3)
        val disp = HomeGridTransform.portraitToDisplay(
            original.col, original.row, original.spanX, original.spanY,
            portraitCols = 5, portraitRows = 10, isLandscape = true, displayRotation = Surface.ROTATION_270
        )
        assertEquals(GridRect(col = 5, row = 1, spanX = 3, spanY = 2), disp)
        val back = HomeGridTransform.displayToPortrait(
            disp.col, disp.row, disp.spanX, disp.spanY,
            portraitCols = 5, portraitRows = 10, isLandscape = true, displayRotation = Surface.ROTATION_270
        )
        assertEquals(original, back)
    }
}
