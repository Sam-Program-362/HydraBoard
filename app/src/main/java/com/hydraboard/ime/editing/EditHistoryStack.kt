package com.hydraboard.ime.editing

/**
 * Atomic text delta representing an edit performed through HydraBoard:
 * [deletedText] was removed before the cursor and [insertedText] was inserted in its place.
 */
data class EditDelta(
    val deletedText: String,
    val insertedText: String,
)

/**
 * Bounded in-memory Undo/Redo history stack for the in-keyboard Text-Editing Panel.
 * Strictly cleared on password/sensitive fields and input-view close.
 */
class EditHistoryStack(
    maxDepth: Int = DEFAULT_MAX_DEPTH,
) {
    private val effectiveMaxDepth: Int = maxDepth.coerceAtLeast(1)
    private val undoStack = ArrayDeque<EditDelta>()
    private val redoStack = ArrayDeque<EditDelta>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val undoDepth: Int get() = undoStack.size
    val redoDepth: Int get() = redoStack.size

    fun recordEdit(deletedText: String, insertedText: String, isSensitiveField: Boolean = false) {
        if (isSensitiveField) {
            clear()
            return
        }
        if (deletedText.isEmpty() && insertedText.isEmpty()) return
        if (deletedText == insertedText) return

        if (undoStack.size >= effectiveMaxDepth) {
            undoStack.removeFirst()
        }
        undoStack.addLast(EditDelta(deletedText = deletedText, insertedText = insertedText))
        redoStack.clear()
    }

    /**
     * Pops the most recent edit and returns the inverse delta to apply to the editor.
     */
    fun popUndo(): EditDelta? {
        val last = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(last)
        return EditDelta(deletedText = last.insertedText, insertedText = last.deletedText)
    }

    /**
     * Pops the most recently undone edit and returns the forward delta to re-apply.
     */
    fun popRedo(): EditDelta? {
        val next = redoStack.removeLastOrNull() ?: return null
        if (undoStack.size >= effectiveMaxDepth) {
            undoStack.removeFirst()
        }
        undoStack.addLast(next)
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }

    companion object {
        const val DEFAULT_MAX_DEPTH = 50
    }
}
