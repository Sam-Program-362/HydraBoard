package com.hydraboard.ime.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.hydraboard.ime.clipboard.ClipboardInputMode
import com.hydraboard.ime.clipboard.ClipboardSnapshot
import com.hydraboard.ime.clipboard.ClipboardTab
import com.hydraboard.ime.clipboard.PinFolder
import com.hydraboard.ime.clipboard.PinnedClip
import com.hydraboard.ime.clipboard.RecentClip
import com.hydraboard.ime.emoji.KaomojiCategory
import com.hydraboard.ime.emoji.RichInputTab
import com.hydraboard.ime.layout.LayoutRegistry
import com.hydraboard.ime.ui.clipboard.ClipboardPanelCallbacks
import com.hydraboard.ime.model.HydraThemeMode
import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.model.KeyboardPageId
import com.hydraboard.ime.model.KeyboardSurfaceMode
import com.hydraboard.ime.model.OneHandedMode
import com.hydraboard.ime.extensions.HbxCapability
import com.hydraboard.ime.extensions.HbxExtensionRecord
import com.hydraboard.ime.extensions.HbxManifest
import com.hydraboard.ime.ui.settings.BackupRestoreCard
import com.hydraboard.ime.ui.settings.ExtensionsManagerCard
import com.hydraboard.ime.ui.settings.OneHandedModeCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
                    clipboardSnapshot = sampleClipboardSnapshot,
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

    private val dummyClipboardCallbacks = ClipboardPanelCallbacks(
        onBack = {},
        onSelectTab = {},
        onPasteRecent = {},
        onPinRecent = {},
        onDeleteRecent = {},
        onClearAllRecent = {},
        onPinCurrentSystemClipboard = {},
        onPastePinned = {},
        onStartEditPinTitle = {},
        onMovePinToFolder = { _, _ -> },
        onDeletePin = {},
        onStartSearchPins = {},
        onClearSearch = {},
        onStartCreateFolder = {},
        onStartRenameFolder = {},
        onDeleteFolder = {},
        onToggleCaptureEnabled = {},
        onDismissStorageError = {},
    )

    private val sampleClipboardSnapshot = ClipboardSnapshot(
        recent = listOf(
            RecentClip("r1", "Meeting link: https://meet.example.com/hydra-sync", 1_700_000_000_000L, 48),
            RecentClip("r2", "ORDER-94821-IND", 1_699_999_900_000L, 15),
            RecentClip("r3", "Remember to review the Phase 3 clipboard specs before 5 PM", 1_699_999_800_000L, 56),
            RecentClip("r4", "Durgapur, West Bengal 713201", 1_699_999_700_000L, 28),
        ),
        pinned = listOf(
            PinnedClip(
                id = "p1",
                title = "Work Email",
                preview = "sam.dev@example.org",
                inlineText = "sam.dev@example.org",
                blobFileName = null,
                byteSize = 19,
                folderId = "f1",
                createdAtMs = 1_700_000_000_000L,
            ),
            PinnedClip(
                id = "p2",
                title = "Large Release Notes",
                preview = "HydraBoard v0.3.0 changelog and full benchmark dump stored off-heap as a UTF-8 blob file...",
                inlineText = null,
                blobFileName = "p2.txt",
                byteSize = 318 * 1024,
                folderId = "f1",
                createdAtMs = 1_699_999_500_000L,
            ),
            PinnedClip(
                id = "p3",
                title = "Shipping Address",
                preview = "42 Park Avenue, City Centre, Durgapur 713216",
                inlineText = "42 Park Avenue, City Centre, Durgapur 713216",
                blobFileName = null,
                byteSize = 44,
                folderId = "f2",
                createdAtMs = 1_699_999_000_000L,
            ),
        ),
        folders = listOf(
            PinFolder("f1", "Work", 1_699_990_000_000L, 0),
            PinFolder("f2", "Addresses", 1_699_991_000_000L, 1),
        ),
    )

    @Test
    fun clipboardRecentSoftDark() {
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
                    surfaceMode = KeyboardSurfaceMode.CLIPBOARD,
                    clipboardSnapshot = sampleClipboardSnapshot,
                    clipboardTab = ClipboardTab.RECENT,
                    callbacks = dummyCallbacks,
                    clipboardCallbacks = dummyClipboardCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/clipboard_recent_soft_dark.png")
    }

    @Test
    fun clipboardPinnedSoftDark() {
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
                    surfaceMode = KeyboardSurfaceMode.CLIPBOARD,
                    clipboardSnapshot = sampleClipboardSnapshot,
                    clipboardTab = ClipboardTab.PINNED,
                    callbacks = dummyCallbacks,
                    clipboardCallbacks = dummyClipboardCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/clipboard_pinned_soft_dark.png")
    }

    @Test
    fun clipboardOrganisedSoftLight() {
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
                    surfaceMode = KeyboardSurfaceMode.CLIPBOARD,
                    clipboardSnapshot = sampleClipboardSnapshot,
                    clipboardTab = ClipboardTab.ORGANISED,
                    callbacks = dummyCallbacks,
                    clipboardCallbacks = dummyClipboardCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/clipboard_organised_soft_light.png")
    }

    @Test
    fun clipboardInlineSearchDark() {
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
                    surfaceMode = KeyboardSurfaceMode.KEYBOARD,
                    clipboardSnapshot = sampleClipboardSnapshot,
                    clipboardInputMode = ClipboardInputMode.SearchPins,
                    clipboardInputBuffer = "work",
                    callbacks = dummyCallbacks,
                    clipboardCallbacks = dummyClipboardCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/clipboard_inline_search_dark.png")
    }

    @Test
    fun toolbar5ActionPage1SoftDark() {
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
                        showNumberRow = false,
                    ),
                    suggestions = emptyList(),
                    canUndo = true,
                    canRedo = false,
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/toolbar_5action_page1_soft_dark.png")
    }

    @Test
    fun toolbar5ActionPage1SoftLight() {
        val registry = LayoutRegistry.withBuiltInDefaults()
        val modes = ShiftModeRegistry.withBuiltInDefaults().allModes()
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_LIGHT) {
                HydraKeyboardSurface(
                    layoutRegistry = registry,
                    activePage = KeyboardPageId.QWERTY,
                    shiftState = ShiftState(),
                    availableShiftModes = modes,
                    config = KeyboardGeometryConfig(
                        themeMode = HydraThemeMode.SOFT_LIGHT,
                        showNumberRow = false,
                    ),
                    suggestions = emptyList(),
                    canUndo = true,
                    canRedo = true,
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/toolbar_5action_page1_soft_light.png")
    }

    @Test
    fun toolsGrid2ColSoftLight() {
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
                    surfaceMode = KeyboardSurfaceMode.TOOLS_DRAWER,
                    canUndo = true,
                    canRedo = true,
                    clipboardSnapshot = sampleClipboardSnapshot,
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/tools_grid_2col_soft_light.png")
    }

    @Test
    fun toolsGridEditModeSoftDark() {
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
                    clipboardSnapshot = sampleClipboardSnapshot,
                    initialToolsEditMode = true,
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/tools_grid_edit_mode_soft_dark.png")
    }

    @Test
    fun emojiGridSoftDark() {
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
                    surfaceMode = KeyboardSurfaceMode.EMOJI,
                    emojiTab = RichInputTab.EMOJI,
                    recentEmojis = emptyList(),
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/emoji_grid_soft_dark.png")
    }

    @Test
    fun emojiGridSoftLight() {
        val registry = LayoutRegistry.withBuiltInDefaults()
        val modes = ShiftModeRegistry.withBuiltInDefaults().allModes()
        val sampleRecents = listOf("😊", "🔥", "❤️", "😂", "👍", "🎉", "🚀", "☕", "🥞", "💻", "✅", "🙏")
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_LIGHT) {
                HydraKeyboardSurface(
                    layoutRegistry = registry,
                    activePage = KeyboardPageId.QWERTY,
                    shiftState = ShiftState(),
                    availableShiftModes = modes,
                    config = KeyboardGeometryConfig(
                        themeMode = HydraThemeMode.SOFT_LIGHT,
                        recentEmojis = sampleRecents,
                    ),
                    surfaceMode = KeyboardSurfaceMode.EMOJI,
                    emojiTab = RichInputTab.EMOJI,
                    recentEmojis = sampleRecents,
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/emoji_grid_soft_light.png")
    }

    @Test
    fun kaomojiTabSoftDark() {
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
                    surfaceMode = KeyboardSurfaceMode.EMOJI,
                    emojiTab = RichInputTab.KAOMOJI,
                    initialKaomojiCategory = KaomojiCategory.SMILING,
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/kaomoji_tab_soft_dark.png")
    }

    @Test
    fun emojiInlineSearchDark() {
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
                    surfaceMode = KeyboardSurfaceMode.KEYBOARD,
                    emojiTab = RichInputTab.EMOJI,
                    emojiSearchActive = true,
                    emojiSearchQuery = "smile",
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/emoji_inline_search_dark.png")
    }

    @Test
    fun kaomojiTabSoftLight() {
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
                    surfaceMode = KeyboardSurfaceMode.EMOJI,
                    emojiTab = RichInputTab.KAOMOJI,
                    initialKaomojiCategory = KaomojiCategory.MAGIC,
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/kaomoji_tab_soft_light.png")
    }

    @Test
    fun oneHandedRightSoftDark() {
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
                        oneHandedMode = OneHandedMode.RIGHT,
                    ),
                    surfaceMode = KeyboardSurfaceMode.KEYBOARD,
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/one_handed_right_soft_dark.png")
    }

    @Test
    fun oneHandedLeftSoftLight() {
        val registry = LayoutRegistry.withBuiltInDefaults()
        val modes = ShiftModeRegistry.withBuiltInDefaults().allModes()
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_LIGHT) {
                HydraKeyboardSurface(
                    layoutRegistry = registry,
                    activePage = KeyboardPageId.QWERTY,
                    shiftState = ShiftState(),
                    availableShiftModes = modes,
                    config = KeyboardGeometryConfig(
                        themeMode = HydraThemeMode.SOFT_LIGHT,
                        oneHandedMode = OneHandedMode.LEFT,
                    ),
                    surfaceMode = KeyboardSurfaceMode.KEYBOARD,
                    callbacks = dummyCallbacks,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/one_handed_left_soft_light.png")
    }

    @Test
    fun backupAndOneHandedSettingsSoftDark() {
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_DARK) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OneHandedModeCard(activeMode = OneHandedMode.RIGHT, onSelectMode = {})
                    BackupRestoreCard(
                        statusMessage = "Exported backup archive (5 entries).",
                        isError = false,
                        onExportBackup = {},
                        onImportBackup = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/backup_onehanded_settings_soft_dark.png")
    }

    @Test
    fun backupAndOneHandedSettingsSoftLight() {
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_LIGHT) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OneHandedModeCard(activeMode = OneHandedMode.LEFT, onSelectMode = {})
                    BackupRestoreCard(
                        statusMessage = "Backup rejected: unsafe archive entry '../evil.txt'.",
                        isError = true,
                        onExportBackup = {},
                        onImportBackup = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/backup_onehanded_settings_soft_light.png")
    }

    @Test
    fun extensionsManagerSoftDark() {
        val sample = listOf(
            HbxExtensionRecord(
                manifest = HbxManifest(
                    id = "org.hydraboard.coder",
                    name = "Coder Keyboard",
                    version = "1.0.0",
                    author = "HydraBoard",
                    description = "Developer symbol rows & camelCase/snake_case shift modes.",
                    apiVersion = 1,
                    capabilities = setOf(HbxCapability.LAYOUT, HbxCapability.SHIFT_MODE),
                ),
                enabled = true,
                installedAtMs = 1_700_000_000_000L,
                totalBytes = 12_400L,
                assetCount = 3,
            ),
            HbxExtensionRecord(
                manifest = HbxManifest(
                    id = "community.kaomoji.extra",
                    name = "Cozy Kaomoji Pack",
                    version = "0.9.2",
                    author = "Community",
                    description = "Additional offline expressions.",
                    apiVersion = 1,
                    capabilities = setOf(HbxCapability.KAOMOJI),
                ),
                enabled = false,
                installedAtMs = 1_700_000_005_000L,
                totalBytes = 4_200L,
                assetCount = 1,
            ),
        )
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_DARK) {
                Column(modifier = Modifier.padding(16.dp)) {
                    ExtensionsManagerCard(
                        extensions = sample,
                        statusMessage = "Installed Coder Keyboard v1.0.0.",
                        isError = false,
                        onInstallExtension = {},
                        onToggleExtension = { _, _ -> },
                        onUninstallExtension = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/extensions_manager_soft_dark.png")
    }

    @Test
    fun extensionsManagerSoftLight() {
        composeRule.setContent {
            HydraBoardTheme(themeMode = HydraThemeMode.SOFT_LIGHT) {
                Column(modifier = Modifier.padding(16.dp)) {
                    ExtensionsManagerCard(
                        extensions = emptyList(),
                        statusMessage = "Extension rejected: executable or code file 'classes.dex' is forbidden (zero-DEX policy).",
                        isError = true,
                        onInstallExtension = {},
                        onToggleExtension = { _, _ -> },
                        onUninstallExtension = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/extensions_manager_soft_light.png")
    }
}
