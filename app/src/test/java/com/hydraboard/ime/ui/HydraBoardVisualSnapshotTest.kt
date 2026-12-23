package com.hydraboard.ime.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.hydraboard.ime.layout.LayoutRegistry
import com.hydraboard.ime.model.HydraThemeMode
import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.model.KeyboardPageId
import com.hydraboard.ime.shift.ShiftModeRegistry
import com.hydraboard.ime.shift.ShiftState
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
