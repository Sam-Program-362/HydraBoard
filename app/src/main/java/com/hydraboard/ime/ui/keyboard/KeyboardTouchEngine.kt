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
 * Pure-Kotlin geometry & zero-gap Voronoi hit-testing engine for HydraBoard's unified touch surface.
 *
 * Visual keycaps keep crisp horizontal and vertical gaps for legibility, while touch hit-testing
 * partitions every single pixel of the grid (including gaps and row edge insets) to the nearest
 * key so fast two-thumb typing never drops a tap on a dead zone.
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
     *    in a horizontal gap or edge inset, returns the key whose nearest horizontal edge/center
     *    is closest to [x] (eliminates horizontal dead gaps and edge misses).
     */
    fun hitTest(bounds: List<KeyBounds>, x: Float, y: Float): KeyBounds? {
        if (bounds.isEmpty()) return null

        // Step 1: Nearest row vertically (split vGap 50/50 between rows)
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

        // Step 2: Within bestRow, exact hit first, otherwise closest horizontal edge (Voronoi bisector)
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
     * Maps a finger's horizontal position [pointerX] onto the index of the highlighted
     * alternate character in a hold-and-slide popup bar starting at [popupLeftPx].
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
