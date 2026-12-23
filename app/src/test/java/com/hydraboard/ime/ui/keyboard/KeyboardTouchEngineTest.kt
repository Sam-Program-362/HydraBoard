package com.hydraboard.ime.ui.keyboard

import com.hydraboard.ime.layout.LayoutRegistry
import com.hydraboard.ime.model.KeyboardPageId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

        // Touch exactly inside the horizontal gap between Q and W -> must resolve cleanly, never null
        val midGapX = (q.right + w.left) * 0.5f
        val leftOfMid = KeyboardTouchEngine.hitTest(bounds, midGapX - 1f, q.centerY)
        val rightOfMid = KeyboardTouchEngine.hitTest(bounds, midGapX + 1f, q.centerY)
        assertEquals("key_q", leftOfMid?.key?.id)
        assertEquals("key_w", rightOfMid?.key?.id)

        // Touch inside the vertical gap between Row 0 and Row 1 -> resolves to nearest row
        val midVerticalGapY = (q.bottom + a.top) * 0.5f
        val upperHalf = KeyboardTouchEngine.hitTest(bounds, q.centerX, midVerticalGapY - 2f)
        val lowerHalf = KeyboardTouchEngine.hitTest(bounds, a.centerX, midVerticalGapY + 2f)
        assertEquals(0, upperHalf?.rowIndex)
        assertEquals(1, lowerHalf?.rowIndex)

        // Touch in the left edge inset beside 'a' on Row 1 -> snaps cleanly to 'a'
        val leftEdgeHit = KeyboardTouchEngine.hitTest(bounds, 2f, a.centerY)
        assertNotNull(leftEdgeHit)
        assertEquals("key_a", leftEdgeHit?.key?.id)
    }

    @Test
    fun resolveAlternateIndexClampsCleanlyAcrossSlideRange() {
        assertEquals(0, KeyboardTouchEngine.resolveAlternateIndex(pointerX = 10f, popupLeftPx = 100f, itemWidthPx = 40f, itemCount = 5))
        assertEquals(0, KeyboardTouchEngine.resolveAlternateIndex(pointerX = 105f, popupLeftPx = 100f, itemWidthPx = 40f, itemCount = 5))
        assertEquals(2, KeyboardTouchEngine.resolveAlternateIndex(pointerX = 195f, popupLeftPx = 100f, itemWidthPx = 40f, itemCount = 5))
        assertEquals(4, KeyboardTouchEngine.resolveAlternateIndex(pointerX = 500f, popupLeftPx = 100f, itemWidthPx = 40f, itemCount = 5))
    }
}
