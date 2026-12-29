package com.vanguard.launcher.data.model

import android.view.Surface

data class GridRect(
    val col: Int,
    val row: Int,
    val spanX: Int,
    val spanY: Int
)

/**
 * Pure, lossless coordinate mapping between canonical portrait home-grid coordinates
 * and landscape display coordinates (where columns and rows swap and items rotate 90°
 * so every icon and widget stays in its physical spot on the screen).
 */
object HomeGridTransform {

    fun displayGridSize(
        portraitCols: Int,
        portraitRows: Int,
        isLandscape: Boolean
    ): Pair<Int, Int> {
        val pCols = portraitCols.coerceIn(LauncherSettings.MIN_GRID, LauncherSettings.MAX_GRID)
        val pRows = portraitRows.coerceIn(LauncherSettings.MIN_GRID, LauncherSettings.MAX_GRID)
        return if (isLandscape) pRows to pCols else pCols to pRows
    }

    /**
     * Maps canonical portrait coordinates into active display coordinates:
     * - Portrait: identity (clamped to bounds)
     * - Landscape ROTATION_90 (phone rotated 90° CCW, top of phone on left):
     *     lCol = pRow, lRow = pCols - pCol - pSpanX, lSpanX = pSpanY, lSpanY = pSpanX
     * - Landscape ROTATION_270 (phone rotated 90° CW, top of phone on right):
     *     lCol = pRows - pRow - pSpanY, lRow = pCol, lSpanX = pSpanY, lSpanY = pSpanX
     */
    fun portraitToDisplay(
        col: Int,
        row: Int,
        spanX: Int,
        spanY: Int,
        portraitCols: Int,
        portraitRows: Int,
        isLandscape: Boolean,
        displayRotation: Int
    ): GridRect {
        val pCols = portraitCols.coerceIn(LauncherSettings.MIN_GRID, LauncherSettings.MAX_GRID)
        val pRows = portraitRows.coerceIn(LauncherSettings.MIN_GRID, LauncherSettings.MAX_GRID)
        val c = col.coerceIn(0, pCols - 1)
        val r = row.coerceIn(0, pRows - 1)
        val sx = spanX.coerceIn(1, pCols - c)
        val sy = spanY.coerceIn(1, pRows - r)

        if (!isLandscape) {
            return GridRect(col = c, row = r, spanX = sx, spanY = sy)
        }

        val lCols = pRows
        val lRows = pCols
        val lSpanX = sy.coerceIn(1, lCols)
        val lSpanY = sx.coerceIn(1, lRows)

        return if (displayRotation == Surface.ROTATION_270) {
            GridRect(
                col = (pRows - r - sy).coerceIn(0, lCols - lSpanX),
                row = c.coerceIn(0, lRows - lSpanY),
                spanX = lSpanX,
                spanY = lSpanY
            )
        } else {
            GridRect(
                col = r.coerceIn(0, lCols - lSpanX),
                row = (pCols - c - sx).coerceIn(0, lRows - lSpanY),
                spanX = lSpanX,
                spanY = lSpanY
            )
        }
    }

    /**
     * Exact inverse of [portraitToDisplay]: converts display grid coordinates back into
     * canonical portrait coordinates so drag-and-drop and widget moves/resizes in landscape
     * persist cleanly to portrait storage.
     */
    fun displayToPortrait(
        displayCol: Int,
        displayRow: Int,
        displaySpanX: Int,
        displaySpanY: Int,
        portraitCols: Int,
        portraitRows: Int,
        isLandscape: Boolean,
        displayRotation: Int
    ): GridRect {
        val pCols = portraitCols.coerceIn(LauncherSettings.MIN_GRID, LauncherSettings.MAX_GRID)
        val pRows = portraitRows.coerceIn(LauncherSettings.MIN_GRID, LauncherSettings.MAX_GRID)

        if (!isLandscape) {
            val c = displayCol.coerceIn(0, pCols - 1)
            val r = displayRow.coerceIn(0, pRows - 1)
            return GridRect(
                col = c,
                row = r,
                spanX = displaySpanX.coerceIn(1, pCols - c),
                spanY = displaySpanY.coerceIn(1, pRows - r)
            )
        }

        val lCols = pRows
        val lRows = pCols
        val lc = displayCol.coerceIn(0, lCols - 1)
        val lr = displayRow.coerceIn(0, lRows - 1)
        val lsx = displaySpanX.coerceIn(1, lCols - lc)
        val lsy = displaySpanY.coerceIn(1, lRows - lr)

        val pSpanX = lsy.coerceIn(1, pCols)
        val pSpanY = lsx.coerceIn(1, pRows)

        return if (displayRotation == Surface.ROTATION_270) {
            GridRect(
                col = lr.coerceIn(0, pCols - pSpanX),
                row = (pRows - lc - lsx).coerceIn(0, pRows - pSpanY),
                spanX = pSpanX,
                spanY = pSpanY
            )
        } else {
            GridRect(
                col = (pCols - lr - lsy).coerceIn(0, pCols - pSpanX),
                row = lc.coerceIn(0, pRows - pSpanY),
                spanX = pSpanX,
                spanY = pSpanY
            )
        }
    }

