package com.hydraboard.ime.toolbar

import com.hydraboard.ime.model.KeyboardGeometryConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolbarActionRegistryTest {

    @Test
    fun defaultOrderHasAllBuiltInActionsWithoutDuplicates() {
        val defaultOrder = ToolbarActionRegistry.DEFAULT_ORDER
        assertEquals(ToolbarActionId.entries.size, defaultOrder.size)
        assertEquals(defaultOrder.size, defaultOrder.toSet().size)
    }

    @Test
    fun encodeAndDecodePreservesCustomOrder() {
        val custom = listOf(
            ToolbarActionId.SETTINGS,
            ToolbarActionId.THEME,
            ToolbarActionId.CLIPBOARD,
            ToolbarActionId.VOICE,
            ToolbarActionId.RESIZE,
            ToolbarActionId.UNDO,
            ToolbarActionId.REDO,
            ToolbarActionId.TEXT_EDITING,
            ToolbarActionId.NUMBER_ROW,
            ToolbarActionId.KEY_POPUP,
            ToolbarActionId.ONE_HANDED,
        )
        val encoded = ToolbarActionRegistry.encodeOrder(custom)
        val decoded = ToolbarActionRegistry.decodeOrder(encoded)
        assertEquals(custom, decoded)
    }

    @Test
    fun decodeIgnoresUnknownAndDuplicateTokensAndBackfillsMissing() {
        val decoded = ToolbarActionRegistry.decodeOrder(
            "THEME, UNKNOWN_ACTION, CLIPBOARD, THEME, , VOICE"
        )
        assertEquals(ToolbarActionId.entries.size, decoded.size)
        assertEquals(ToolbarActionId.THEME, decoded[0])
        assertEquals(ToolbarActionId.CLIPBOARD, decoded[1])
        assertEquals(ToolbarActionId.VOICE, decoded[2])
        assertTrue(decoded.containsAll(ToolbarActionId.entries))
    }

    @Test
    fun pagesChunkStrictlyByFiveActions() {
        val pages = ToolbarActionRegistry.pages(ToolbarActionRegistry.DEFAULT_ORDER)
        assertEquals(3, pages.size)
        assertEquals(5, pages[0].size)
        assertEquals(5, pages[1].size)
        assertEquals(1, pages[2].size)
        assertEquals(ToolbarActionRegistry.pinnedActions(ToolbarActionRegistry.DEFAULT_ORDER), pages[0])
        assertEquals(ToolbarActionRegistry.overflowActions(ToolbarActionRegistry.DEFAULT_ORDER), pages[1] + pages[2])
    }

    @Test
    fun moveAndSwapAdjacentRespectBounds() {
        val base = ToolbarActionRegistry.DEFAULT_ORDER
        // Out-of-bounds move is a no-op
        assertEquals(base, ToolbarActionRegistry.swapAdjacent(base, 0, -1))
        assertEquals(base, ToolbarActionRegistry.swapAdjacent(base, base.lastIndex, +1))

        val moved = ToolbarActionRegistry.swapAdjacent(base, 5, -1)
        assertEquals(base[5], moved[4])
        assertEquals(base[4], moved[5])
    }

    @Test
    fun togglePinnedPromotesOverflowAndDemotesPinned() {
        val base = ToolbarActionRegistry.DEFAULT_ORDER
        val overflowItem = base[7] // KEY_POPUP
        val promoted = ToolbarActionRegistry.togglePinned(base, overflowItem)
        assertEquals(overflowItem, promoted[4])

        val demoted = ToolbarActionRegistry.togglePinned(promoted, overflowItem)
        assertEquals(overflowItem, demoted[5])
    }

    @Test
    fun configSanitizedBackfillsPartialToolbarOrder() {
        val config = KeyboardGeometryConfig(
            toolbarActionOrder = listOf(ToolbarActionId.VOICE, ToolbarActionId.CLIPBOARD)
        ).sanitized()
        assertEquals(ToolbarActionId.entries.size, config.toolbarActionOrder.size)
        assertEquals(ToolbarActionId.VOICE, config.toolbarActionOrder[0])
        assertEquals(ToolbarActionId.CLIPBOARD, config.toolbarActionOrder[1])
    }

    @Test
    fun decodeNullBlankAndZeroPageSizeFallBackSafely() {
        assertEquals(ToolbarActionRegistry.DEFAULT_ORDER, ToolbarActionRegistry.decodeOrder(null))
        assertEquals(ToolbarActionRegistry.DEFAULT_ORDER, ToolbarActionRegistry.decodeOrder(""))
        assertEquals(ToolbarActionRegistry.DEFAULT_ORDER, ToolbarActionRegistry.decodeOrder(" ,  , "))
        val singleItemPages = ToolbarActionRegistry.pages(ToolbarActionRegistry.DEFAULT_ORDER, pageSize = 0)
        assertEquals(ToolbarActionId.entries.size, singleItemPages.size)
        assertTrue(singleItemPages.all { it.size == 1 })
    }
}
