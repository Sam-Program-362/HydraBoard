package com.hydraboard.ime.ui.keyboard

import com.hydraboard.ime.layout.LayoutRegistry
import com.hydraboard.ime.model.KeyType
import com.hydraboard.ime.model.KeyboardPageId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardTouchEngineTest {

    @Test
    fun voronoiHitTestHasZeroDeadZonesAcrossHorizontalAndVerticalGaps() {
        val page = LayoutRegistry.withBuiltInDefaults().getPage(KeyboardPageId.QWERTY)
        val bounds = KeyboardTouchEngine.computeKeyBounds(
            rows = page.rows,
            gridWidthPx = 1000f,
            rowHeightPx = 120f,
            hGapPx = 12f,
            vGapPx = 20f,
        )

        val q = bounds.first { it.key.id == "key_q" }
        val w = bounds.first { it.key.id == "key_w" }
        val a = bounds.first { it.key.id == "key_a" }

        val midGapX = (q.right + w.left) * 0.5f
        val leftOfMid = KeyboardTouchEngine.hitTest(bounds, midGapX - 1f, q.centerY)
        val rightOfMid = KeyboardTouchEngine.hitTest(bounds, midGapX + 1f, q.centerY)
        assertEquals("key_q", leftOfMid?.key?.id)
        assertEquals("key_w", rightOfMid?.key?.id)

        val midVerticalGapY = (q.bottom + a.top) * 0.5f
        val upperHalf = KeyboardTouchEngine.hitTest(bounds, q.centerX, midVerticalGapY - 2f)
        val lowerHalf = KeyboardTouchEngine.hitTest(bounds, a.centerX, midVerticalGapY + 2f)
        assertEquals(0, upperHalf?.rowIndex)
        assertEquals(1, lowerHalf?.rowIndex)

        val leftEdgeHit = KeyboardTouchEngine.hitTest(bounds, 2f, a.centerY)
        assertNotNull(leftEdgeHit)
        assertEquals("key_a", leftEdgeHit?.key?.id)
    }

    @Test
    fun alternatePopupLayoutUsesCompact2DGridWithAnchorCenteredPrimary() {
        val page = LayoutRegistry.withBuiltInDefaults().getPage(KeyboardPageId.QWERTY)
        val bounds = KeyboardTouchEngine.computeKeyBounds(
            rows = page.rows,
            gridWidthPx = 1000f,
            rowHeightPx = 120f,
            hGapPx = 12f,
            vGapPx = 20f,
        )
        val aBounds = bounds.first { it.key.id == "key_a" }
        val aAlts = aBounds.key.effectiveAlternates()
        assertEquals(9, aAlts.size)

        val layout = KeyboardTouchEngine.computeAlternatePopupLayout(
            alternates = aAlts,
            anchorBounds = aBounds,
            gridWidthPx = 1000f,
            gridTopOffsetPx = 120f,
            cellWidthPx = 95f,
            cellHeightPx = 100f,
            paddingPx = 15f,
            gapAboveKeyPx = 15f,
        )!!

        // 9 alternates on row 1 (plenty of headroom) -> compact 2-row x 5-col grid
        assertEquals(2, layout.rows)
        assertEquals(5, layout.cols)
        assertEquals(9, layout.cells.size)
        assertTrue(layout.popupLeftPx >= 0f)
        assertTrue(layout.popupLeftPx + layout.popupWidthPx <= 1000f)

        val defaultCell = layout.cells[layout.defaultCellIndex]
        assertEquals("@", defaultCell.text)
        assertEquals(layout.rows - 1, defaultCell.row)

        val restingIdx = KeyboardTouchEngine.resolveAlternateGridIndex(
            layout = layout,
            pointerX = aBounds.centerX,
            pointerYInGrid = aBounds.centerY,
            gridTopOffsetPx = 120f,
        )
        assertEquals(layout.defaultCellIndex, restingIdx)

        val topRowYInGrid = (layout.contentTopPx + layout.cellHeightPx * 0.5f) - 120f
        val topIdx = KeyboardTouchEngine.resolveAlternateGridIndex(
            layout = layout,
            pointerX = layout.contentLeftPx + layout.cellWidthPx * 0.5f,
            pointerYInGrid = topRowYInGrid,
            gridTopOffsetPx = 120f,
        )
        assertEquals(0, layout.cells[topIdx].row)
    }

    @Test
    fun alternatePopupCollapsesToSingleRowWhenTopRowHeadroomIsLimited() {
        val page = LayoutRegistry.withBuiltInDefaults().getPage(KeyboardPageId.QWERTY)
        val bounds = KeyboardTouchEngine.computeKeyBounds(
            rows = page.rows,
            gridWidthPx = 1000f,
            rowHeightPx = 120f,
            hGapPx = 12f,
            vGapPx = 20f,
        )
        val oBounds = bounds.first { it.key.id == "key_o" }
        val oAlts = oBounds.key.effectiveAlternates()
        assertEquals(8, oAlts.size)

        // Row 0 with only 130px headroom above -> must collapse to 1 row so it never covers key 'o'
        val layout = KeyboardTouchEngine.computeAlternatePopupLayout(
            alternates = oAlts,
            anchorBounds = oBounds,
            gridWidthPx = 1000f,
            gridTopOffsetPx = 130f,
            cellWidthPx = 95f,
            cellHeightPx = 100f,
            paddingPx = 15f,
            gapAboveKeyPx = 15f,
        )!!

        assertEquals(1, layout.rows)
        assertEquals(8, layout.cols)
        assertEquals("9", layout.cells[layout.defaultCellIndex].text)
        assertTrue(layout.popupLeftPx >= 0f)
        assertTrue(layout.popupLeftPx + layout.popupWidthPx <= 1000f)
    }

    @Test
    fun numberPadContainsCompleteOperatorsParenthesesAndUtilityKeys() {
        val numpad = LayoutRegistry.withBuiltInDefaults().getPage(KeyboardPageId.NUMBER_PAD)
        val allKeys = numpad.rows.flatMap { it.keys }
        val labels = allKeys.map { it.primaryLabel }.toSet()

        val requiredSymbols = listOf("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "+", "-", "*", "/", "(", ")", "%", "=", ",", ".", "ABC", "?123")
        for (sym in requiredSymbols) {
            assertTrue("Missing '$sym' on NUMBER_PAD", labels.contains(sym))
        }
        assertTrue(allKeys.any { it.keyType == KeyType.SPACE })
        assertTrue(allKeys.any { it.keyType == KeyType.BACKSPACE })
        assertTrue(allKeys.any { it.keyType == KeyType.ENTER })

        // Verify no NUMBER_PAD key shows a duplicate secondaryHint identical to its primaryLabel
        allKeys.forEach { key ->
            assertTrue(
                "Key '${key.primaryLabel}' should not duplicate itself as secondaryHint",
                key.secondaryHint != key.primaryLabel,
            )
        }
    }

    @Test
    fun resolveAlternateIndexClampsCleanlyAcrossSlideRange() {
        assertEquals(0, KeyboardTouchEngine.resolveAlternateIndex(pointerX = 10f, popupLeftPx = 100f, itemWidthPx = 40f, itemCount = 5))
        assertEquals(0, KeyboardTouchEngine.resolveAlternateIndex(pointerX = 105f, popupLeftPx = 100f, itemWidthPx = 40f, itemCount = 5))
        assertEquals(2, KeyboardTouchEngine.resolveAlternateIndex(pointerX = 195f, popupLeftPx = 100f, itemWidthPx = 40f, itemCount = 5))
        assertEquals(4, KeyboardTouchEngine.resolveAlternateIndex(pointerX = 500f, popupLeftPx = 100f, itemWidthPx = 40f, itemCount = 5))
    }
}