    /**
     * Resolves a widget's active display rectangle:
     * - Portrait: canonical portrait (col, row, spanX, spanY)
     * - Landscape + unlocked (allowWidgetRotation = true): full 90° rotation with swapped spans
     * - Landscape + locked (allowWidgetRotation = false): keeps upright spanX x spanY shape
     *   (or user's saved landscape placement if moved/resized while locked in landscape)
     */
    fun widgetToDisplay(
        item: HomeItem,
        portraitCols: Int,
        portraitRows: Int,
        isLandscape: Boolean,
        displayRotation: Int
    ): GridRect {
        if (!isLandscape) {
            return portraitToDisplay(
                col = item.col,
                row = item.row,
                spanX = item.spanX,
                spanY = item.spanY,
                portraitCols = portraitCols,
                portraitRows = portraitRows,
                isLandscape = false,
                displayRotation = displayRotation
            )
        }

        if (item.allowWidgetRotation) {
            return portraitToDisplay(
                col = item.col,
                row = item.row,
                spanX = item.spanX,
                spanY = item.spanY,
                portraitCols = portraitCols,
                portraitRows = portraitRows,
                isLandscape = true,
                displayRotation = displayRotation
            )
        }

        val (lCols, lRows) = displayGridSize(portraitCols, portraitRows, isLandscape = true)
        val savedCol = item.landscapeCol
        val savedRow = item.landscapeRow
        val savedSpanX = item.landscapeSpanX
        val savedSpanY = item.landscapeSpanY
        if (savedCol != null && savedRow != null && savedSpanX != null && savedSpanY != null) {
            val sx = savedSpanX.coerceIn(1, lCols)
            val sy = savedSpanY.coerceIn(1, lRows)
            return GridRect(
                col = savedCol.coerceIn(0, (lCols - sx).coerceAtLeast(0)),
                row = savedRow.coerceIn(0, (lRows - sy).coerceAtLeast(0)),
                spanX = sx,
                spanY = sy
            )
        }

        // Rotation locked: keep upright portrait width x height shape anchored near rotated center
        val rotatedRef = portraitToDisplay(
            col = item.col,
            row = item.row,
            spanX = item.spanX,
            spanY = item.spanY,
            portraitCols = portraitCols,
            portraitRows = portraitRows,
            isLandscape = true,
            displayRotation = displayRotation
        )
        val keepSpanX = item.spanX.coerceIn(1, lCols)
        val keepSpanY = item.spanY.coerceIn(1, lRows)
        val centerCol = rotatedRef.col + rotatedRef.spanX / 2
        val centerRow = rotatedRef.row + rotatedRef.spanY / 2
        val anchoredCol = (centerCol - keepSpanX / 2).coerceIn(0, (lCols - keepSpanX).coerceAtLeast(0))
        val anchoredRow = (centerRow - keepSpanY / 2).coerceIn(0, (lRows - keepSpanY).coerceAtLeast(0))
        return GridRect(
            col = anchoredCol,
            row = anchoredRow,
            spanX = keepSpanX,
            spanY = keepSpanY
        )
    }

    /**
     * Applies a widget move/resize performed in active display coordinates back to the stored HomeItem.
     */
    fun applyWidgetDisplayEdit(
        original: HomeItem,
        updatedDisplay: GridRect,
        portraitCols: Int,
        portraitRows: Int,
        isLandscape: Boolean,
        displayRotation: Int
    ): HomeItem {
        if (!isLandscape) {
            val pCols = portraitCols.coerceIn(LauncherSettings.MIN_GRID, LauncherSettings.MAX_GRID)
            val pRows = portraitRows.coerceIn(LauncherSettings.MIN_GRID, LauncherSettings.MAX_GRID)
            val sx = updatedDisplay.spanX.coerceIn(1, pCols)
            val sy = updatedDisplay.spanY.coerceIn(1, pRows)
            return original.copy(
                col = updatedDisplay.col.coerceIn(0, (pCols - sx).coerceAtLeast(0)),
                row = updatedDisplay.row.coerceIn(0, (pRows - sy).coerceAtLeast(0)),
                spanX = sx,
                spanY = sy
            )
        }

        if (original.allowWidgetRotation) {
            val portraitRect = displayToPortrait(
                displayCol = updatedDisplay.col,
                displayRow = updatedDisplay.row,
                displaySpanX = updatedDisplay.spanX,
                displaySpanY = updatedDisplay.spanY,
                portraitCols = portraitCols,
                portraitRows = portraitRows,
                isLandscape = true,
                displayRotation = displayRotation
            )
            return original.copy(
                col = portraitRect.col,
                row = portraitRect.row,
                spanX = portraitRect.spanX,
                spanY = portraitRect.spanY,
                landscapeCol = null,
                landscapeRow = null,
                landscapeSpanX = null,
                landscapeSpanY = null
            )
        }

        // Rotation locked in landscape: save independent landscape rect while keeping portrait intact
        val (lCols, lRows) = displayGridSize(portraitCols, portraitRows, isLandscape = true)
        val sx = updatedDisplay.spanX.coerceIn(1, lCols)
        val sy = updatedDisplay.spanY.coerceIn(1, lRows)
        return original.copy(
            landscapeCol = updatedDisplay.col.coerceIn(0, (lCols - sx).coerceAtLeast(0)),
            landscapeRow = updatedDisplay.row.coerceIn(0, (lRows - sy).coerceAtLeast(0)),
            landscapeSpanX = sx,
            landscapeSpanY = sy
        )
    }
}
