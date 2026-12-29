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
}
