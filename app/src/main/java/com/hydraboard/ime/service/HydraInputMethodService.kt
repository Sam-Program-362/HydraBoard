package com.hydraboard.ime.service

import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.hydraboard.ime.HydraBoardApplication
import com.hydraboard.ime.editing.EditHistoryStack
import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.model.KeyboardPageId
import com.hydraboard.ime.model.KeyboardSurfaceMode
import com.hydraboard.ime.model.SuggestionItem
import com.hydraboard.ime.shift.ShiftModeController
import com.hydraboard.ime.shift.ShiftModeRegistry
import com.hydraboard.ime.shift.ShiftState
import com.hydraboard.ime.ui.editing.CursorDirection
import com.hydraboard.ime.ui.editing.TextEditingCallbacks
import com.hydraboard.ime.ui.keyboard.HydraKeyboardCallbacks
import com.hydraboard.ime.ui.keyboard.HydraKeyboardSurface
import com.hydraboard.ime.ui.settings.SettingsActivity
import com.hydraboard.ime.ui.theme.HydraBoardTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class HydraInputMethodService :
    InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private lateinit var shiftController: ShiftModeController
    private val editHistory = EditHistoryStack()

    private var shiftState by mutableStateOf(ShiftState())
    private var activePage by mutableStateOf(KeyboardPageId.QWERTY)
    private var surfaceMode by mutableStateOf(KeyboardSurfaceMode.KEYBOARD)
    private var isSelectionMode by mutableStateOf(false)
    private var hasSelection by mutableStateOf(false)
    private var canUndo by mutableStateOf(false)
    private var canRedo by mutableStateOf(false)
    private var showQuickUndoPill by mutableStateOf(false)
    private var precedingText by mutableStateOf<CharSequence>("")
    private var currentSuggestions by mutableStateOf<List<SuggestionItem>>(emptyList())
    private var latestConfig: KeyboardGeometryConfig = KeyboardGeometryConfig()
    private var isSensitiveField: Boolean = false
    private var isNoLearningField: Boolean = false
    private var lastSpaceTapMs: Long = Long.MIN_VALUE

    // Live-highlight Backspace swipe anchor state
    private var backspaceSwipeAnchorEnd: Int = -1
    private var backspaceSwipeSnapshotBefore: String = ""

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performAttach()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED

        val app = application as HydraBoardApplication
        shiftController = ShiftModeController(app.shiftModeRegistry)
        shiftState = shiftController.currentState()
    }

    override fun onCreateInputView(): View {
        val app = application as HydraBoardApplication
        val decorView = window?.window?.decorView
        decorView?.setViewTreeLifecycleOwner(this)
        decorView?.setViewTreeViewModelStoreOwner(this)
        decorView?.setViewTreeSavedStateRegistryOwner(this)

        return ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@HydraInputMethodService)
            setViewTreeViewModelStoreOwner(this@HydraInputMethodService)
            setViewTreeSavedStateRegistryOwner(this@HydraInputMethodService)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)

            setContent {
                val config by app.settingsRepository.configFlow.collectAsState(
                    initial = KeyboardGeometryConfig()
                )
                latestConfig = config
                val availableShiftModes by app.shiftModeRegistry.modesFlow.collectAsState()
                val activePackId by app.layoutRegistry.activePackIdFlow.collectAsState()

                HydraBoardTheme(themeMode = config.themeMode) {
                    HydraKeyboardSurface(
                        layoutRegistry = app.layoutRegistry,
                        activePackId = activePackId,
                        activePage = activePage,
                        shiftState = shiftState,
                        availableShiftModes = availableShiftModes,
                        shiftModeRegistry = app.shiftModeRegistry,
                        config = config,
                        precedingText = precedingText,
                        suggestions = currentSuggestions,
                        surfaceMode = surfaceMode,
                        isSelectionMode = isSelectionMode,
                        hasSelection = hasSelection,
                        canUndo = canUndo,
                        canRedo = canRedo,
                        showQuickUndoPill = showQuickUndoPill,
                        callbacks = HydraKeyboardCallbacks(
                            onCommitText = ::handleCommitText,
                            onBackspace = ::handleBackspace,
                            onEnter = ::handleEnter,
                            onShiftTap = {
                                shiftState = shiftController.onShiftTap(SystemClock.uptimeMillis())
                            },
                            onShiftHoldMenu = {
                                shiftState = shiftController.onShiftHoldTriggered()
                            },
                            onSelectShiftMode = { modeId ->
                                shiftState = shiftController.selectModeFromMenu(modeId)
                            },
                            onDismissShiftMenu = {
                                shiftState = shiftController.dismissModeMenu()
                            },
                            onSwitchPage = { target ->
                                activePage = target
                            },
                            onSuggestionTap = ::handleSuggestionTap,
                            onSpacebarCursorMove = ::handleSpacebarCursorMove,
                            onShowInputMethodPicker = ::handleShowInputMethodPicker,
                            onBackspaceSwipePreview = ::handleBackspaceSwipePreview,
                            onBackspaceSwipeDeleteWords = ::handleBackspaceSwipeDeleteWords,
                            onQuickUndoTap = {
                                handlePanelUndo()
                                showQuickUndoPill = false
                            },
                            onOpenTextEditing = {
                                surfaceMode = KeyboardSurfaceMode.TEXT_EDITING
                                isSelectionMode = false
                                refreshSelectionState()
                            },
                            onOpenToolsDrawer = {
                                surfaceMode = if (surfaceMode == KeyboardSurfaceMode.TOOLS_DRAWER) {
                                    KeyboardSurfaceMode.KEYBOARD
                                } else {
                                    KeyboardSurfaceMode.TOOLS_DRAWER
                                }
                            },
                            onCloseOverlay = {
                                surfaceMode = KeyboardSurfaceMode.KEYBOARD
                                isSelectionMode = false
                            },
                            onOpenResizeOverlay = {
                                surfaceMode = KeyboardSurfaceMode.RESIZE_OVERLAY
                            },
                            onUpdateConfig = { transform ->
                                serviceScope.launch {
                                    app.settingsRepository.updateConfig(transform)
                                }
                            },
                            onOpenSettings = {
                                surfaceMode = KeyboardSurfaceMode.KEYBOARD
                                runCatching {
                                    val intent = Intent(this@HydraInputMethodService, SettingsActivity::class.java)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    startActivity(intent)
                                }
                            },
                        ),
                        textEditingCallbacks = TextEditingCallbacks(
                            onBackToKeyboard = {
                                surfaceMode = KeyboardSurfaceMode.KEYBOARD
                                isSelectionMode = false
                            },
                            onMoveCursor = ::handlePanelCursorMove,
                            onToggleSelectionMode = { isSelectionMode = !isSelectionMode },
                            onSelectAll = {
                                currentInputConnection?.performContextMenuAction(android.R.id.selectAll)
                                hasSelection = true
                            },
                            onCopy = {
                                if (hasSelection || isSelectionMode) {
                                    currentInputConnection?.performContextMenuAction(android.R.id.copy)
                                    isSelectionMode = false
                                }
                            },
                            onCut = ::handlePanelCut,
                            onPaste = ::handlePanelPaste,
                            onDelete = ::handleBackspace,
                            onUndo = ::handlePanelUndo,
                            onRedo = ::handlePanelRedo,
                        ),
                    )
                }
            }
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        isSensitiveField = isPasswordInput(info)
        isNoLearningField = isSensitiveField || isNoPersonalizedLearning(info)
        surfaceMode = KeyboardSurfaceMode.KEYBOARD
        isSelectionMode = false
        showQuickUndoPill = false
        lastSpaceTapMs = Long.MIN_VALUE
        resetBackspaceSwipeAnchor()
        if (isSensitiveField) {
            editHistory.clear()
            syncHistoryFlags()
            (application as HydraBoardApplication).autocorrectEngine.clearSession()
        }
        if (lifecycleRegistry.currentState != Lifecycle.State.RESUMED) {
            lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        }
        refreshSelectionState()
        refreshContextAndSuggestions()
        applyAutoCapIfEligible(info)
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        hasSelection = newSelStart != newSelEnd
        if (!hasSelection && isSelectionMode && oldSelStart != oldSelEnd) {
            // Selection collapsed externally
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        shiftState = shiftController.dismissModeMenu()
        surfaceMode = KeyboardSurfaceMode.KEYBOARD
        isSelectionMode = false
        hasSelection = false
        showQuickUndoPill = false
        precedingText = ""
        currentSuggestions = emptyList()
        isSensitiveField = false
        isNoLearningField = false
        lastSpaceTapMs = Long.MIN_VALUE
        resetBackspaceSwipeAnchor()
        editHistory.clear()
        syncHistoryFlags()
        (application as HydraBoardApplication).autocorrectEngine.clearSession()
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }
    }

    override fun onDestroy() {
        precedingText = ""
        currentSuggestions = emptyList()
        isSensitiveField = false
        isNoLearningField = false
        showQuickUndoPill = false
        editHistory.clear()
        runCatching { (application as? HydraBoardApplication)?.autocorrectEngine?.clearSession() }
        serviceScope.cancel()
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        store.clear()
        super.onDestroy()
    }

    private fun handleShowInputMethodPicker() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        imm.showInputMethodPicker()
    }

    private fun handleCommitText(rawText: String) {
        val ic = currentInputConnection ?: return
        val app = application as HydraBoardApplication
        val nowMs = SystemClock.uptimeMillis()
        showQuickUndoPill = false

        // Double-space period: two quick spaces after a word -> ". "
        if (rawText == " " && latestConfig.doubleSpacePeriodEnabled && !isSensitiveField) {
            val before = ic.getTextBeforeCursor(4, 0)?.toString().orEmpty()
            val isQuickDoubleSpace = lastSpaceTapMs != Long.MIN_VALUE &&
                (nowMs - lastSpaceTapMs) in 0..DOUBLE_SPACE_WINDOW_MS
            if (isQuickDoubleSpace && before.endsWith(" ") && before.length >= 2 &&
                before[before.length - 2].isLetterOrDigit()
            ) {
                ic.deleteSurroundingText(1, 0)
                ic.commitText(". ", 1)
                editHistory.recordEdit(deletedText = " ", insertedText = ". ", isSensitiveField = isSensitiveField)
                syncHistoryFlags()
                lastSpaceTapMs = Long.MIN_VALUE
                app.autocorrectEngine.clearUndo()
                refreshContextAndSuggestions()
                applyAutoCapIfEligible(currentInputEditorInfo)
                return
            }
            lastSpaceTapMs = nowMs
        } else {
            lastSpaceTapMs = Long.MIN_VALUE
        }

        val isWordBoundary = rawText.length == 1 && rawText[0] in WORD_BOUNDARY_TRIGGERS
        if (isWordBoundary && !isSensitiveField) {
            val beforeCursor = ic.getTextBeforeCursor(48, 0)?.toString().orEmpty()
            val currentWord = extractTrailingWord(beforeCursor)
            if (currentWord.isNotEmpty()) {
                val correction = app.autocorrectEngine.bestCorrection(
                    rawWord = currentWord,
                    autocorrectEnabled = latestConfig.autocorrectEnabled,
                )
                if (correction != null && correction != currentWord) {
                    ic.deleteSurroundingText(currentWord.length, 0)
                    ic.commitText(correction + rawText, 1)
                    app.autocorrectEngine.recordAutoCorrect(currentWord, correction, rawText)
                    editHistory.recordEdit(
                        deletedText = currentWord,
                        insertedText = correction + rawText,
                        isSensitiveField = isSensitiveField,
                    )
                    syncHistoryFlags()
                    app.dictionaryEngine.recordLearnedWord(
                        word = correction,
                        isSensitiveField = isNoLearningField,
                        learningEnabled = latestConfig.learnTypedWordsEnabled,
                    )
                    refreshContextAndSuggestions()
                    return
                } else {
                    app.autocorrectEngine.clearUndo()
                    app.dictionaryEngine.recordLearnedWord(
                        word = currentWord,
                        isSensitiveField = isNoLearningField,
                        learningEnabled = latestConfig.learnTypedWordsEnabled,
                    )
                }
            }
        } else {
            app.autocorrectEngine.clearUndo()
        }

        refreshPrecedingText()
        val transformed = shiftController.transformInput(rawText, precedingText)
        shiftState = shiftController.currentState()
        ic.commitText(transformed, 1)
        editHistory.recordEdit(deletedText = "", insertedText = transformed, isSensitiveField = isSensitiveField)
        syncHistoryFlags()

        refreshContextAndSuggestions()
        if (rawText == " " || transformed.endsWith(". ") || transformed.endsWith("! ") || transformed.endsWith("? ")) {
            applyAutoCapIfEligible(currentInputEditorInfo)
        }
    }

    private fun handleSuggestionTap(item: SuggestionItem) {
        val ic = currentInputConnection ?: return
        val app = application as HydraBoardApplication
        lastSpaceTapMs = Long.MIN_VALUE
        showQuickUndoPill = false
        app.autocorrectEngine.clearUndo()

        if (item.isEmoji) {
            ic.commitText(item.text, 1)
            editHistory.recordEdit(deletedText = "", insertedText = item.text, isSensitiveField = isSensitiveField)
            syncHistoryFlags()
            refreshContextAndSuggestions()
            return
        }

        val before = if (isSensitiveField) "" else ic.getTextBeforeCursor(48, 0)?.toString().orEmpty()
        val composing = extractTrailingWord(before)
        if (composing.isNotEmpty()) {
            ic.deleteSurroundingText(composing.length, 0)
        }
        val insertion = "${item.text} "
        ic.commitText(insertion, 1)
        editHistory.recordEdit(deletedText = composing, insertedText = insertion, isSensitiveField = isSensitiveField)
        syncHistoryFlags()
        app.dictionaryEngine.recordLearnedWord(
            word = item.text,
            isSensitiveField = isNoLearningField,
            learningEnabled = latestConfig.learnTypedWordsEnabled,
        )
        refreshContextAndSuggestions()
    }

    private fun handleBackspace() {
        val ic = currentInputConnection ?: return
        val app = application as HydraBoardApplication
        lastSpaceTapMs = Long.MIN_VALUE
        showQuickUndoPill = false

        // Backspace-to-Undo immediately reverts the last autocorrection back to raw typed text
        // and suppresses that raw word for this session so Space never loops it back.
        val undoFix = app.autocorrectEngine.consumeUndo()
        if (undoFix != null && !isSensitiveField) {
            val expected = undoFix.correctedWord + undoFix.trailingSeparator
            val before = ic.getTextBeforeCursor(expected.length, 0)?.toString().orEmpty()
            if (before == expected) {
                ic.deleteSurroundingText(expected.length, 0)
                ic.commitText(undoFix.rawWord, 1)
                editHistory.recordEdit(
                    deletedText = expected,
                    insertedText = undoFix.rawWord,
                    isSensitiveField = isSensitiveField,
                )
                syncHistoryFlags()
                refreshContextAndSuggestions()
                return
            }
        }

        val selected = if (isSensitiveField) "" else ic.getSelectedText(0)?.toString().orEmpty()
        if (selected.isNotEmpty()) {
            ic.commitText("", 1)
            editHistory.recordEdit(deletedText = selected, insertedText = "", isSensitiveField = isSensitiveField)
            hasSelection = false
        } else {
            val deletedChar = if (isSensitiveField) "" else ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
            ic.deleteSurroundingText(1, 0)
            editHistory.recordEdit(deletedText = deletedChar, insertedText = "", isSensitiveField = isSensitiveField)
        }
        syncHistoryFlags()
        refreshContextAndSuggestions()
    }

    private fun handleSpacebarCursorMove(delta: Int) {
        val ic = currentInputConnection ?: return
        lastSpaceTapMs = Long.MIN_VALUE
        showQuickUndoPill = false
        val keyCode = if (delta > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        sendDpadKey(ic, keyCode, shiftHeld = false)
        (application as HydraBoardApplication).autocorrectEngine.clearUndo()
        refreshContextAndSuggestions()
    }

    private fun handleBackspaceSwipePreview(wordCount: Int) {
        val ic = currentInputConnection ?: return
        if (isSensitiveField) return

        // Capture anchor on first swipe tick
        if (backspaceSwipeAnchorEnd < 0) {
            val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
            if (extracted != null && extracted.selectionEnd >= 0) {
                backspaceSwipeAnchorEnd = extracted.selectionEnd
                val full = extracted.text?.toString().orEmpty()
                val end = backspaceSwipeAnchorEnd.coerceAtMost(full.length)
                val start = (end - 200).coerceAtLeast(0)
                backspaceSwipeSnapshotBefore = full.substring(start, end)
            } else {
                backspaceSwipeSnapshotBefore = ic.getTextBeforeCursor(200, 0)?.toString().orEmpty()
                backspaceSwipeAnchorEnd = -1
            }
        }

        if (backspaceSwipeAnchorEnd < 0) return

        if (wordCount <= 0) {
            ic.setSelection(backspaceSwipeAnchorEnd, backspaceSwipeAnchorEnd)
            hasSelection = false
            return
        }

        val selectLen = countCharsForTrailingWords(backspaceSwipeSnapshotBefore, wordCount)
        val selStart = (backspaceSwipeAnchorEnd - selectLen).coerceAtLeast(0)
        ic.setSelection(selStart, backspaceSwipeAnchorEnd)
        hasSelection = selStart != backspaceSwipeAnchorEnd
    }

    private fun handleBackspaceSwipeDeleteWords(wordCount: Int) {
        val ic = currentInputConnection ?: return
        lastSpaceTapMs = Long.MIN_VALUE
        if (wordCount <= 0) {
            resetBackspaceSwipeAnchor()
            return
        }
        if (isSensitiveField) {
            // Never read password text into IME memory
            ic.deleteSurroundingText(1, 0)
            resetBackspaceSwipeAnchor()
            return
        }

        val selected = ic.getSelectedText(0)?.toString().orEmpty()
        if (selected.isNotEmpty() && backspaceSwipeAnchorEnd >= 0) {
            ic.commitText("", 1)
            editHistory.recordEdit(deletedText = selected, insertedText = "", isSensitiveField = false)
            hasSelection = false
            showQuickUndoPill = true
            syncHistoryFlags()
        } else {
            val before = ic.getTextBeforeCursor(160, 0)?.toString().orEmpty()
            val deleteLen = countCharsForTrailingWords(before, wordCount)
            if (deleteLen > 0) {
                val removed = before.takeLast(deleteLen)
                ic.deleteSurroundingText(deleteLen, 0)
                editHistory.recordEdit(deletedText = removed, insertedText = "", isSensitiveField = false)
                showQuickUndoPill = true
                syncHistoryFlags()
            }
        }
        resetBackspaceSwipeAnchor()
        (application as HydraBoardApplication).autocorrectEngine.clearUndo()
        refreshContextAndSuggestions()
    }

    private fun resetBackspaceSwipeAnchor() {
        backspaceSwipeAnchorEnd = -1
        backspaceSwipeSnapshotBefore = ""
    }

    private fun handlePanelCursorMove(direction: CursorDirection) {
        val ic = currentInputConnection ?: return
        val keyCode = when (direction) {
            CursorDirection.LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
            CursorDirection.RIGHT -> KeyEvent.KEYCODE_DPAD_RIGHT
            CursorDirection.UP -> KeyEvent.KEYCODE_DPAD_UP
            CursorDirection.DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
            CursorDirection.LINE_START -> KeyEvent.KEYCODE_MOVE_HOME
            CursorDirection.LINE_END -> KeyEvent.KEYCODE_MOVE_END
        }
        sendDpadKey(ic, keyCode, shiftHeld = isSelectionMode)
        if (isSelectionMode) {
            hasSelection = true
        } else {
            refreshSelectionState()
        }
        refreshContextAndSuggestions()
    }

    private fun handlePanelCut() {
        if (!hasSelection && !isSelectionMode) return
        val ic = currentInputConnection ?: return
        val selected = if (isSensitiveField) "" else ic.getSelectedText(0)?.toString().orEmpty()
        ic.performContextMenuAction(android.R.id.cut)
        if (selected.isNotEmpty()) {
            editHistory.recordEdit(deletedText = selected, insertedText = "", isSensitiveField = isSensitiveField)
            syncHistoryFlags()
        }
        isSelectionMode = false
        hasSelection = false
        refreshContextAndSuggestions()
    }

    private fun handlePanelPaste() {
        val ic = currentInputConnection ?: return
        val beforeLen = if (isSensitiveField) 0 else ic.getTextBeforeCursor(200, 0)?.length ?: 0
        val selected = if (isSensitiveField) "" else ic.getSelectedText(0)?.toString().orEmpty()
        ic.performContextMenuAction(android.R.id.paste)
        if (!isSensitiveField) {
            val after = ic.getTextBeforeCursor(200, 0)?.toString().orEmpty()
            val addedLen = (after.length - (beforeLen - selected.length)).coerceAtLeast(0)
            val pasted = if (addedLen > 0 && addedLen <= after.length) after.takeLast(addedLen) else ""
            if (pasted.isNotEmpty() || selected.isNotEmpty()) {
                editHistory.recordEdit(deletedText = selected, insertedText = pasted, isSensitiveField = false)
                syncHistoryFlags()
            }
        }
        isSelectionMode = false
        hasSelection = false
        refreshContextAndSuggestions()
    }

    private fun handlePanelUndo() {
        val ic = currentInputConnection ?: return
        val inverse = editHistory.popUndo() ?: return
        applyEditDelta(ic, inverse.deletedText, inverse.insertedText)
        syncHistoryFlags()
        refreshContextAndSuggestions()
    }

    private fun handlePanelRedo() {
        val ic = currentInputConnection ?: return
        val forward = editHistory.popRedo() ?: return
        applyEditDelta(ic, forward.deletedText, forward.insertedText)
        syncHistoryFlags()
        refreshContextAndSuggestions()
    }

    private fun applyEditDelta(ic: android.view.inputmethod.InputConnection, toDelete: String, toInsert: String) {
        if (toDelete.isNotEmpty()) {
            ic.deleteSurroundingText(toDelete.length, 0)
        }
        if (toInsert.isNotEmpty()) {
            ic.commitText(toInsert, 1)
        }
    }

    private fun handleEnter() {
        val ic = currentInputConnection ?: return
        lastSpaceTapMs = Long.MIN_VALUE
        showQuickUndoPill = false
        val editorInfo = currentInputEditorInfo
        val actionId = editorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
            ?: EditorInfo.IME_ACTION_NONE
        val isMultiLine = (editorInfo?.inputType?.and(InputType.TYPE_TEXT_FLAG_MULTI_LINE) ?: 0) != 0

        if (!isMultiLine && actionId != EditorInfo.IME_ACTION_NONE && actionId != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(actionId)
        } else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
        (application as HydraBoardApplication).autocorrectEngine.clearUndo()
        refreshContextAndSuggestions()
    }

    private fun applyAutoCapIfEligible(info: EditorInfo?) {
        if (!latestConfig.autoCapitalizeEnabled || isSensitiveField) return
        if (shiftState.activeModeId != ShiftModeRegistry.MODE_NORMAL) return
        if (isNoAutoCapInput(info)) return

        val before = currentInputConnection?.getTextBeforeCursor(8, 0)?.toString().orEmpty()
        if (shouldAutoCapitalize(before)) {
            shiftState = shiftController.enableSingleCapIfNormal()
        }
    }

    private fun refreshSelectionState() {
        if (isSensitiveField) {
            hasSelection = false
            return
        }
        val selected = currentInputConnection?.getSelectedText(0)
        hasSelection = !selected.isNullOrEmpty()
    }

    private fun refreshPrecedingText() {
        precedingText = if (isSensitiveField) {
            ""
        } else {
            currentInputConnection?.getTextBeforeCursor(4, 0) ?: ""
        }
    }

    private fun refreshContextAndSuggestions() {
        refreshPrecedingText()
        val app = application as HydraBoardApplication
        if (isSensitiveField) {
            currentSuggestions = emptyList()
            return
        }
        val before = currentInputConnection?.getTextBeforeCursor(64, 0)?.toString().orEmpty()
        val composing = extractTrailingWord(before)
        val previousWord = extractPreviousWord(before, composing)
        currentSuggestions = app.suggestionController.buildSuggestions(
            composingWord = composing,
            previousWord = previousWord,
            slotCount = latestConfig.suggestionSlotCount,
            emojiSuggestionEnabled = latestConfig.emojiSuggestionEnabled,
            autocorrectEnabled = latestConfig.autocorrectEnabled,
            isSensitiveField = isSensitiveField,
        )
    }

    private fun syncHistoryFlags() {
        canUndo = editHistory.canUndo
        canRedo = editHistory.canRedo
    }

    private fun sendDpadKey(
        ic: android.view.inputmethod.InputConnection,
        keyCode: Int,
        shiftHeld: Boolean,
    ) {
        val now = SystemClock.uptimeMillis()
        val meta = if (shiftHeld) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta))
    }

    companion object {
        private const val DOUBLE_SPACE_WINDOW_MS = 450L
        private val WORD_BOUNDARY_TRIGGERS = setOf(' ', '.', ',', '!', '?', ';', ':')

        private fun Char.isWordChar(): Boolean = isLetter() || this == '\'' || this == '\u2019'

        fun isPasswordInput(info: EditorInfo?): Boolean {
            val inputType = info?.inputType ?: return false
            val clazz = inputType and InputType.TYPE_MASK_CLASS
            val variation = inputType and InputType.TYPE_MASK_VARIATION
            return when (clazz) {
                InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
                else -> false
            }
        }

        fun isNoPersonalizedLearning(info: EditorInfo?): Boolean {
            val imeOptions = info?.imeOptions ?: return false
            return (imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        }

        fun isNoAutoCapInput(info: EditorInfo?): Boolean {
            val inputType = info?.inputType ?: return false
            val variation = inputType and InputType.TYPE_MASK_VARIATION
            return variation == InputType.TYPE_TEXT_VARIATION_URI ||
                variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
        }

        fun shouldAutoCapitalize(beforeCursor: String): Boolean {
            if (beforeCursor.isEmpty()) return true
            val trimmedEnd = beforeCursor.trimEnd(' ')
            if (trimmedEnd.isEmpty()) return true
            val endsWithSpace = beforeCursor.last() == ' '
            val lastNonSpace = trimmedEnd.last()
            return (endsWithSpace && lastNonSpace in setOf('.', '!', '?')) || lastNonSpace == '\n'
        }

        fun extractTrailingWord(beforeCursor: String): String {
            if (beforeCursor.isEmpty()) return ""
            var i = beforeCursor.length - 1
            while (i >= 0 && beforeCursor[i].isWordChar()) {
                i--
            }
            return beforeCursor.substring(i + 1).trim('\'', '\u2019')
        }

        fun extractPreviousWord(beforeCursor: String, currentWord: String): String {
            val withoutCurrent = if (currentWord.isNotEmpty() && beforeCursor.endsWith(currentWord)) {
                beforeCursor.dropLast(currentWord.length)
            } else {
                beforeCursor
            }
            var end = withoutCurrent.length - 1
            while (end >= 0 && !withoutCurrent[end].isWordChar()) {
                end--
            }
            if (end < 0) return ""
            var start = end
            while (start >= 0 && withoutCurrent[start].isWordChar()) {
                start--
            }
            return withoutCurrent.substring(start + 1, end + 1).trim('\'', '\u2019')
        }

        fun countCharsForTrailingWords(beforeCursor: String, wordCount: Int): Int {
            if (beforeCursor.isEmpty() || wordCount <= 0) return 0
            var idx = beforeCursor.length - 1
            var wordsDeleted = 0
            while (idx >= 0 && wordsDeleted < wordCount) {
                while (idx >= 0 && beforeCursor[idx].isWhitespace()) idx--
                if (idx < 0) break
                while (idx >= 0 && !beforeCursor[idx].isWhitespace()) idx--
                wordsDeleted++
            }
            return if (wordsDeleted == 0) 0 else beforeCursor.length - (idx + 1)
        }
    }
}
