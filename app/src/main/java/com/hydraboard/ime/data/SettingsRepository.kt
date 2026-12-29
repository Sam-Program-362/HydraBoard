package com.hydraboard.ime.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hydraboard.ime.emoji.EmojiRecentsStore
import com.hydraboard.ime.model.HydraThemeMode
import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.model.OneHandedMode
import com.hydraboard.ime.toolbar.ToolbarActionRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.hydraDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "hydraboard_settings"
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val KEY_ROW_HEIGHT = floatPreferencesKey("key_row_height_dp")
        val HORIZONTAL_GAP = floatPreferencesKey("horizontal_key_gap_dp")
        val VERTICAL_GAP = floatPreferencesKey("vertical_key_gap_dp")
        val BOTTOM_PADDING = floatPreferencesKey("bottom_padding_dp")
        val CORNER_RADIUS = floatPreferencesKey("key_corner_radius_dp")
        val LONG_PRESS_DELAY = longPreferencesKey("long_press_delay_ms")
        val SHOW_NUMBER_ROW = booleanPreferencesKey("show_number_row")
        val SHOW_KEY_BORDERS = booleanPreferencesKey("show_key_borders")
        val SHOW_LONG_PRESS_HINTS = booleanPreferencesKey("show_long_press_hints")
        val SHOW_KEY_POPUP = booleanPreferencesKey("show_key_popup")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTOCORRECT_ENABLED = booleanPreferencesKey("autocorrect_enabled")
        val AUTO_CAPITALIZE_ENABLED = booleanPreferencesKey("auto_capitalize_enabled")
        val DOUBLE_SPACE_PERIOD_ENABLED = booleanPreferencesKey("double_space_period_enabled")
        val SUGGESTION_SLOT_COUNT = intPreferencesKey("suggestion_slot_count")
        val EMOJI_SUGGESTION_ENABLED = booleanPreferencesKey("emoji_suggestion_enabled")
        val LEARN_TYPED_WORDS_ENABLED = booleanPreferencesKey("learn_typed_words_enabled")
        val CLIPBOARD_CAPTURE_ENABLED = booleanPreferencesKey("clipboard_capture_enabled")
        val TOOLBAR_ACTION_ORDER = stringPreferencesKey("toolbar_action_order")
        val RECENT_EMOJIS = stringPreferencesKey("recent_emojis")
        val RECENT_KAOMOJIS = stringPreferencesKey("recent_kaomojis")
        val ONE_HANDED_MODE = stringPreferencesKey("one_handed_mode")
        val ONE_HANDED_WIDTH_FRACTION = floatPreferencesKey("one_handed_width_fraction")
    }

    val configFlow: Flow<KeyboardGeometryConfig> = context.hydraDataStore.data.map { prefs ->
        decodeConfig(prefs)
    }

    suspend fun updateConfig(transform: (KeyboardGeometryConfig) -> KeyboardGeometryConfig) {
        context.hydraDataStore.edit { prefs ->
            val updated = transform(decodeConfig(prefs)).sanitized()
            prefs[Keys.KEY_ROW_HEIGHT] = updated.keyRowHeightDp
            prefs[Keys.HORIZONTAL_GAP] = updated.horizontalKeyGapDp
            prefs[Keys.VERTICAL_GAP] = updated.verticalKeyGapDp
            prefs[Keys.BOTTOM_PADDING] = updated.bottomPaddingDp
            prefs[Keys.CORNER_RADIUS] = updated.keyCornerRadiusDp
            prefs[Keys.LONG_PRESS_DELAY] = updated.longPressDelayMs
            prefs[Keys.SHOW_NUMBER_ROW] = updated.showNumberRow
            prefs[Keys.SHOW_KEY_BORDERS] = updated.showKeyBorders
            prefs[Keys.SHOW_LONG_PRESS_HINTS] = updated.showLongPressHints
            prefs[Keys.SHOW_KEY_POPUP] = updated.showKeyPopup
            prefs[Keys.HAPTIC_ENABLED] = updated.hapticEnabled
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.AUTOCORRECT_ENABLED] = updated.autocorrectEnabled
            prefs[Keys.AUTO_CAPITALIZE_ENABLED] = updated.autoCapitalizeEnabled
            prefs[Keys.DOUBLE_SPACE_PERIOD_ENABLED] = updated.doubleSpacePeriodEnabled
            prefs[Keys.SUGGESTION_SLOT_COUNT] = updated.suggestionSlotCount
            prefs[Keys.EMOJI_SUGGESTION_ENABLED] = updated.emojiSuggestionEnabled
            prefs[Keys.LEARN_TYPED_WORDS_ENABLED] = updated.learnTypedWordsEnabled
            prefs[Keys.CLIPBOARD_CAPTURE_ENABLED] = updated.clipboardCaptureEnabled
            prefs[Keys.TOOLBAR_ACTION_ORDER] = ToolbarActionRegistry.encodeOrder(updated.toolbarActionOrder)
            prefs[Keys.RECENT_EMOJIS] = EmojiRecentsStore.encode(updated.recentEmojis)
            prefs[Keys.RECENT_KAOMOJIS] = EmojiRecentsStore.encode(updated.recentKaomojis)
            prefs[Keys.ONE_HANDED_MODE] = updated.oneHandedMode.name
            prefs[Keys.ONE_HANDED_WIDTH_FRACTION] = updated.oneHandedWidthFraction
        }
    }

    private fun decodeConfig(prefs: Preferences): KeyboardGeometryConfig {
        val theme = HydraThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] }
            ?: HydraThemeMode.SOFT_DARK
        val oneHanded = OneHandedMode.entries.firstOrNull { it.name == prefs[Keys.ONE_HANDED_MODE] }
            ?: OneHandedMode.OFF
        return KeyboardGeometryConfig(
            keyRowHeightDp = prefs[Keys.KEY_ROW_HEIGHT] ?: KeyboardGeometryConfig.DEFAULT_ROW_HEIGHT_DP,
            horizontalKeyGapDp = prefs[Keys.HORIZONTAL_GAP] ?: KeyboardGeometryConfig.DEFAULT_H_GAP_DP,
            verticalKeyGapDp = prefs[Keys.VERTICAL_GAP] ?: KeyboardGeometryConfig.DEFAULT_V_GAP_DP,
            bottomPaddingDp = prefs[Keys.BOTTOM_PADDING] ?: KeyboardGeometryConfig.DEFAULT_BOTTOM_PADDING_DP,
            keyCornerRadiusDp = prefs[Keys.CORNER_RADIUS] ?: KeyboardGeometryConfig.DEFAULT_CORNER_RADIUS_DP,
            longPressDelayMs = prefs[Keys.LONG_PRESS_DELAY] ?: KeyboardGeometryConfig.DEFAULT_LONG_PRESS_MS,
            showNumberRow = prefs[Keys.SHOW_NUMBER_ROW] ?: false,
            showKeyBorders = prefs[Keys.SHOW_KEY_BORDERS] ?: true,
            showLongPressHints = prefs[Keys.SHOW_LONG_PRESS_HINTS] ?: true,
            showKeyPopup = prefs[Keys.SHOW_KEY_POPUP] ?: true,
            hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
            themeMode = theme,
            autocorrectEnabled = prefs[Keys.AUTOCORRECT_ENABLED] ?: true,
            autoCapitalizeEnabled = prefs[Keys.AUTO_CAPITALIZE_ENABLED] ?: true,
            doubleSpacePeriodEnabled = prefs[Keys.DOUBLE_SPACE_PERIOD_ENABLED] ?: true,
            suggestionSlotCount = prefs[Keys.SUGGESTION_SLOT_COUNT]
                ?: KeyboardGeometryConfig.DEFAULT_SUGGESTION_SLOTS,
            emojiSuggestionEnabled = prefs[Keys.EMOJI_SUGGESTION_ENABLED] ?: true,
            learnTypedWordsEnabled = prefs[Keys.LEARN_TYPED_WORDS_ENABLED] ?: true,
            clipboardCaptureEnabled = prefs[Keys.CLIPBOARD_CAPTURE_ENABLED] ?: true,
            toolbarActionOrder = ToolbarActionRegistry.decodeOrder(prefs[Keys.TOOLBAR_ACTION_ORDER]),
            recentEmojis = EmojiRecentsStore.decode(prefs[Keys.RECENT_EMOJIS]),
            recentKaomojis = EmojiRecentsStore.decode(prefs[Keys.RECENT_KAOMOJIS]),
            oneHandedMode = oneHanded,
            oneHandedWidthFraction = prefs[Keys.ONE_HANDED_WIDTH_FRACTION]
                ?: KeyboardGeometryConfig.DEFAULT_ONE_HANDED_WIDTH_FRACTION,
        ).sanitized()
    }
}
