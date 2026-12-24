package com.hydraboard.ime.ui.keyboard

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.hydraboard.ime.clipboard.ClipboardInputMode
import com.hydraboard.ime.clipboard.ClipboardRepository
import com.hydraboard.ime.clipboard.ClipboardSnapshot
import com.hydraboard.ime.clipboard.ClipboardTab
import com.hydraboard.ime.clipboard.PinnedClip
import com.hydraboard.ime.clipboard.RecentClip
import com.hydraboard.ime.layout.LayoutRegistry
import com.hydraboard.ime.model.HydraThemeMode
import com.hydraboard.ime.model.KeySpec
import com.hydraboard.ime.model.KeyType
import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.model.KeyboardPageId
import com.hydraboard.ime.model.KeyboardRow
import com.hydraboard.ime.model.KeyboardSurfaceMode
import com.hydraboard.ime.model.SuggestionItem
import com.hydraboard.ime.shift.ShiftModeController
import com.hydraboard.ime.shift.ShiftModeOption
import com.hydraboard.ime.shift.ShiftModeRegistry
import com.hydraboard.ime.shift.ShiftState
import com.hydraboard.ime.ui.clipboard.ClipboardInlineInputBar
import com.hydraboard.ime.ui.clipboard.ClipboardPanelCallbacks
import com.hydraboard.ime.ui.clipboard.HydraClipboardPanel
import com.hydraboard.ime.ui.editing.HydraTextEditingPanel
import com.hydraboard.ime.ui.editing.TextEditingCallbacks
import com.hydraboard.ime.ui.theme.HydraKeyboardColors
import com.hydraboard.ime.ui.theme.LocalHydraKeyboardColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

data class HydraKeyboardCallbacks(
    val onCommitText: (String) -> Unit,
    val onBackspace: () -> Unit,
    val onEnter: () -> Unit,
    val onShiftTap: () -> Unit,
    val onShiftHoldMenu: () -> Unit,
    val onSelectShiftMode: (String) -> Unit,
    val onDismissShiftMenu: () -> Unit,
    val onSwitchPage: (KeyboardPageId) -> Unit,
    val onSuggestionTap: (SuggestionItem) -> Unit = { item ->
        onCommitText("${item.text} ")
    },
    val onSpacebarCursorMove: (Int) -> Unit = {},
    val onShowInputMethodPicker: () -> Unit = {},
    val onBackspaceSwipePreview: (Int) -> Unit = {},
    val onBackspaceSwipeDeleteWords: (Int) -> Unit = {},
    val onQuickUndoTap: () -> Unit = {},
    val onUndo: () -> Unit = {},
    val onRedo: () -> Unit = {},
    val onOpenTextEditing: () -> Unit = {},
    val onOpenClipboard: () -> Unit = {},
    val onOpenToolsDrawer: () -> Unit = {},
    val onQuickPasteRecentClip: (RecentClip) -> Unit = {},
    val onDismissQuickPasteChip: () -> Unit = {},
    val onPastePinnedFromSearch: (PinnedClip) -> Unit = {},
    val onConfirmClipboardInput: () -> Unit = {},
    val onCancelClipboardInput: () -> Unit = {},
    val onCloseOverlay: () -> Unit = {},
    val onOpenResizeOverlay: () -> Unit = {},
    val onUpdateConfig: ((KeyboardGeometryConfig) -> KeyboardGeometryConfig) -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onVoiceTap: () -> Unit = {},
)

private data class ActivePopupState(
    val pointerId: PointerId,
    val bounds: KeyBounds,
    val label: String,
    val alternateLayout: AlternatePopupLayout? = null,
    val selectedAlternateIndex: Int = 0,
) {
    val isAlternatesOpen: Boolean get() = alternateLayout != null
}

private class ActivePointerTracker(
    val pointerId: PointerId,
    var bounds: KeyBounds,
    val downX: Float,
    var lastX: Float,
    var accumDx: Float = 0f,
    var glided: Boolean = false,
    var swipeWordCount: Int = 0,
    var startedBackspaceSwipe: Boolean = false,
    var holdConsumed: Boolean = false,
    var flushedByRollover: Boolean = false,
    var holdJob: Job? = null,
)

