package com.hydraboard.ime.editing

import com.hydraboard.ime.service.HydraInputMethodService
import com.hydraboard.ime.shift.ShiftModeController
import com.hydraboard.ime.shift.ShiftModeRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditHistoryStackTest {

    @Test
    fun undoAndRedoApplyInverseAndForwardDeltas() {
        val stack = EditHistoryStack()
        assertFalse(stack.canUndo)
        assertFalse(stack.canRedo)
        assertNull(stack.popUndo())
        assertNull(stack.popRedo())

        stack.recordEdit(deletedText = "", insertedText = "Hello ")
        stack.recordEdit(deletedText = "teh", insertedText = "the ")

        assertTrue(stack.canUndo)
        assertFalse(stack.canRedo)

        val undo1 = stack.popUndo()
        assertEquals(EditDelta(deletedText = "the ", insertedText = "teh"), undo1)
        assertTrue(stack.canRedo)

        val redo1 = stack.popRedo()
        assertEquals(EditDelta(deletedText = "teh", insertedText = "the "), redo1)
        assertFalse(stack.canRedo)
    }

    @Test
    fun newEditClearsRedoBranchAndCoercesInvalidMaxDepth() {
        val stack = EditHistoryStack(maxDepth = 0)
        stack.recordEdit("", "a")
        stack.recordEdit("", "b")
        assertEquals(1, stack.undoDepth)

        stack.popUndo()
        assertTrue(stack.canRedo)
        stack.recordEdit("", "c")
        assertFalse(stack.canRedo)
        assertNull(stack.popRedo())
    }

    @Test
    fun sensitiveFieldClearsHistoryImmediately() {
        val stack = EditHistoryStack()
        stack.recordEdit("", "draft")
        assertTrue(stack.canUndo)

        stack.recordEdit("", "secret", isSensitiveField = true)
        assertFalse(stack.canUndo)
        assertFalse(stack.canRedo)
    }

    @Test
    fun trailingWordPunctuationAndSwipeDeleteHelpersWorkAccurately() {
        assertEquals("world", HydraInputMethodService.extractTrailingWord("Hello, world"))
        assertEquals("Hello", HydraInputMethodService.extractPreviousWord("Hello, world", "world"))
        assertEquals("don\u2019t", HydraInputMethodService.extractTrailingWord("I don\u2019t"))
        assertTrue(HydraInputMethodService.shouldAutoCapitalize(""))
        assertTrue(HydraInputMethodService.shouldAutoCapitalize("Done. "))
        assertFalse(HydraInputMethodService.shouldAutoCapitalize("Done."))
        assertEquals(5, HydraInputMethodService.countCharsForTrailingWords("Hello world", 1))
        assertEquals(11, HydraInputMethodService.countCharsForTrailingWords("Hello world", 2))
        assertEquals(0, HydraInputMethodService.countCharsForTrailingWords("   ", 1))
        assertEquals(0, HydraInputMethodService.countCharsForTrailingWords("Hello", 0))
    }

    @Test
    fun autoCapDoesNotPolluteDoubleTapCapsLock() {
        val controller = ShiftModeController()
        val afterAutoCap = controller.enableSingleCapIfNormal()
        assertEquals(ShiftModeRegistry.MODE_SINGLE_CAP, afterAutoCap.activeModeId)

        // Immediate manual tap should turn Single Cap off back to Normal, NOT trigger CAPS LOCK
        val afterTap = controller.onShiftTap(100L)
        assertEquals(ShiftModeRegistry.MODE_NORMAL, afterTap.activeModeId)
    }
}
