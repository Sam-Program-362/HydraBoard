package com.hydraboard.ime.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hydraboard.ime.model.HydraThemeMode
import com.hydraboard.ime.model.KeyboardGeometryConfig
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
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val configFlow: Flow<KeyboardGeometryConfig> = context.hydraDataStore.data.map { prefs ->
        val themeName = prefs[Keys.THEME_MODE]
        val theme = HydraThemeMode.entries.firstOrNull { it.name == themeName }
            ?: HydraThemeMode.SOFT_DARK
        KeyboardGeometryConfig(
            keyRowHeightDp = (prefs[Keys.KEY_ROW_HEIGHT] ?: 46f).coerceIn(
                KeyboardGeometryConfig.MIN_ROW_HEIGHT_DP,
                KeyboardGeometryConfig.MAX_ROW_HEIGHT_DP,
            ),
            horizontalKeyGapDp = (prefs[Keys.HORIZONTAL_GAP] ?: 4.5f).coerceIn(
                KeyboardGeometryConfig.MIN_H_GAP_DP,
                KeyboardGeometryConfig.MAX_H_GAP_DP,
            ),
            verticalKeyGapDp = (prefs[Keys.VERTICAL_GAP] ?: 8f).coerceIn(
                KeyboardGeometryConfig.MIN_V_GAP_DP,
                KeyboardGeometryConfig.MAX_V_GAP_DP,
            ),
            bottomPaddingDp = (prefs[Keys.BOTTOM_PADDING] ?: 10f).coerceIn(
                KeyboardGeometryConfig.MIN_BOTTOM_PADDING_DP,
                KeyboardGeometryConfig.MAX_BOTTOM_PADDING_DP,
            ),
            keyCornerRadiusDp = (prefs[Keys.CORNER_RADIUS] ?: 8f).coerceIn(
                KeyboardGeometryConfig.MIN_CORNER_RADIUS_DP,
                KeyboardGeometryConfig.MAX_CORNER_RADIUS_DP,
            ),
            longPressDelayMs = (prefs[Keys.LONG_PRESS_DELAY] ?: 320L).coerceIn(
                KeyboardGeometryConfig.MIN_LONG_PRESS_MS,
                KeyboardGeometryConfig.MAX_LONG_PRESS_MS,
            ),
            showNumberRow = prefs[Keys.SHOW_NUMBER_ROW] ?: false,
            showKeyBorders = prefs[Keys.SHOW_KEY_BORDERS] ?: true,
            showLongPressHints = prefs[Keys.SHOW_LONG_PRESS_HINTS] ?: true,
            hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
            themeMode = theme,
        )
    }

    suspend fun updateConfig(transform: (KeyboardGeometryConfig) -> KeyboardGeometryConfig) {
        context.hydraDataStore.edit { prefs ->
            val current = KeyboardGeometryConfig(
                keyRowHeightDp = prefs[Keys.KEY_ROW_HEIGHT] ?: 46f,
                horizontalKeyGapDp = prefs[Keys.HORIZONTAL_GAP] ?: 4.5f,
                verticalKeyGapDp = prefs[Keys.VERTICAL_GAP] ?: 8f,
                bottomPaddingDp = prefs[Keys.BOTTOM_PADDING] ?: 10f,
                keyCornerRadiusDp = prefs[Keys.CORNER_RADIUS] ?: 8f,
                longPressDelayMs = prefs[Keys.LONG_PRESS_DELAY] ?: 320L,
                showNumberRow = prefs[Keys.SHOW_NUMBER_ROW] ?: false,
                showKeyBorders = prefs[Keys.SHOW_KEY_BORDERS] ?: true,
                showLongPressHints = prefs[Keys.SHOW_LONG_PRESS_HINTS] ?: true,
                hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
                themeMode = HydraThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] }
                    ?: HydraThemeMode.SOFT_DARK,
            )
            val updated = transform(current)
            prefs[Keys.KEY_ROW_HEIGHT] = updated.keyRowHeightDp
            prefs[Keys.HORIZONTAL_GAP] = updated.horizontalKeyGapDp
            prefs[Keys.VERTICAL_GAP] = updated.verticalKeyGapDp
            prefs[Keys.BOTTOM_PADDING] = updated.bottomPaddingDp
            prefs[Keys.CORNER_RADIUS] = updated.keyCornerRadiusDp
            prefs[Keys.LONG_PRESS_DELAY] = updated.longPressDelayMs
            prefs[Keys.SHOW_NUMBER_ROW] = updated.showNumberRow
            prefs[Keys.SHOW_KEY_BORDERS] = updated.showKeyBorders
            prefs[Keys.SHOW_LONG_PRESS_HINTS] = updated.showLongPressHints
            prefs[Keys.HAPTIC_ENABLED] = updated.hapticEnabled
            prefs[Keys.THEME_MODE] = updated.themeMode.name
        }
    }
}
