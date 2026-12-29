package com.hydraboard.ime.model

import com.hydraboard.ime.emoji.EmojiRecentsStore
import com.hydraboard.ime.toolbar.ToolbarActionId
import com.hydraboard.ime.toolbar.ToolbarActionRegistry

enum class KeyType {
    LETTER,
    SYMBOL,
    MODIFIER,
    SHIFT,
    BACKSPACE,
    SYMBOLS_TOGGLE,
    EMOJI,
    SPACE,
    ENTER,
    NUMPAD_TOGGLE,
}

enum class KeyboardPageId {
    QWERTY,
    SYMBOLS_1,
    SYMBOLS_2,
    NUMBER_PAD,
}

enum class KeyboardSurfaceMode {
    KEYBOARD,
    TEXT_EDITING,
    TOOLS_DRAWER,
    RESIZE_OVERLAY,
    CLIPBOARD,
    EMOJI,
}

enum class HydraThemeMode(val label: String) {
    SOFT_DARK("Soft Dark"),
    SOFT_LIGHT("Soft Light"),
    SYSTEM("System"),
    MATERIAL_YOU("Material You"),
}

enum class OneHandedMode(val label: String) {
    OFF("Off"),
    LEFT("Left"),
    RIGHT("Right");

    fun toggle(): OneHandedMode = when (this) {
        OFF -> RIGHT
        RIGHT -> LEFT
        LEFT -> OFF
    }

    fun swap(): OneHandedMode = when (this) {
        LEFT -> RIGHT
        RIGHT -> LEFT
        OFF -> RIGHT
    }
}

data class SuggestionItem(
    val text: String,
    val isPrimary: Boolean = false,
    val isEmoji: Boolean = false,
    val isShortcutExpansion: Boolean = false,
    val isLiteral: Boolean = false,
    val replacesComposingWord: Boolean = false,
)

data class KeySpec(
    val id: String,
    val primaryLabel: String,
    val outputText: String = primaryLabel,
    val secondaryHint: String? = null,
    val secondaryOutput: String? = secondaryHint,
    val popupAlternates: List<String> = emptyList(),
    val keyType: KeyType = KeyType.LETTER,
    val weight: Float = 1f,
    val isPill: Boolean = false,
) {
    /**
     * Ordered list of hold-and-slide alternate characters for this key.
     * Falls back to [secondaryOutput] when [popupAlternates] is empty.
     */
    fun effectiveAlternates(): List<String> = when {
        popupAlternates.isNotEmpty() -> popupAlternates
        !secondaryOutput.isNullOrEmpty() -> listOf(secondaryOutput)
        else -> emptyList()
    }
}

data class KeyboardRow(
    val keys: List<KeySpec>,
    val horizontalInsetWeight: Float = 0f,
)

data class KeyboardPage(
    val id: KeyboardPageId,
    val rows: List<KeyboardRow>,
)

/**
 * Extension-ready layout pack contract. Built-in English QWERTY and future `.hbx`
 * language or specialized layouts (e.g. Coder-Keyboard) implement this exact model.
 */
data class KeyboardLayoutPack(
    val packId: String,
    val displayName: String,
    val languageTag: String,
    val spacebarLabel: String,
    val pages: Map<KeyboardPageId, KeyboardPage>,
    val isBuiltIn: Boolean = false,
)

