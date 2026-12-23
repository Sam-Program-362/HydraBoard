package com.hydraboard.ime.model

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

enum class HydraThemeMode(val label: String) {
    SOFT_DARK("Soft Dark"),
    SOFT_LIGHT("Soft Light"),
    SYSTEM("System"),
    MATERIAL_YOU("Material You"),
}

data class KeySpec(
    val id: String,
    val primaryLabel: String,
    val outputText: String = primaryLabel,
    val secondaryHint: String? = null,
    val secondaryOutput: String? = secondaryHint,
    val keyType: KeyType = KeyType.LETTER,
    val weight: Float = 1f,
    val isPill: Boolean = false,
)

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
    val keyRowHeightDp: Float = 46f,
    val horizontalKeyGapDp: Float = 4.5f,
    val verticalKeyGapDp: Float = 8f,
    val bottomPaddingDp: Float = 10f,
    val keyCornerRadiusDp: Float = 8f,
    val longPressDelayMs: Long = 320L,
    val showNumberRow: Boolean = false,
    val showKeyBorders: Boolean = true,
    val showLongPressHints: Boolean = true,
    val hapticEnabled: Boolean = true,
    val themeMode: HydraThemeMode = HydraThemeMode.SOFT_DARK,
) {
    companion object {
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
        const val SHIFT_MODE_MENU_HOLD_MS = 1300L
    }
}
