package com.hydraboard.ime.ui.keyboard

import com.hydraboard.ime.model.KeySpec
import com.hydraboard.ime.model.KeyboardRow
import kotlin.math.abs

/**
 * Pixel bounding box of a rendered key inside the unified keyboard key grid.
 */
data class KeyBounds(
    val key: KeySpec,
    val rowIndex: Int,
    val keyIndex: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

/**
 * One cell inside a compact multi-row hold-and-slide alternate character popup.
 */
data class AlternatePopupCell(
    val row: Int,
    val col: Int,
    val text: String,
)

/**
 * Complete pixel geometry & cell placement for a compact 1-to-3 row Gboard-style
 * hold-and-slide alternate popup anchored directly above the pressed key.
 *
 * The primary alternate (`alternates[0]`) is placed in the bottom row directly above
 * the pressed key's horizontal center so releasing without sliding always commits the
 * expected primary alternate, while sliding in 2D smoothly selects surrounding cells.
 */
data class AlternatePopupLayout(
    val rows: Int,
    val cols: Int,
    val cells: List<AlternatePopupCell>,
    val defaultCellIndex: Int,
    val popupLeftPx: Float,
    val popupTopPx: Float,
    val popupWidthPx: Float,
    val popupHeightPx: Float,
    val contentLeftPx: Float,
    val contentTopPx: Float,
    val cellWidthPx: Float,
    val cellHeightPx: Float,
)

/**
 * Pure-Kotlin geometry, zero-gap Voronoi hit-testing, and 2D alternate-grid engine
 * for HydraBoard's unified touch surface.
 */
object KeyboardTouchEngine {

    fun computeKeyBounds(
        rows: List<KeyboardRow>,
        gridWidthPx: Float,
        rowHeightPx: Float,
        hGapPx: Float,
        vGapPx: Float,
    ): List<KeyBounds> {
        if (rows.isEmpty() || gridWidthPx <= 0f || rowHeightPx <= 0f) return emptyList()
        val result = ArrayList<KeyBounds>(rows.sumOf { it.keys.size })

        rows.forEachIndexed { rowIndex, row ->
            val keys = row.keys
            if (keys.isEmpty()) return@forEachIndexed

            val hasLeftInset = row.horizontalInsetWeight > 0f
            val hasRightInset = row.horizontalInsetWeight > 0f
            val childCount = keys.size + (if (hasLeftInset) 1 else 0) + (if (hasRightInset) 1 else 0)
            val totalGapPx = hGapPx * (childCount - 1).coerceAtLeast(0)
            val usableWidth = (gridWidthPx - totalGapPx).coerceAtLeast(1f)
            val totalWeight = keys.sumOf { it.weight.toDouble() }.toFloat() +
                (if (hasLeftInset) row.horizontalInsetWeight else 0f) +
                (if (hasRightInset) row.horizontalInsetWeight else 0f)

            val top = rowIndex * (rowHeightPx + vGapPx)
            val bottom = top + rowHeightPx
            var cursorX = 0f

            if (hasLeftInset) {
                val insetW = usableWidth * (row.horizontalInsetWeight / totalWeight)
                cursorX += insetW + hGapPx
            }

            keys.forEachIndexed { keyIndex, key ->
                val keyW = usableWidth * (key.weight / totalWeight)
                result.add(
                    KeyBounds(
                        key = key,
                        rowIndex = rowIndex,
                        keyIndex = keyIndex,
                        left = cursorX,
                        top = top,
                        right = cursorX + keyW,
                        bottom = bottom,
                    )
                )
                cursorX += keyW + hGapPx
            }
        }
        return result
    }

    /**
     * Zero-gap Voronoi hit-test:
     * 1. Finds the row whose vertical center is closest to [y] (eliminates vertical dead gaps).
     * 2. Within that row, returns the key whose horizontal bounds contain [x], or if [x] lands
     *    in a horizontal gap or edge inset, returns the key whose nearest horizontal edge
     *    is closest to [x] (eliminates horizontal dead gaps and edge misses).
     */
    fun hitTest(bounds: List<KeyBounds>, x: Float, y: Float): KeyBounds? {
        if (bounds.isEmpty()) return null

        var bestRow = bounds[0].rowIndex
        var bestRowDist = abs(y - bounds[0].centerY)
        for (i in 1 until bounds.size) {
            val b = bounds[i]
            val d = abs(y - b.centerY)
            if (d < bestRowDist) {
                bestRowDist = d
                bestRow = b.rowIndex
            }
        }

        var closestKey: KeyBounds? = null
        var closestHorizDist = Float.POSITIVE_INFINITY

        for (b in bounds) {
            if (b.rowIndex != bestRow) continue
            if (x >= b.left && x <= b.right) {
                return b
            }
            val edgeDist = if (x < b.left) b.left - x else x - b.right
            if (edgeDist < closestHorizDist) {
                closestHorizDist = edgeDist
                closestKey = b
            }
        }
        return closestKey
    }

    /**
     * Computes a compact 1-to-3 row grid (max 5 columns wide when vertical headroom allows)
     * anchored above [anchorBounds], with `alternates[0]` positioned in the bottom row
     * directly above the pressed key's center.
     *
     * When the pressed key sits on the very top row with limited headroom (e.g. QWERTY Row 0
     * with number row off), automatically collapses to a single-row bar that fits inside the
     * top strip so the popup never covers the pressed key under the user's thumb.
     */
    fun computeAlternatePopupLayout(
        alternates: List<String>,
        anchorBounds: KeyBounds,
        gridWidthPx: Float,
        gridTopOffsetPx: Float,
        cellWidthPx: Float,
        cellHeightPx: Float,
        paddingPx: Float,
        gapAboveKeyPx: Float,
    ): AlternatePopupLayout? {
        if (alternates.isEmpty() || cellWidthPx <= 0f || cellHeightPx <= 0f) return null
        val n = alternates.size
        val availableAbovePx = gridTopOffsetPx + anchorBounds.top
        val twoRowNeededPx = 2f * cellHeightPx + 2f * paddingPx + gapAboveKeyPx
        val forceSingleRow = availableAbovePx < twoRowNeededPx

        val cols: Int
        val effectiveCellWidthPx: Float
        if (forceSingleRow) {
            cols = n
            val maxUsableWidth = (gridWidthPx - paddingPx * 2f).coerceAtLeast(cellWidthPx)
            effectiveCellWidthPx = minOf(cellWidthPx, maxUsableWidth / cols.toFloat())
        } else {
            cols = when {
                n <= 5 -> n
                n <= 8 -> 4
                n <= 10 -> 5
                else -> 4
            }
            effectiveCellWidthPx = cellWidthPx
        }
        val rows = (n + cols - 1) / cols

        val popupWidthPx = cols * effectiveCellWidthPx + paddingPx * 2f
        val popupHeightPx = rows * cellHeightPx + paddingPx * 2f
        val maxLeft = (gridWidthPx - popupWidthPx).coerceAtLeast(0f)
        val popupLeftPx = (anchorBounds.centerX - popupWidthPx * 0.5f).coerceIn(0f, maxLeft)
        val popupTopPx = (availableAbovePx - popupHeightPx - gapAboveKeyPx).coerceAtLeast(0f)
        val contentLeftPx = popupLeftPx + paddingPx
        val contentTopPx = popupTopPx + paddingPx

        val bottomRow = rows - 1
        val anchorCol = ((anchorBounds.centerX - contentLeftPx) / effectiveCellWidthPx)
            .toInt()
            .coerceIn(0, cols - 1)

        val grid = Array(rows) { arrayOfNulls<String>(cols) }
        grid[bottomRow][anchorCol] = alternates[0]

        var altCursor = 1

        val bottomColOrder = (0 until cols)
            .filter { it != anchorCol }
            .sortedWith(compareBy<Int> { abs(it - anchorCol) }.thenBy { it })
        for (c in bottomColOrder) {
            if (altCursor >= n) break
            grid[bottomRow][c] = alternates[altCursor++]
        }

        for (r in (bottomRow - 1) downTo 0) {
            val remainingForRow = (n - altCursor).coerceAtMost(cols)
            if (remainingForRow <= 0) break
            val chosenCols = (0 until cols)
                .sortedWith(compareBy<Int> { abs(it - anchorCol) }.thenBy { it })
                .take(remainingForRow)
                .sorted()
            for (c in chosenCols) {
                grid[r][c] = alternates[altCursor++]
            }
        }

        val cells = ArrayList<AlternatePopupCell>(n)
        var defaultIdx = 0
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val text = grid[r][c] ?: continue
                if (r == bottomRow && c == anchorCol) {
                    defaultIdx = cells.size
                }
                cells.add(AlternatePopupCell(row = r, col = c, text = text))
            }
        }

        return AlternatePopupLayout(
            rows = rows,
            cols = cols,
            cells = cells,
            defaultCellIndex = defaultIdx,
            popupLeftPx = popupLeftPx,
            popupTopPx = popupTopPx,
            popupWidthPx = popupWidthPx,
            popupHeightPx = popupHeightPx,
            contentLeftPx = contentLeftPx,
            contentTopPx = contentTopPx,
            cellWidthPx = effectiveCellWidthPx,
            cellHeightPx = cellHeightPx,
        )
    }

    /**
     * Resolves a 2D finger position ([pointerX], [pointerYInGrid]) onto the index inside
     * [layout.cells]. When the finger remains on the key below the popup, it cleanly targets
     * the bottom row where the primary alternate sits.
     */
    fun resolveAlternateGridIndex(
        layout: AlternatePopupLayout,
        pointerX: Float,
        pointerYInGrid: Float,
        gridTopOffsetPx: Float,
    ): Int {
        if (layout.cells.size <= 1) return 0
        val pointerYInSurface = gridTopOffsetPx + pointerYInGrid
        val targetCol = ((pointerX - layout.contentLeftPx) / layout.cellWidthPx)
            .toInt()
            .coerceIn(0, layout.cols - 1)
        val targetRow = ((pointerYInSurface - layout.contentTopPx) / layout.cellHeightPx)
            .toInt()
            .coerceIn(0, layout.rows - 1)

        var bestIndex = layout.defaultCellIndex
        var bestDist = Int.MAX_VALUE
        layout.cells.forEachIndexed { idx, cell ->
            if (cell.row == targetRow) {
                val colDist = abs(cell.col - targetCol)
                if (colDist < bestDist) {
                    bestDist = colDist
                    bestIndex = idx
                }
            }
        }
        return bestIndex
    }

    /**
     * Legacy 1D helper retained for simple single-row callers.
     */
    fun resolveAlternateIndex(
        pointerX: Float,
        popupLeftPx: Float,
        itemWidthPx: Float,
        itemCount: Int,
    ): Int {
        if (itemCount <= 1 || itemWidthPx <= 0f) return 0
        val raw = ((pointerX - popupLeftPx) / itemWidthPx).toInt()
        return raw.coerceIn(0, itemCount - 1)
    }
}
