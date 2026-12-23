package com.hydraboard.ime.editing

import com.hydraboard.ime.service.HydraInputMethodService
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
    fun newEditClearsRedoBranchAndRespectsMaxDepth() {
        val stack = EditHistoryStack(maxDepth = 3)
        stack.recordEdit("", "a")
        stack.recordEdit("", "b")
        stack.recordEdit("", "c")
        stack.recordEdit("", "d")
        assertEquals(3, stack.undoDepth)

        stack.popUndo()
        assertTrue(stack.canRedo)
        stack.recordEdit("", "e")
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
    fun trailingWordAndSwipeDeleteHelpersWorkAccurately() {
        assertEquals("world", HydraInputMethodService.extractTrailingWord("Hello world"))
        assertEquals("Hello", HydraInputMethodService.extractPreviousWord("Hello world", "world"))
        assertTrue(HydraInputMethodService.shouldAutoCapitalize(""))
        assertTrue(HydraInputMethodService.shouldAutoCapitalize("Done. "))
        assertFalse(HydraInputMethodService.shouldAutoCapitalize("Done."))
        assertEquals(5, HydraInputMethodService.countCharsForTrailingWords("Hello world", 1))
        assertEquals(11, HydraInputMethodService.countCharsForTrailingWords("Hello world", 2))
    }
}
