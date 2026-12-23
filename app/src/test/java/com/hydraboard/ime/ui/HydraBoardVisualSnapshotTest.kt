package com.hydraboard.ime.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.hydraboard.ime.layout.LayoutRegistry
import com.hydraboard.ime.model.HydraThemeMode
import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.model.KeyboardPageId
import com.hydraboard.ime.model.KeyboardSurfaceMode
import com.hydraboard.ime.model.SuggestionItem
import com.hydraboard.ime.shift.ShiftModeRegistry
import com.hydraboard.ime.shift.ShiftState
import com.hydraboard.ime.ui.editing.TextEditingCallbacks
import com.hydraboard.ime.ui.keyboard.HydraKeyboardCallbacks
import com.hydraboard.ime.ui.keyboard.HydraKeyboardSurface
import com.hydraboard.ime.ui.settings.HydraSettingsScreen
import com.hydraboard.ime.ui.theme.HydraBoardTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class HydraBoardVisualSnapshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val dummyCallbacks = HydraKeyboardCallbacks(
        onCommitText = {},
        onBackspace = {},
        onEnter = {},
        onShiftTap = {},
        onShiftHoldMenu = {},
        onSelectShiftMode = {},
        onDismissShiftMenu = {},
        onSwitchPage = {},
    )

    private val dummyTextEditCallbacks = TextEditingCallbacks(
        onBackToKeyboard = {},
        onMoveCursor = {},
        onToggleSelectionMode = {},
        onSelectAll = {},
        onCopy = {},
        onCut = {},
        onPaste = {},
        onUndo = {},
        onRedo = {},
    )

    @Test
    fun keyboardQwertySoftDark() {
        val registry = LayoutRegistry.withBuiltInDefaults()
        val modes = ShiftModeRegistry.withBuiltInDefaults().allModes()
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_DARK) {
                HydraKeyboardSurface(
                    layoutRegistry = registry,
                    activePage = KeyboardPageId.QWERTY,
                    shiftState = ShiftState(),
                    availableShiftModes = modes,
                    config = KeyboardGeometryConfig(themeMode = HydraThemeMode.SOFT_DARK),
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/keyboard_qwerty_soft_dark.png")
    }

    @Test
    fun keyboardQwertySoftLight() {
        val registry = LayoutRegistry.withBuiltInDefaults()
        val modes = ShiftModeRegistry.withBuiltInDefaults().allModes()
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_LIGHT) {
                HydraKeyboardSurface(
                    layoutRegistry = registry,
                    activePage = KeyboardPageId.QWERTY,
                    shiftState = ShiftState(),
                    availableShiftModes = modes,
                    config = KeyboardGeometryConfig(themeMode = HydraThemeMode.SOFT_LIGHT),
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/keyboard_qwerty_soft_light.png")
    }

    @Test
    fun keyboardNumberPadSoftDark() {
        val registry = LayoutRegistry.withBuiltInDefaults()
        val modes = ShiftModeRegistry.withBuiltInDefaults().allModes()
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_DARK) {
                HydraKeyboardSurface(
                    layoutRegistry = registry,
                    activePage = KeyboardPageId.NUMBER_PAD,
                    shiftState = ShiftState(),
                    availableShiftModes = modes,
                    config = KeyboardGeometryConfig(themeMode = HydraThemeMode.SOFT_DARK),
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/keyboard_numpad_soft_dark.png")
    }

    @Test
    fun keyboardNumberPadSoftLight() {
        val registry = LayoutRegistry.withBuiltInDefaults()
        val modes = ShiftModeRegistry.withBuiltInDefaults().allModes()
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_LIGHT) {
                HydraKeyboardSurface(
                    layoutRegistry = registry,
                    activePage = KeyboardPageId.NUMBER_PAD,
                    shiftState = ShiftState(),
                    availableShiftModes = modes,
                    config = KeyboardGeometryConfig(themeMode = HydraThemeMode.SOFT_LIGHT),
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/keyboard_numpad_soft_light.png")
    }

    @Test
    fun keyboardShiftModeMenuWithTitleMode() {
        val registry = LayoutRegistry.withBuiltInDefaults()
        val modes = ShiftModeRegistry.withBuiltInDefaults().allModes()
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_DARK) {
                HydraKeyboardSurface(
                    layoutRegistry = registry,
                    activePage = KeyboardPageId.QWERTY,
                    shiftState = ShiftState(
                        activeModeId = ShiftModeRegistry.MODE_TITLE,
                        isModeMenuOpen = true,
                    ),
                    availableShiftModes = modes,
                    config = KeyboardGeometryConfig(themeMode = HydraThemeMode.SOFT_DARK),
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/keyboard_shift_mode_menu_dark.png")
    }

    @Test
    fun keyboardSuggestionsFourSlotWithEmojiDark() {
        val registry = LayoutRegistry.withBuiltInDefaults()
        val modes = ShiftModeRegistry.withBuiltInDefaults().allModes()
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_DARK) {
                HydraKeyboardSurface(
                    layoutRegistry = registry,
                    activePage = KeyboardPageId.QWERTY,
                    shiftState = ShiftState(),
                    availableShiftModes = modes,
                    config = KeyboardGeometryConfig(
                        themeMode = HydraThemeMode.SOFT_DARK,
                        suggestionSlotCount = 4,
                        emojiSuggestionEnabled = true,
                    ),
                    suggestions = listOf(
                        SuggestionItem("happy", isPrimary = true),
                        SuggestionItem("happiness"),
                        SuggestionItem("happily"),
                        SuggestionItem("😊", isEmoji = true),
                    ),
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/keyboard_suggestions_4slot_emoji_dark.png")
    }

    @Test
    fun textEditingPanelSoftDark() {
        val registry = LayoutRegistry.withBuiltInDefaults()
        val modes = ShiftModeRegistry.withBuiltInDefaults().allModes()
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_DARK) {
                HydraKeyboardSurface(
                    layoutRegistry = registry,
                    activePage = KeyboardPageId.QWERTY,
                    shiftState = ShiftState(),
                    availableShiftModes = modes,
                    config = KeyboardGeometryConfig(themeMode = HydraThemeMode.SOFT_DARK),
                    surfaceMode = KeyboardSurfaceMode.TEXT_EDITING,
                    isSelectionMode = true,
                    hasSelection = true,
                    canUndo = true,
                    canRedo = false,
                    callbacks = dummyCallbacks,
                    textEditingCallbacks = dummyTextEditCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/text_editing_panel_soft_dark.png")
    }

    @Test
    fun textEditingPanelSoftLight() {
        val registry = LayoutRegistry.withBuiltInDefaults()
        val modes = ShiftModeRegistry.withBuiltInDefaults().allModes()
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_LIGHT) {
                HydraKeyboardSurface(
                    layoutRegistry = registry,
                    activePage = KeyboardPageId.QWERTY,
                    shiftState = ShiftState(),
                    availableShiftModes = modes,
                    config = KeyboardGeometryConfig(themeMode = HydraThemeMode.SOFT_LIGHT),
                    surfaceMode = KeyboardSurfaceMode.TEXT_EDITING,
                    isSelectionMode = false,
                    hasSelection = false,
                    canUndo = true,
                    canRedo = true,
                    callbacks = dummyCallbacks,
                    textEditingCallbacks = dummyTextEditCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/text_editing_panel_soft_light.png")
    }

    @Test
    fun toolsDrawerSoftDark() {
        val registry = LayoutRegistry.withBuiltInDefaults()
        val modes = ShiftModeRegistry.withBuiltInDefaults().allModes()
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_DARK) {
                HydraKeyboardSurface(
                    layoutRegistry = registry,
                    activePage = KeyboardPageId.QWERTY,
                    shiftState = ShiftState(),
                    availableShiftModes = modes,
                    config = KeyboardGeometryConfig(themeMode = HydraThemeMode.SOFT_DARK),
                    surfaceMode = KeyboardSurfaceMode.TOOLS_DRAWER,
                    canUndo = true,
                    canRedo = false,
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/tools_drawer_soft_dark.png")
    }

    @Test
    fun visualResizeOverlayDark() {
        val registry = LayoutRegistry.withBuiltInDefaults()
        val modes = ShiftModeRegistry.withBuiltInDefaults().allModes()
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_DARK) {
                HydraKeyboardSurface(
                    layoutRegistry = registry,
                    activePage = KeyboardPageId.QWERTY,
                    shiftState = ShiftState(),
                    availableShiftModes = modes,
                    config = KeyboardGeometryConfig(themeMode = HydraThemeMode.SOFT_DARK),
                    surfaceMode = KeyboardSurfaceMode.RESIZE_OVERLAY,
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/visual_resize_overlay_dark.png")
    }

    @Test
    fun settingsHomeSoftDark() {
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_DARK) {
                HydraSettingsScreen(
                    config = KeyboardGeometryConfig(themeMode = HydraThemeMode.SOFT_DARK),
                    onUpdateConfig = {},
                    onOpenImeSettings = {},
                    onShowImePicker = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/settings_home_soft_dark.png")
    }
}
