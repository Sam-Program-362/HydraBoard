package com.hydraboard.ime.toolbar

/**
 * Built-in toolbar and 4-square grid actions.
 * Order is user-customizable and persisted via [ToolbarActionRegistry].
 */
enum class ToolbarActionId(
    val title: String,
    val shortLabel: String,
) {
    CLIPBOARD("Clipboard", "Clipboard"),
    TEXT_EDITING("Text editing", "Text edit"),
    UNDO("Undo", "Undo"),
    REDO("Redo", "Redo"),
    RESIZE("Resize", "Resize"),
    THEME("Theme", "Theme"),
    NUMBER_ROW("Number row", "Num row"),
    KEY_POPUP("Key popup", "Popup"),
    SETTINGS("Settings", "Settings"),
    VOICE("Voice input", "Voice"),
    ONE_HANDED("One-handed", "One-hand"),
}

/**
 * Pure-Kotlin registry & order manager for HydraBoard's 5-action swipeable toolbar
 * and 4-square 2-column pill grid menu.
 */
object ToolbarActionRegistry {
    const val VISIBLE_ACTIONS_PER_PAGE = 5

    val DEFAULT_ORDER: List<ToolbarActionId> = listOf(
        ToolbarActionId.CLIPBOARD,
        ToolbarActionId.TEXT_EDITING,
        ToolbarActionId.UNDO,
        ToolbarActionId.REDO,
        ToolbarActionId.RESIZE,
        ToolbarActionId.THEME,
        ToolbarActionId.NUMBER_ROW,
        ToolbarActionId.KEY_POPUP,
        ToolbarActionId.SETTINGS,
        ToolbarActionId.VOICE,
        ToolbarActionId.ONE_HANDED,
    )

    /**
     * Guarantees every built-in action appears exactly once, preserving valid user ordering
     * and appending any newly added built-in actions in canonical order.
     */
    fun sanitizeOrder(raw: List<ToolbarActionId>): List<ToolbarActionId> {
        val seen = LinkedHashSet<ToolbarActionId>(DEFAULT_ORDER.size)
        for (item in raw) {
            seen.add(item)
        }
        for (fallback in DEFAULT_ORDER) {
            seen.add(fallback)
        }
        return seen.toList()
    }

    fun encodeOrder(order: List<ToolbarActionId>): String =
        sanitizeOrder(order).joinToString(",") { it.name }

    fun decodeOrder(encoded: String?): List<ToolbarActionId> {
        if (encoded.isNullOrBlank()) return DEFAULT_ORDER
        val parsed = encoded.split(",")
            .mapNotNull { token ->
                val trimmed = token.trim()
                ToolbarActionId.entries.firstOrNull { it.name == trimmed }
            }
        return sanitizeOrder(parsed)
    }

    fun pinnedActions(order: List<ToolbarActionId>): List<ToolbarActionId> =
        sanitizeOrder(order).take(VISIBLE_ACTIONS_PER_PAGE)

    fun overflowActions(order: List<ToolbarActionId>): List<ToolbarActionId> =
        sanitizeOrder(order).drop(VISIBLE_ACTIONS_PER_PAGE)

    fun pages(
        order: List<ToolbarActionId>,
        pageSize: Int = VISIBLE_ACTIONS_PER_PAGE,
    ): List<List<ToolbarActionId>> {
        val safeSize = pageSize.coerceAtLeast(1)
        return sanitizeOrder(order).chunked(safeSize)
    }

    fun moveAction(
        order: List<ToolbarActionId>,
        fromIndex: Int,
        toIndex: Int,
    ): List<ToolbarActionId> {
        val clean = sanitizeOrder(order).toMutableList()
        if (fromIndex !in clean.indices || toIndex !in clean.indices || fromIndex == toIndex) {
            return clean
        }
        val item = clean.removeAt(fromIndex)
        clean.add(toIndex, item)
        return clean
    }

    fun swapAdjacent(
        order: List<ToolbarActionId>,
        index: Int,
        delta: Int,
    ): List<ToolbarActionId> = moveAction(order, index, index + delta)

    /**
     * If [action] is outside the pinned top-5 page, promotes it into slot 4 (5th pinned slot).
     * If it is already in the pinned top-5 page, demotes it to slot 5 (first overflow slot).
     */
    fun togglePinned(
        order: List<ToolbarActionId>,
        action: ToolbarActionId,
    ): List<ToolbarActionId> {
        val clean = sanitizeOrder(order)
        val currentIndex = clean.indexOf(action)
        if (currentIndex < 0 || clean.size <= VISIBLE_ACTIONS_PER_PAGE) return clean
        val targetIndex = if (currentIndex < VISIBLE_ACTIONS_PER_PAGE) {
            VISIBLE_ACTIONS_PER_PAGE
        } else {
            VISIBLE_ACTIONS_PER_PAGE - 1
        }
        return moveAction(clean, currentIndex, targetIndex)
    }
}