data class KeyboardGeometryConfig(
    val keyRowHeightDp: Float = DEFAULT_ROW_HEIGHT_DP,
    val horizontalKeyGapDp: Float = DEFAULT_H_GAP_DP,
    val verticalKeyGapDp: Float = DEFAULT_V_GAP_DP,
    val bottomPaddingDp: Float = DEFAULT_BOTTOM_PADDING_DP,
    val keyCornerRadiusDp: Float = DEFAULT_CORNER_RADIUS_DP,
    val longPressDelayMs: Long = DEFAULT_LONG_PRESS_MS,
    val showNumberRow: Boolean = false,
    val showKeyBorders: Boolean = true,
    val showLongPressHints: Boolean = true,
    val showKeyPopup: Boolean = true,
    val hapticEnabled: Boolean = true,
    val themeMode: HydraThemeMode = HydraThemeMode.SOFT_DARK,
    val autocorrectEnabled: Boolean = true,
    val autoCapitalizeEnabled: Boolean = true,
    val doubleSpacePeriodEnabled: Boolean = true,
    val suggestionSlotCount: Int = DEFAULT_SUGGESTION_SLOTS,
    val emojiSuggestionEnabled: Boolean = true,
    val learnTypedWordsEnabled: Boolean = true,
    val clipboardCaptureEnabled: Boolean = true,
    val toolbarActionOrder: List<ToolbarActionId> = ToolbarActionRegistry.DEFAULT_ORDER,
    val recentEmojis: List<String> = emptyList(),
    val recentKaomojis: List<String> = emptyList(),
    val oneHandedMode: OneHandedMode = OneHandedMode.OFF,
    val oneHandedWidthFraction: Float = DEFAULT_ONE_HANDED_WIDTH_FRACTION,
) {
    fun sanitized(): KeyboardGeometryConfig = copy(
        keyRowHeightDp = keyRowHeightDp.finiteOrDefault(DEFAULT_ROW_HEIGHT_DP)
            .coerceIn(MIN_ROW_HEIGHT_DP, MAX_ROW_HEIGHT_DP),
        horizontalKeyGapDp = horizontalKeyGapDp.finiteOrDefault(DEFAULT_H_GAP_DP)
            .coerceIn(MIN_H_GAP_DP, MAX_H_GAP_DP),
        verticalKeyGapDp = verticalKeyGapDp.finiteOrDefault(DEFAULT_V_GAP_DP)
            .coerceIn(MIN_V_GAP_DP, MAX_V_GAP_DP),
        bottomPaddingDp = bottomPaddingDp.finiteOrDefault(DEFAULT_BOTTOM_PADDING_DP)
            .coerceIn(MIN_BOTTOM_PADDING_DP, MAX_BOTTOM_PADDING_DP),
        keyCornerRadiusDp = keyCornerRadiusDp.finiteOrDefault(DEFAULT_CORNER_RADIUS_DP)
            .coerceIn(MIN_CORNER_RADIUS_DP, MAX_CORNER_RADIUS_DP),
        longPressDelayMs = longPressDelayMs.coerceIn(MIN_LONG_PRESS_MS, MAX_LONG_PRESS_MS),
        suggestionSlotCount = suggestionSlotCount.coerceIn(MIN_SUGGESTION_SLOTS, MAX_SUGGESTION_SLOTS),
        toolbarActionOrder = ToolbarActionRegistry.sanitizeOrder(toolbarActionOrder),
        recentEmojis = recentEmojis.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(EmojiRecentsStore.MAX_RECENTS).toList(),
        recentKaomojis = recentKaomojis.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(EmojiRecentsStore.MAX_RECENTS).toList(),
        oneHandedWidthFraction = oneHandedWidthFraction.finiteOrDefault(DEFAULT_ONE_HANDED_WIDTH_FRACTION)
            .coerceIn(MIN_ONE_HANDED_WIDTH_FRACTION, MAX_ONE_HANDED_WIDTH_FRACTION),
    )

    companion object {
        const val DEFAULT_ROW_HEIGHT_DP = 48f
        const val DEFAULT_H_GAP_DP = 5.0f
        const val DEFAULT_V_GAP_DP = 9.5f
        const val DEFAULT_BOTTOM_PADDING_DP = 14f
        const val DEFAULT_CORNER_RADIUS_DP = 8f
        const val DEFAULT_LONG_PRESS_MS = 320L
        const val DEFAULT_SUGGESTION_SLOTS = 3

        const val MIN_ROW_HEIGHT_DP = 38f
        const val MAX_ROW_HEIGHT_DP = 62f
        const val MIN_H_GAP_DP = 2f
        const val MAX_H_GAP_DP = 10f
        const val MIN_V_GAP_DP = 4f
        const val MAX_V_GAP_DP = 16f
        const val MIN_BOTTOM_PADDING_DP = 0f
        const val MAX_BOTTOM_PADDING_DP = 36f
        const val MIN_CORNER_RADIUS_DP = 2f
        const val MAX_CORNER_RADIUS_DP = 16f
        const val MIN_LONG_PRESS_MS = 180L
        const val MAX_LONG_PRESS_MS = 600L
        const val MIN_SUGGESTION_SLOTS = 1
        const val MAX_SUGGESTION_SLOTS = 5
        const val DEFAULT_ONE_HANDED_WIDTH_FRACTION = 0.82f
        const val MIN_ONE_HANDED_WIDTH_FRACTION = 0.70f
        const val MAX_ONE_HANDED_WIDTH_FRACTION = 0.92f

        private fun Float.finiteOrDefault(fallback: Float): Float =
            if (isFinite()) this else fallback
    }
}