@Composable
fun HydraKeyboardSurface(
    layoutRegistry: LayoutRegistry,
    activePage: KeyboardPageId,
    shiftState: ShiftState,
    availableShiftModes: List<ShiftModeOption>,
    config: KeyboardGeometryConfig,
    callbacks: HydraKeyboardCallbacks,
    activePackId: String = LayoutRegistry.DEFAULT_ENGLISH_PACK_ID,
    shiftModeRegistry: ShiftModeRegistry? = null,
    precedingText: CharSequence = "",
    suggestions: List<SuggestionItem> = listOf(
        SuggestionItem("to"),
        SuggestionItem("the"),
        SuggestionItem("and"),
    ),
    surfaceMode: KeyboardSurfaceMode = KeyboardSurfaceMode.KEYBOARD,
    isSelectionMode: Boolean = false,
    hasSelection: Boolean = false,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    showQuickUndoPill: Boolean = false,
    textEditingCallbacks: TextEditingCallbacks? = null,
    clipboardSnapshot: ClipboardSnapshot = ClipboardSnapshot(),
    clipboardTab: ClipboardTab = ClipboardTab.RECENT,
    clipboardSearchQuery: String = "",
    clipboardStorageError: String? = null,
    clipboardCallbacks: ClipboardPanelCallbacks? = null,
    clipboardInputMode: ClipboardInputMode = ClipboardInputMode.None,
    clipboardInputBuffer: String = "",
    quickPasteClip: RecentClip? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalHydraKeyboardColors.current

    if (surfaceMode == KeyboardSurfaceMode.TEXT_EDITING && textEditingCallbacks != null) {
        HydraTextEditingPanel(
            config = config,
            colors = colors,
            isSelectionMode = isSelectionMode,
            hasSelection = hasSelection,
            canUndo = canUndo,
            canRedo = canRedo,
            callbacks = textEditingCallbacks,
            modifier = modifier,
        )
        return
    }

    if (surfaceMode == KeyboardSurfaceMode.CLIPBOARD && clipboardCallbacks != null) {
        HydraClipboardPanel(
            config = config,
            colors = colors,
            snapshot = clipboardSnapshot,
            activeTab = clipboardTab,
            searchQuery = clipboardSearchQuery,
            storageErrorMessage = clipboardStorageError,
            callbacks = clipboardCallbacks,
            modifier = modifier,
        )
        return
    }

    if (surfaceMode == KeyboardSurfaceMode.TOOLS_DRAWER) {
        HydraToolsDrawerPanel(
            config = config,
            colors = colors,
            canUndo = canUndo,
            canRedo = canRedo,
            recentClipCount = clipboardSnapshot.recent.size,
            pinnedClipCount = clipboardSnapshot.pinned.size,
            onBack = callbacks.onCloseOverlay,
            onUndo = callbacks.onUndo,
            onRedo = callbacks.onRedo,
            onOpenClipboard = callbacks.onOpenClipboard,
            onOpenTextEditing = callbacks.onOpenTextEditing,
            onOpenResize = callbacks.onOpenResizeOverlay,
            onToggleNumberRow = {
                callbacks.onUpdateConfig { it.copy(showNumberRow = !it.showNumberRow) }
            },
            onToggleKeyPopup = {
                callbacks.onUpdateConfig { it.copy(showKeyPopup = !it.showKeyPopup) }
            },
            onCycleTheme = {
                val modes = HydraThemeMode.entries
                val next = modes[(modes.indexOf(config.themeMode) + 1) % modes.size]
                callbacks.onUpdateConfig { it.copy(themeMode = next) }
            },
            onOpenSettings = callbacks.onOpenSettings,
            modifier = modifier,
        )
        return
    }

    if (surfaceMode == KeyboardSurfaceMode.RESIZE_OVERLAY) {
        HydraVisualResizePanel(
            config = config,
            colors = colors,
            onUpdateConfig = callbacks.onUpdateConfig,
            onDone = callbacks.onCloseOverlay,
            modifier = modifier,
        )
        return
    }

    val page = remember(layoutRegistry, activePackId, activePage) { layoutRegistry.getPage(activePage) }
    val showUppercase = shiftState.shouldDisplayUppercaseKeys(precedingText, shiftModeRegistry)
    val rowsToRender = remember(page, config.showNumberRow, activePage) {
        if (config.showNumberRow && activePage == KeyboardPageId.QWERTY) {
            listOf(layoutRegistry.numberRow()) + page.rows
        } else {
            page.rows
        }
    }

    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val latestCallbacks by rememberUpdatedState(callbacks)
    val latestConfig by rememberUpdatedState(config)
    val latestShowUppercase by rememberUpdatedState(showUppercase)

    var gridWidthPx by remember { mutableFloatStateOf(0f) }
    val latestGridWidthPx by rememberUpdatedState(gridWidthPx)
    val rowHeightPx = with(density) { config.keyRowHeightDp.dp.toPx() }
    val hGapPx = with(density) { config.horizontalKeyGapDp.dp.toPx() }
    val vGapPx = with(density) { config.verticalKeyGapDp.dp.toPx() }
    val defaultTopStripHeightPx = with(density) { 42.dp.toPx() }
    var measuredTopStripHeightPx by remember { mutableFloatStateOf(defaultTopStripHeightPx) }
    val gridTopOffsetPx = measuredTopStripHeightPx + vGapPx
    val latestGridTopOffsetPx by rememberUpdatedState(gridTopOffsetPx)
    val spaceGlideStepPx = with(density) { 11.dp.toPx() }
    val backspaceSwipeStepPx = with(density) { 24.dp.toPx() }
    val altCellWidthPx = with(density) { 38.dp.toPx() }
    val altCellHeightPx = with(density) { 40.dp.toPx() }
    val altPaddingPx = with(density) { 6.dp.toPx() }
    val altGapAboveKeyPx = with(density) { 6.dp.toPx() }

    val keyBounds = remember(rowsToRender, gridWidthPx, rowHeightPx, hGapPx, vGapPx) {
        KeyboardTouchEngine.computeKeyBounds(
            rows = rowsToRender,
            gridWidthPx = gridWidthPx,
            rowHeightPx = rowHeightPx,
            hGapPx = hGapPx,
            vGapPx = vGapPx,
        )
    }
    val latestKeyBounds by rememberUpdatedState(keyBounds)

    // Never read pressedKeyIds or activePopup inside HydraKeyboardSurface composition scope!
    // pressedKeyIds is read solely inside Modifier.drawBehind (Draw phase only -> 0 recompositions).
    // activePopup is read solely inside HydraKeyPopupOverlay (isolated overlay scope).
    val pressedKeyIds = remember { mutableStateMapOf<String, Int>() }
    val activePopupState = remember { mutableStateOf<ActivePopupState?>(null) }

    fun markKeyPressed(keyId: String, pressed: Boolean) {
        val current = pressedKeyIds[keyId] ?: 0
        if (pressed) {
            pressedKeyIds[keyId] = current + 1
        } else {
            val next = (current - 1).coerceAtLeast(0)
            if (next == 0) pressedKeyIds.remove(keyId) else pressedKeyIds[keyId] = next
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.canvas)
            .padding(
                start = 6.dp,
                end = 6.dp,
                top = 4.dp,
                bottom = config.bottomPaddingDp.dp,
            )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(config.verticalKeyGapDp.dp),
        ) {
            if (clipboardInputMode != ClipboardInputMode.None) {
                val searchMatches = remember(clipboardSnapshot.pinned, clipboardSnapshot.folders, clipboardInputBuffer, clipboardInputMode) {
                    if (clipboardInputMode == ClipboardInputMode.SearchPins) {
                        ClipboardRepository.searchPinned(
                            pinned = clipboardSnapshot.pinned,
                            folders = clipboardSnapshot.folders,
                            query = clipboardInputBuffer,
                        )
                    } else {
                        emptyList()
                    }
                }
                ClipboardInlineInputBar(
                    mode = clipboardInputMode,
                    inputBuffer = clipboardInputBuffer,
                    searchResults = searchMatches,
                    colors = colors,
                    hapticEnabled = config.hapticEnabled,
                    onPastePinnedFromSearch = callbacks.onPastePinnedFromSearch,
                    onConfirm = callbacks.onConfirmClipboardInput,
                    onCancel = callbacks.onCancelClipboardInput,
                    modifier = Modifier.onSizeChanged { measuredTopStripHeightPx = it.height.toFloat() },
                )
            } else {
                HydraTopStrip(
                    suggestions = suggestions,
                    colors = colors,
                    hapticEnabled = config.hapticEnabled,
                    showQuickUndo = showQuickUndoPill && canUndo,
                    quickPasteClip = quickPasteClip,
                    onMenuTap = callbacks.onOpenToolsDrawer,
                    onQuickUndoTap = callbacks.onQuickUndoTap,
                    onQuickPasteTap = callbacks.onQuickPasteRecentClip,
                    onDismissQuickPaste = callbacks.onDismissQuickPasteChip,
                    onVoiceTap = callbacks.onVoiceTap,
                    onSuggestionTap = callbacks.onSuggestionTap,
                    modifier = Modifier.onSizeChanged { measuredTopStripHeightPx = it.height.toFloat() },
                )
            }

            // Unified multi-touch key grid with zero-gap Voronoi hit-testing & two-thumb rollover
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { gridWidthPx = it.width.toFloat() }
                    .pointerInput(Unit) {
                        val trackers = LinkedHashMap<PointerId, ActivePointerTracker>()
                        try {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val boundsSnapshot = latestKeyBounds
                                    val cfg = latestConfig
                                    val cb = latestCallbacks
                                    val currentTopOffsetPx = latestGridTopOffsetPx

                                    for (change in event.changes) {
                                        val pid = change.id

                                        // 1. POINTER DOWN
                                        if (change.changedToDownIgnoreConsumed()) {
                                            val hit = KeyboardTouchEngine.hitTest(
                                                bounds = boundsSnapshot,
                                                x = change.position.x,
                                                y = change.position.y,
                                            ) ?: continue

                                            // Two-thumb rollover: flush earlier held letter/symbol immediately
                                            if (hit.key.keyType == KeyType.LETTER || hit.key.keyType == KeyType.SYMBOL) {
                                                trackers.values.forEach { prev ->
                                                    val prevType = prev.bounds.key.keyType
                                                    val currentPopup = activePopupState.value
                                                    val popupOpenForPrev = currentPopup?.pointerId == prev.pointerId &&
                                                        currentPopup.isAlternatesOpen
                                                    if (!prev.flushedByRollover &&
                                                        !prev.holdConsumed &&
                                                        !popupOpenForPrev &&
                                                        (prevType == KeyType.LETTER || prevType == KeyType.SYMBOL)
                                                    ) {
                                                        prev.flushedByRollover = true
                                                        prev.holdJob?.cancel()
                                                        dispatchKeyTap(prev.bounds.key, cb)
                                                    }
                                                }
                                            }

                                            if (cfg.hapticEnabled) {
                                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                            }

                                            val tracker = ActivePointerTracker(
                                                pointerId = pid,
                                                bounds = hit,
                                                downX = change.position.x,
                                                lastX = change.position.x,
                                            )
                                            trackers[pid] = tracker
                                            markKeyPressed(hit.key.id, true)

                                            // Floating preview bubble for letter & symbol keys
                                            // Do not clobber another finger's open alternate popup
                                            val otherAltOpen = activePopupState.value?.let {
                                                it.isAlternatesOpen && it.pointerId != pid
                                            } == true
                                            val isPreviewable = hit.key.keyType == KeyType.LETTER ||
                                                hit.key.keyType == KeyType.SYMBOL
                                            if (cfg.showKeyPopup && isPreviewable && !otherAltOpen) {
                                                val label = if (hit.key.keyType == KeyType.LETTER && latestShowUppercase) {
                                                    hit.key.primaryLabel.uppercase()
                                                } else {
                                                    hit.key.primaryLabel
                                                }
                                                activePopupState.value = ActivePopupState(
                                                    pointerId = pid,
                                                    bounds = hit,
                                                    label = label,
                                                    alternateLayout = null,
                                                    selectedAlternateIndex = 0,
                                                )
                                            }

                                            // Schedule long-press behaviors
                                            val key = hit.key
                                            val alternates = key.effectiveAlternates()
                                            tracker.holdJob = when {
                                                key.keyType == KeyType.SHIFT -> scope.launch {
                                                    delay(ShiftModeController.HOLD_MENU_DURATION_MS)
                                                    tracker.holdConsumed = true
                                                    if (latestConfig.hapticEnabled) {
                                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                    }
                                                    latestCallbacks.onShiftHoldMenu()
                                                }
                                                key.keyType == KeyType.SPACE -> scope.launch {
                                                    delay(latestConfig.longPressDelayMs + 180L)
                                                    if (!tracker.glided) {
                                                        tracker.holdConsumed = true
                                                        if (latestConfig.hapticEnabled) {
                                                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                        }
                                                        latestCallbacks.onShowInputMethodPicker()
                                                    }
                                                }
                                                key.keyType == KeyType.BACKSPACE -> scope.launch {
                                                    delay(latestConfig.longPressDelayMs)
                                                    if (!tracker.startedBackspaceSwipe) {
                                                        tracker.holdConsumed = true
                                                        while (true) {
                                                            latestCallbacks.onBackspace()
                                                            delay(55L)
                                                        }
                                                    }
                                                }
                                                alternates.isNotEmpty() -> scope.launch {
                                                    delay(latestConfig.longPressDelayMs)
                                                    if (!tracker.flushedByRollover) {
                                                        tracker.holdConsumed = true
                                                        if (latestConfig.hapticEnabled) {
                                                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                        }
                                                        val displayAlts = if (key.keyType == KeyType.LETTER && latestShowUppercase) {
                                                            alternates.map { alt ->
                                                                if (alt.length == 1 && alt[0].isLetter()) alt.uppercase() else alt
                                                            }
                                                        } else {
                                                            alternates
                                                        }
                                                        val layout = KeyboardTouchEngine.computeAlternatePopupLayout(
                                                            alternates = displayAlts,
                                                            anchorBounds = hit,
                                                            gridWidthPx = latestGridWidthPx,
                                                            gridTopOffsetPx = latestGridTopOffsetPx,
                                                            cellWidthPx = altCellWidthPx,
                                                            cellHeightPx = altCellHeightPx,
                                                            paddingPx = altPaddingPx,
                                                            gapAboveKeyPx = altGapAboveKeyPx,
                                                        )
                                                        if (layout != null) {
                                                            activePopupState.value = ActivePopupState(
                                                                pointerId = pid,
                                                                bounds = hit,
                                                                label = displayAlts.first(),
                                                                alternateLayout = layout,
                                                                selectedAlternateIndex = layout.defaultCellIndex,
                                                            )
                                                        }
                                                    }
                                                }
                                                else -> null
                                            }

                                            change.consume()
                                            continue
                                        }

                                        val tracker = trackers[pid] ?: continue

                                        // 2. POINTER UP / CANCEL
                                        if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                            tracker.holdJob?.cancel()
                                            markKeyPressed(tracker.bounds.key.id, false)
                                            trackers.remove(pid)

                                            val popup = activePopupState.value
                                            val altLayout = popup?.alternateLayout
                                            val commitAlternate = popup != null &&
                                                popup.pointerId == pid &&
                                                altLayout != null &&
                                                altLayout.cells.isNotEmpty()

                                            if (popup?.pointerId == pid) {
                                                activePopupState.value = null
                                            }

                                            when {
                                                commitAlternate -> {
                                                    val chosen = altLayout!!.cells[
                                                        popup!!.selectedAlternateIndex.coerceIn(0, altLayout.cells.lastIndex)
                                                    ].text
                                                    cb.onCommitText(chosen)
                                                }
                                                tracker.bounds.key.keyType == KeyType.BACKSPACE &&
                                                    tracker.startedBackspaceSwipe -> {
                                                    if (tracker.swipeWordCount > 0) {
                                                        cb.onBackspaceSwipeDeleteWords(tracker.swipeWordCount)
                                                    } else {
                                                        cb.onBackspaceSwipePreview(0)
                                                    }
                                                }
                                                tracker.bounds.key.keyType == KeyType.SPACE -> {
                                                    if (!tracker.glided && !tracker.holdConsumed) {
                                                        dispatchKeyTap(tracker.bounds.key, cb)
                                                    }
                                                }
                                                !tracker.holdConsumed && !tracker.flushedByRollover -> {
                                                    dispatchKeyTap(tracker.bounds.key, cb)
                                                }
                                            }

                                            change.consume()
                                            continue
                                        }

                                        // 3. POINTER MOVE
                                        val keyType = tracker.bounds.key.keyType
                                        val popup = activePopupState.value
                                        val altLayout = popup?.alternateLayout
                                        if (popup != null && popup.pointerId == pid && altLayout != null) {
                                            val newIdx = KeyboardTouchEngine.resolveAlternateGridIndex(
                                                layout = altLayout,
                                                pointerX = change.position.x,
                                                pointerYInGrid = change.position.y,
                                                gridTopOffsetPx = currentTopOffsetPx,
                                            )
                                            if (newIdx != popup.selectedAlternateIndex) {
                                                if (cfg.hapticEnabled) {
                                                    view.performHapticFeedback(HapticFeedbackConstants.TEXT_HANDLE_MOVE)
                                                }
                                                activePopupState.value = popup.copy(selectedAlternateIndex = newIdx)
                                            }
                                            change.consume()
                                        } else if (keyType == KeyType.SPACE) {
                                            val dx = change.position.x - tracker.lastX
                                            tracker.lastX = change.position.x
                                            tracker.accumDx += dx
                                            while (abs(tracker.accumDx) >= spaceGlideStepPx) {
                                                val step = if (tracker.accumDx > 0f) 1 else -1
                                                tracker.accumDx -= step * spaceGlideStepPx
                                                tracker.glided = true
                                                tracker.holdJob?.cancel()
                                                if (cfg.hapticEnabled) {
                                                    view.performHapticFeedback(HapticFeedbackConstants.TEXT_HANDLE_MOVE)
                                                }
                                                cb.onSpacebarCursorMove(step)
                                            }
                                            if (tracker.glided) change.consume()
                                        } else if (keyType == KeyType.BACKSPACE) {
                                            val dragLeft = tracker.downX - change.position.x
                                            if (dragLeft >= backspaceSwipeStepPx) {
                                                tracker.holdJob?.cancel()
                                                tracker.startedBackspaceSwipe = true
                                                val words = (dragLeft / backspaceSwipeStepPx).toInt().coerceAtLeast(1)
                                                if (words != tracker.swipeWordCount) {
                                                    tracker.swipeWordCount = words
                                                    if (cfg.hapticEnabled) {
                                                        view.performHapticFeedback(HapticFeedbackConstants.TEXT_HANDLE_MOVE)
                                                    }
                                                    cb.onBackspaceSwipePreview(words)
                                                }
                                                change.consume()
                                            } else if (tracker.startedBackspaceSwipe) {
                                                if (tracker.swipeWordCount != 0) {
                                                    tracker.swipeWordCount = 0
                                                    cb.onBackspaceSwipePreview(0)
                                                }
                                                change.consume()
                                            }
                                        }
                                    }
                                }
                            }
                        } finally {
                            trackers.values.forEach {
                                it.holdJob?.cancel()
                                markKeyPressed(it.bounds.key.id, false)
                            }
                            trackers.clear()
                            activePopupState.value = null
                        }
                    },
                verticalArrangement = Arrangement.spacedBy(config.verticalKeyGapDp.dp),
            ) {
                rowsToRender.forEach { row ->
                    HydraKeyRow(
                        row = row,
                        config = config,
                        colors = colors,
                        shiftState = shiftState,
                        showUppercase = showUppercase,
                        pressedKeyIds = pressedKeyIds,
                    )
                }
            }
        }

        // Isolated overlay composable: popup changes recompose ONLY this overlay, never the key grid
        HydraKeyPopupOverlay(
            popupProvider = { activePopupState.value },
            gridWidthPx = gridWidthPx,
            gridTopOffsetPx = gridTopOffsetPx,
            colors = colors,
        )

        // Dynamic single-row Shift Mode Menu (triggered by 1.0s Shift hold)
        if (shiftState.isModeMenuOpen) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(colors.popupScrim)
                    .clickable(onClick = callbacks.onDismissShiftMenu)
                    .zIndex(30f)
            )
            ShiftModePopupBar(
                modes = availableShiftModes,
                activeModeId = shiftState.activeModeId,
                rowHeightDp = config.keyRowHeightDp,
                colors = colors,
                hapticEnabled = config.hapticEnabled,
                onSelectMode = callbacks.onSelectShiftMode,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(
                        start = 2.dp,
                        bottom = (config.keyRowHeightDp * 2f + config.verticalKeyGapDp * 2f + 2f).dp,
                    )
                    .zIndex(31f),
            )
        }
    }
}

@Composable
private fun HydraKeyPopupOverlay(
    popupProvider: () -> ActivePopupState?,
    gridWidthPx: Float,
    gridTopOffsetPx: Float,
    colors: HydraKeyboardColors,
) {
    val popup = popupProvider() ?: return
    if (gridWidthPx <= 0f) return
    val density = LocalDensity.current
    val altLayout = popup.alternateLayout

    if (altLayout != null && altLayout.cells.isNotEmpty()) {
        val selectedIdx = popup.selectedAlternateIndex.coerceIn(0, altLayout.cells.lastIndex)
        val cellWidthDp = with(density) { altLayout.cellWidthPx.toDp() }
        val cellHeightDp = with(density) { altLayout.cellHeightPx.toDp() }
        val cellIndexByPos = remember(altLayout) {
            HashMap<Int, Int>(altLayout.cells.size).apply {
                altLayout.cells.forEachIndexed { idx, cell ->
                    put(cell.row * altLayout.cols + cell.col, idx)
                }
            }
        }

        Surface(
            modifier = Modifier
                .offset { IntOffset(altLayout.popupLeftPx.roundToInt(), altLayout.popupTopPx.roundToInt()) }
                .zIndex(20f),
            shape = RoundedCornerShape(14.dp),
            color = colors.popupSurface,
            border = BorderStroke(1.dp, colors.popupBorder),
            shadowElevation = 10.dp,
        ) {
            Column(
                modifier = Modifier.padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                for (r in 0 until altLayout.rows) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        for (c in 0 until altLayout.cols) {
                            val cellIdx = cellIndexByPos[r * altLayout.cols + c]
                            if (cellIdx != null) {
                                val cell = altLayout.cells[cellIdx]
                                val selected = cellIdx == selectedIdx
                                Box(
                                    modifier = Modifier
                                        .width(cellWidthDp)
                                        .height(cellHeightDp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) colors.accentPillSurface else Color.Transparent),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = cell.text,
                                        color = if (selected) colors.accentPillContent else colors.keyLabel,
                                        fontSize = 19.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.width(cellWidthDp).height(cellHeightDp))
                            }
                        }
                    }
                }
            }
        }
    } else {
        val bubbleW = popup.bounds.width + with(density) { 12.dp.toPx() }
        val bubbleH = popup.bounds.height + with(density) { 10.dp.toPx() }
        val leftPx = (popup.bounds.centerX - bubbleW * 0.5f)
            .coerceIn(0f, (gridWidthPx - bubbleW).coerceAtLeast(0f))
        val topPx = (gridTopOffsetPx + popup.bounds.top - bubbleH - with(density) { 4.dp.toPx() })
            .coerceAtLeast(0f)

        Surface(
            modifier = Modifier
                .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                .width(with(density) { bubbleW.toDp() })
                .height(with(density) { bubbleH.toDp() })
                .zIndex(20f),
            shape = RoundedCornerShape(12.dp),
            color = colors.popupSurface,
            border = BorderStroke(1.dp, colors.popupBorder),
            shadowElevation = 8.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = popup.label,
                    color = colors.keyLabel,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun HydraTopStrip(
    suggestions: List<SuggestionItem>,
    colors: HydraKeyboardColors,
    hapticEnabled: Boolean,
    showQuickUndo: Boolean,
    quickPasteClip: RecentClip?,
    onMenuTap: () -> Unit,
    onQuickUndoTap: () -> Unit,
    onQuickPasteTap: (RecentClip) -> Unit,
    onDismissQuickPaste: () -> Unit,
    onVoiceTap: () -> Unit,
    onSuggestionTap: (SuggestionItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    fun triggerTapHaptic() {
        if (hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable {
                    triggerTapHaptic()
                    onMenuTap()
                }
                .semantics { contentDescription = "Tools drawer" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = null,
                tint = colors.keyLabel,
                modifier = Modifier.size(20.dp),
            )
        }

        Box(
            modifier = Modifier
                .padding(horizontal = 3.dp)
                .width(1.dp)
                .height(16.dp)
                .background(colors.stripDivider)
        )

        if (showQuickUndo) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start,
            ) {
                Surface(
                    onClick = {
                        triggerTapHaptic()
                        onQuickUndoTap()
                    },
                    shape = CircleShape,
                    color = colors.accentPillSurface,
                    modifier = Modifier.height(32.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = "Undo delete",
                            tint = colors.accentPillContent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Undo",
                            color = colors.accentPillContent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        } else if (quickPasteClip != null) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    onClick = {
                        triggerTapHaptic()
                        onQuickPasteTap(quickPasteClip)
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = colors.modifierKeySurface,
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = "Paste copied text",
                            tint = colors.accentPillSurface,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = ClipboardRepository.buildPreview(quickPasteClip.text),
                            color = colors.keyLabel,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(colors.modifierKeySurface)
                        .clickable {
                            triggerTapHaptic()
                            onDismissQuickPaste()
                        }
                        .semantics { contentDescription = "Dismiss clipboard chip" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = colors.keyHint,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                suggestions.forEachIndexed { index, item ->
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(16.dp)
                                .background(colors.stripDivider)
                        )
                    }
                    val slotModifier = if (item.isEmoji) {
                        Modifier.width(40.dp)
                    } else {
                        Modifier.weight(1f)
                    }
                    Box(
                        modifier = slotModifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                triggerTapHaptic()
                                onSuggestionTap(item)
                            }
                            .padding(horizontal = if (item.isEmoji) 2.dp else 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = item.text,
                            color = when {
                                item.isPrimary -> colors.accentPillSurface
                                item.isLiteral -> colors.keyHint
                                else -> colors.keyLabel
                            },
                            fontSize = if (item.isEmoji) 18.sp else if (suggestions.size >= 4) 13.5.sp else 15.sp,
                            fontWeight = if (item.isPrimary) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(colors.letterKeySurface)
                .clickable {
                    triggerTapHaptic()
                    onVoiceTap()
                }
                .semantics { contentDescription = "Voice input" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = null,
                tint = colors.keyLabel,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * In-keyboard Tools Drawer opened from the top-left ⊞ icon (strictly inside keyboard surface),
 * including quick Undo / Redo header pills and tactile haptics on every tile.
 */
@Composable
fun HydraToolsDrawerPanel(
    config: KeyboardGeometryConfig,
    colors: HydraKeyboardColors,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    recentClipCount: Int = 0,
    pinnedClipCount: Int = 0,
    onBack: () -> Unit,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onOpenClipboard: () -> Unit = {},
    onOpenTextEditing: () -> Unit,
    onOpenResize: () -> Unit,
    onToggleNumberRow: () -> Unit,
    onToggleKeyPopup: () -> Unit,
    onCycleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val bodyHeight = (config.keyRowHeightDp * 4f + config.verticalKeyGapDp * 3f).dp

    fun triggerTapHaptic() {
        if (config.hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.canvas)
            .padding(
                start = 6.dp,
                end = 6.dp,
                top = 4.dp,
                bottom = config.bottomPaddingDp.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(config.verticalKeyGapDp.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.modifierKeySurface)
                        .clickable {
                            triggerTapHaptic()
                            onBack()
                        }
                        .semantics { contentDescription = "Back to keyboard" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = colors.keyLabel,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = "Tools",
                    color = colors.keyLabel,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DrawerHeaderPill(
                    icon = Icons.AutoMirrored.Rounded.Undo,
                    label = "Undo",
                    enabled = canUndo,
                    colors = colors,
                    onClick = {
                        triggerTapHaptic()
                        onUndo()
                    },
                )
                DrawerHeaderPill(
                    icon = Icons.AutoMirrored.Rounded.Redo,
                    label = "Redo",
                    enabled = canRedo,
                    colors = colors,
                    onClick = {
                        triggerTapHaptic()
                        onRedo()
                    },
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.modifierKeySurface)
                        .clickable {
                            triggerTapHaptic()
                            onOpenSettings()
                        }
                        .semantics { contentDescription = "Open settings" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = colors.keyLabel,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(bodyHeight),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Row 1: Primary power-user panels (Clipboard + Text editing)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.05f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolTile(
                    icon = Icons.Rounded.ContentPaste,
                    title = "Clipboard",
                    subtitle = "$recentClipCount recent · $pinnedClipCount pinned",
                    active = false,
                    colors = colors,
                    onClick = {
                        triggerTapHaptic()
                        onOpenClipboard()
                    },
                    modifier = Modifier.weight(1f).fillMaxSize(),
                )
                ToolTile(
                    icon = Icons.Rounded.TextFields,
                    title = "Text editing",
                    subtitle = "Cursor & select",
                    active = false,
                    colors = colors,
                    onClick = {
                        triggerTapHaptic()
                        onOpenTextEditing()
                    },
                    modifier = Modifier.weight(1f).fillMaxSize(),
                )
            }
            // Row 2: Quick customization toggles
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.95f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ToolTile(
                    icon = Icons.Rounded.Height,
                    title = "Resize",
                    subtitle = "${config.keyRowHeightDp.roundToInt()} dp",
                    active = false,
                    colors = colors,
                    onClick = {
                        triggerTapHaptic()
                        onOpenResize()
                    },
                    modifier = Modifier.weight(1f).fillMaxSize(),
                )
                ToolTile(
                    icon = Icons.Rounded.Palette,
                    title = "Theme",
                    subtitle = config.themeMode.label,
                    active = false,
                    colors = colors,
                    onClick = {
                        triggerTapHaptic()
                        onCycleTheme()
                    },
                    modifier = Modifier.weight(1f).fillMaxSize(),
                )
                ToolTile(
                    icon = Icons.Rounded.Dialpad,
                    title = "Num row",
                    subtitle = if (config.showNumberRow) "On" else "Off",
                    active = config.showNumberRow,
                    colors = colors,
                    onClick = {
                        triggerTapHaptic()
                        onToggleNumberRow()
                    },
                    modifier = Modifier.weight(1f).fillMaxSize(),
                )
                ToolTile(
                    icon = Icons.Rounded.TouchApp,
                    title = "Popup",
                    subtitle = if (config.showKeyPopup) "On" else "Off",
                    active = config.showKeyPopup,
                    colors = colors,
                    onClick = {
                        triggerTapHaptic()
                        onToggleKeyPopup()
                    },
                    modifier = Modifier.weight(1f).fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun DrawerHeaderPill(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    colors: HydraKeyboardColors,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = colors.letterKeySurface,
        modifier = Modifier
            .height(34.dp)
            .alpha(if (enabled) 1f else 0.36f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = colors.keyLabel,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                color = colors.keyLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ToolTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    active: Boolean,
    colors: HydraKeyboardColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (active) colors.accentPillSurface else colors.letterKeySurface
    val fg = if (active) colors.accentPillContent else colors.keyLabel
    val subColor = if (active) colors.accentPillContent.copy(alpha = 0.8f) else colors.keyHint

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = bg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = fg,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                color = fg,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = subColor,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * In-keyboard Visual Resize Overlay: drag top handle to resize key height,
 * or tap quick presets, with tactile haptics on every control.
 */
@Composable
fun HydraVisualResizePanel(
    config: KeyboardGeometryConfig,
    colors: HydraKeyboardColors,
    onUpdateConfig: ((KeyboardGeometryConfig) -> KeyboardGeometryConfig) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val latestOnUpdateConfig by rememberUpdatedState(onUpdateConfig)
    val previewHeight = (config.keyRowHeightDp * 4f + config.verticalKeyGapDp * 3f).dp

    fun triggerTapHaptic() {
        if (config.hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.canvas)
            .padding(
                start = 6.dp,
                end = 6.dp,
                top = 4.dp,
                bottom = config.bottomPaddingDp.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(config.verticalKeyGapDp.dp),
    ) {
        // Draggable top height handle
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.modifierKeySurface)
                .pointerInput(Unit) {
                    detectVerticalDragGestures { _, dragAmount ->
                        val deltaDp = -dragAmount / density.density * 0.25f
                        latestOnUpdateConfig { cur ->
                            cur.copy(
                                keyRowHeightDp = (cur.keyRowHeightDp + deltaDp).coerceIn(
                                    KeyboardGeometryConfig.MIN_ROW_HEIGHT_DP,
                                    KeyboardGeometryConfig.MAX_ROW_HEIGHT_DP,
                                )
                            )
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.accentPillSurface)
                )
                Text(
                    text = "Drag to resize • ${config.keyRowHeightDp.roundToInt()} dp",
                    color = colors.keyLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // Framed resize workspace with presets + Reset + Done
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(previewHeight)
                .clip(RoundedCornerShape(14.dp))
                .border(2.dp, colors.accentPillSurface, RoundedCornerShape(14.dp))
                .background(colors.letterKeySurface.copy(alpha = 0.35f))
                .padding(14.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Keyboard size & bottom lift",
                        color = colors.keyLabel,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Row ${config.keyRowHeightDp.roundToInt()} dp • Bottom lift ${config.bottomPaddingDp.roundToInt()} dp",
                        color = colors.keyHint,
                        fontSize = 12.sp,
                    )
                }

                // Quick size presets
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ResizePresetChip(
                        label = "Compact",
                        selected = config.keyRowHeightDp <= 44f,
                        colors = colors,
                        onClick = {
                            triggerTapHaptic()
                            onUpdateConfig { it.copy(keyRowHeightDp = 43f, verticalKeyGapDp = 7.5f) }
                        },
                    )
                    ResizePresetChip(
                        label = "Normal",
                        selected = config.keyRowHeightDp in 45f..50f,
                        colors = colors,
                        onClick = {
                            triggerTapHaptic()
                            onUpdateConfig {
                                it.copy(
                                    keyRowHeightDp = KeyboardGeometryConfig.DEFAULT_ROW_HEIGHT_DP,
                                    verticalKeyGapDp = KeyboardGeometryConfig.DEFAULT_V_GAP_DP,
                                )
                            }
                        },
                    )
                    ResizePresetChip(
                        label = "Tall",
                        selected = config.keyRowHeightDp >= 51f,
                        colors = colors,
                        onClick = {
                            triggerTapHaptic()
                            onUpdateConfig { it.copy(keyRowHeightDp = 54f, verticalKeyGapDp = 10.5f) }
                        },
                    )
                }

                // Bottom action buttons: Reset | Done
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        onClick = {
                            triggerTapHaptic()
                            onUpdateConfig {
                                it.copy(
                                    keyRowHeightDp = KeyboardGeometryConfig.DEFAULT_ROW_HEIGHT_DP,
                                    horizontalKeyGapDp = KeyboardGeometryConfig.DEFAULT_H_GAP_DP,
                                    verticalKeyGapDp = KeyboardGeometryConfig.DEFAULT_V_GAP_DP,
                                    bottomPaddingDp = KeyboardGeometryConfig.DEFAULT_BOTTOM_PADDING_DP,
                                )
                            }
                        },
                        modifier = Modifier.weight(1f).height(40.dp),
                        shape = CircleShape,
                        color = colors.modifierKeySurface,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Reset size",
                                tint = colors.keyLabel,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Reset",
                                color = colors.keyLabel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            triggerTapHaptic()
                            onDone()
                        },
                        modifier = Modifier.weight(1f).height(40.dp),
                        shape = CircleShape,
                        color = colors.accentPillSurface,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Done resizing",
                                tint = colors.accentPillContent,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Done",
                                color = colors.accentPillContent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResizePresetChip(
    label: String,
    selected: Boolean,
    colors: HydraKeyboardColors,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) colors.accentPillSurface else colors.letterKeySurface,
    ) {
        Text(
            text = label,
            color = if (selected) colors.accentPillContent else colors.keyLabel,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

/**
 * Single-row, single-button-height floating Shift Mode Menu triggered by holding Shift for 1.0s.
 * Width scales dynamically to the exact number of registered modes.
 */
@Composable
fun ShiftModePopupBar(
    modes: List<ShiftModeOption>,
    activeModeId: String,
    rowHeightDp: Float,
    colors: HydraKeyboardColors,
    onSelectMode: (String) -> Unit,
    modifier: Modifier = Modifier,
    hapticEnabled: Boolean = true,
) {
    val view = LocalView.current
    val outerRadius = 16.dp
    val innerPadding = 5.dp
    val innerRadius = 11.dp

    Surface(
        modifier = modifier
            .wrapContentWidth()
            .height(rowHeightDp.dp),
        shape = RoundedCornerShape(outerRadius),
        color = colors.popupSurface,
        border = BorderStroke(1.dp, colors.popupBorder),
        shadowElevation = 10.dp,
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(innerPadding),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            modes.forEach { mode ->
                val selected = mode.id == activeModeId
                val bg = if (selected) colors.accentPillSurface else Color.Transparent
                val fg = if (selected) colors.accentPillContent else colors.keyLabel
                val badgeColor = if (selected) colors.accentPillContent else colors.keyHint
                Box(
                    modifier = Modifier
                        .height((rowHeightDp - 10f).dp)
                        .clip(RoundedCornerShape(innerRadius))
                        .background(bg)
                        .clickable {
                            if (hapticEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            }
                            onSelectMode(mode.id)
                        }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = mode.badgeLabel,
                            color = badgeColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = mode.shortLabel,
                            color = fg,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HydraKeyRow(
    row: KeyboardRow,
    config: KeyboardGeometryConfig,
    colors: HydraKeyboardColors,
    shiftState: ShiftState,
    showUppercase: Boolean,
    pressedKeyIds: Map<String, Int>,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(config.keyRowHeightDp.dp),
        horizontalArrangement = Arrangement.spacedBy(config.horizontalKeyGapDp.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (row.horizontalInsetWeight > 0f) {
            Spacer(modifier = Modifier.weight(row.horizontalInsetWeight))
        }

        row.keys.forEach { key ->
            HydraKeyVisual(
                key = key,
                config = config,
                colors = colors,
                shiftState = shiftState,
                showUppercase = showUppercase,
                pressedKeyIds = pressedKeyIds,
                modifier = Modifier
                    .weight(key.weight)
                    .fillMaxSize(),
            )
        }

        if (row.horizontalInsetWeight > 0f) {
            Spacer(modifier = Modifier.weight(row.horizontalInsetWeight))
        }
    }
}

@Composable
private fun HydraKeyVisual(
    key: KeySpec,
    config: KeyboardGeometryConfig,
    colors: HydraKeyboardColors,
    shiftState: ShiftState,
    showUppercase: Boolean,
    pressedKeyIds: Map<String, Int>,
    modifier: Modifier = Modifier,
) {
    val isModifierStyle = key.keyType != KeyType.LETTER &&
        key.keyType != KeyType.SYMBOL &&
        key.keyType != KeyType.SPACE

    val isTitleShiftActive = key.keyType == KeyType.SHIFT && shiftState.isTitleMode
    val isCapsOrSingleShift = key.keyType == KeyType.SHIFT && (shiftState.isCapsLock || shiftState.isSingleCap)

    val idleColor = when {
        isTitleShiftActive -> colors.accentPillSurface
        !config.showKeyBorders && key.keyType == KeyType.LETTER -> Color.Transparent
        isModifierStyle -> colors.modifierKeySurface
        else -> colors.letterKeySurface
    }
    val pressedColor = when {
        isTitleShiftActive -> colors.accentPillSurface
        isModifierStyle -> colors.modifierKeyPressed
        else -> colors.letterKeyPressed
    }

    val contentColor = if (isTitleShiftActive) colors.accentPillContent else colors.keyLabel
    val shape = if (key.isPill) {
        CircleShape
    } else {
        RoundedCornerShape(config.keyCornerRadiusDp.dp)
    }

    val displayLabel = when {
        key.keyType == KeyType.LETTER && showUppercase -> key.primaryLabel.uppercase()
        else -> key.primaryLabel
    }

    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                val isPressed = (pressedKeyIds[key.id] ?: 0) > 0
                drawRect(if (isPressed) pressedColor else idleColor)
            }
            .then(
                if (config.showKeyBorders && isCapsOrSingleShift && !isTitleShiftActive) {
                    Modifier.border(1.5.dp, colors.accentPillSurface, shape)
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (config.showKeyBorders && !isModifierStyle && colors.letterKeyBevel != Color.Transparent) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.letterKeyBevel)
            )
        }

        if (config.showLongPressHints && !key.secondaryHint.isNullOrEmpty()) {
            Text(
                text = key.secondaryHint,
                color = colors.keyHint,
                fontSize = 9.5.sp,
                lineHeight = 10.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 5.5.dp),
            )
        }

        if (key.keyType == KeyType.SHIFT) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .size(3.5.dp)
                    .clip(CircleShape)
                    .background(
                        if (isTitleShiftActive) {
                            colors.accentPillContent.copy(alpha = 0.55f)
                        } else {
                            colors.keyHint.copy(alpha = 0.7f)
                        }
                    )
            )
        }

        when (key.keyType) {
            KeyType.SHIFT -> {
                val shiftDesc = when {
                    shiftState.isTitleMode -> "Title Mode"
                    shiftState.isCapsLock -> "Caps lock"
                    shiftState.isSingleCap -> "Shift active"
                    else -> "Shift"
                }
                if (shiftState.isTitleMode) {
                    Text(
                        text = "Aa",
                        color = contentColor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { contentDescription = shiftDesc },
                    )
                } else {
                    ShiftArrowGlyph(
                        color = contentColor,
                        filled = shiftState.isSingleCap || shiftState.isCapsLock,
                        capsLockBar = shiftState.isCapsLock,
                        modifier = Modifier
                            .size(21.dp)
                            .semantics { contentDescription = shiftDesc },
                    )
                }
            }
            KeyType.BACKSPACE -> {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Backspace,
                    contentDescription = "Backspace",
                    tint = contentColor,
                    modifier = Modifier.size(21.dp),
                )
            }
            KeyType.ENTER -> {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardReturn,
                    contentDescription = "Enter",
                    tint = contentColor,
                    modifier = Modifier.size(21.dp),
                )
            }
            KeyType.EMOJI -> {
                Icon(
                    imageVector = Icons.Rounded.SentimentSatisfied,
                    contentDescription = "Emoji",
                    tint = contentColor,
                    modifier = Modifier.size(21.dp),
                )
            }
            KeyType.SPACE -> {
                if (key.primaryLabel == "␣") {
                    Icon(
                        imageVector = Icons.Rounded.SpaceBar,
                        contentDescription = "Space",
                        tint = colors.keyLabel,
                        modifier = Modifier.size(21.dp),
                    )
                } else {
                    Text(
                        text = displayLabel,
                        color = colors.keyHint,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
            else -> {
                val isToggle = key.keyType == KeyType.SYMBOLS_TOGGLE || key.keyType == KeyType.NUMPAD_TOGGLE
                Text(
                    text = displayLabel,
                    color = contentColor,
                    fontSize = if (isToggle) 13.5.sp else 21.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * Gboard-style thick-outlined hollow Shift arrow matching the stroke weight of Outlined Backspace.
 */
@Composable
private fun ShiftArrowGlyph(
    color: Color,
    filled: Boolean,
    capsLockBar: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val bottomY = if (capsLockBar) h * 0.72f else h * 0.84f
        val headY = h * 0.46f
        val topY = h * 0.14f

        val arrowPath = Path().apply {
            moveTo(w * 0.50f, topY)
            lineTo(w * 0.86f, headY)
            lineTo(w * 0.66f, headY)
            lineTo(w * 0.66f, bottomY)
            lineTo(w * 0.34f, bottomY)
            lineTo(w * 0.34f, headY)
            lineTo(w * 0.14f, headY)
            close()
        }

        if (filled) {
            drawPath(path = arrowPath, color = color, style = Fill)
        } else {
            drawPath(
                path = arrowPath,
                color = color,
                style = Stroke(
                    width = 1.85.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }

        if (capsLockBar) {
            val barY = h * 0.88f
            drawLine(
                color = color,
                start = Offset(w * 0.30f, barY),
                end = Offset(w * 0.70f, barY),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun dispatchKeyTap(
    key: KeySpec,
    callbacks: HydraKeyboardCallbacks,
) {
    when (key.keyType) {
        KeyType.SHIFT -> callbacks.onShiftTap()
        KeyType.BACKSPACE -> callbacks.onBackspace()
        KeyType.ENTER -> callbacks.onEnter()
        KeyType.SYMBOLS_TOGGLE -> {
            val target = when (key.id) {
                "to_symbols_1" -> KeyboardPageId.SYMBOLS_1
                "to_symbols_2" -> KeyboardPageId.SYMBOLS_2
                else -> KeyboardPageId.QWERTY
            }
            callbacks.onSwitchPage(target)
        }
        KeyType.NUMPAD_TOGGLE -> callbacks.onSwitchPage(KeyboardPageId.NUMBER_PAD)
        KeyType.EMOJI -> {
            // Emoji + Kaomoji keypage lands in Phase 4
        }
        else -> callbacks.onCommitText(key.outputText)
    }
}
