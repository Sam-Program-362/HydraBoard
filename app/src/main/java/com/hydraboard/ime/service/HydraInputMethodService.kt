package com.hydraboard.ime.service

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import com.hydraboard.ime.voice.VoiceHandoffResult
import com.hydraboard.ime.voice.VoiceTypingHelper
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
import com.hydraboard.ime.clipboard.ClipboardInputMode
import com.hydraboard.ime.clipboard.ClipboardPolicy
import com.hydraboard.ime.clipboard.ClipboardRepository
import com.hydraboard.ime.clipboard.ClipboardSnapshot
import com.hydraboard.ime.clipboard.ClipboardStorageResult
import com.hydraboard.ime.clipboard.ClipboardTab
import com.hydraboard.ime.clipboard.PinnedClip
import com.hydraboard.ime.clipboard.RecentClip
import com.hydraboard.ime.editing.EditHistoryStack
import com.hydraboard.ime.emoji.EmojiRecentsStore
import com.hydraboard.ime.emoji.RichInputTab
import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.model.KeyboardPageId
import com.hydraboard.ime.model.KeyboardSurfaceMode
import com.hydraboard.ime.model.SuggestionItem
import com.hydraboard.ime.shift.ShiftModeController
import com.hydraboard.ime.shift.ShiftModeRegistry
import com.hydraboard.ime.shift.ShiftState
import com.hydraboard.ime.ui.clipboard.ClipboardPanelCallbacks
import com.hydraboard.ime.ui.editing.CursorDirection
import com.hydraboard.ime.ui.editing.TextEditingCallbacks
import com.hydraboard.ime.ui.keyboard.HydraKeyboardCallbacks
import com.hydraboard.ime.ui.keyboard.HydraKeyboardSurface
import com.hydraboard.ime.ui.settings.SettingsActivity
import com.hydraboard.ime.ui.theme.HydraBoardTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    private var toolbarExpanded by mutableStateOf(false)
    private var precedingText by mutableStateOf<CharSequence>("")
    private var currentSuggestions by mutableStateOf<List<SuggestionItem>>(emptyList())
    private var latestConfig: KeyboardGeometryConfig = KeyboardGeometryConfig()
    private var isSensitiveField: Boolean = false
    private var isNoLearningField: Boolean = false
    private var lastSpaceTapMs: Long = Long.MIN_VALUE

    // Manually backspaced/edited tokens skip spatial autocorrect on Space
    private var currentTokenManuallyEdited: Boolean = false
    private var lastInternalEditUptimeMs: Long = Long.MIN_VALUE

    // Off-main-thread conflated suggestion scoring
    private var suggestionJob: Job? = null
    private var suggestionGeneration: Long = 0L

    // Live-highlight Backspace swipe anchor state
    private var backspaceSwipeAnchorEnd: Int = -1
    private var backspaceSwipeSnapshotBefore: String = ""
    private var isApplyingBackspacePreview: Boolean = false

    // Phase 3 Split Recent vs. Pinned Clipboard UI state
    private var clipboardTab by mutableStateOf(ClipboardTab.RECENT)
    private var clipboardSearchQuery by mutableStateOf("")
    private var clipboardStorageError by mutableStateOf<String?>(null)
    private var clipboardInputMode by mutableStateOf<ClipboardInputMode>(ClipboardInputMode.None)
    private var clipboardInputBuffer by mutableStateOf("")
    private var dismissedQuickPasteClipId by mutableStateOf<String?>(null)

    // Phase 4B Emoji & Categorized :-) Kaomoji state
    private var emojiTab by mutableStateOf(RichInputTab.EMOJI)
    private var emojiSearchActive by mutableStateOf(false)
    private var emojiSearchBuffer by mutableStateOf("")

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
                val clipboardSnapshot by app.clipboardRepository.snapshot.collectAsState()

                val latestRecent = clipboardSnapshot.recent.firstOrNull()
                val quickPasteClip = if (
                    !isSensitiveField &&
                    !isNoLearningField &&
                    config.clipboardCaptureEnabled &&
                    latestRecent != null &&
                    latestRecent.id != dismissedQuickPasteClipId &&
                    (System.currentTimeMillis() - latestRecent.createdAtMs) in 0..ClipboardPolicy.QUICK_PASTE_CHIP_TTL_MS &&
                    extractTrailingWord(precedingText.toString()).isEmpty()
                ) {
                    latestRecent
                } else {
                    null
                }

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
                        clipboardSnapshot = if (isSensitiveField || isNoLearningField) ClipboardSnapshot() else clipboardSnapshot,
                        clipboardTab = clipboardTab,
                        clipboardSearchQuery = clipboardSearchQuery,
                        clipboardStorageError = clipboardStorageError,
                        clipboardInputMode = clipboardInputMode,
                        clipboardInputBuffer = clipboardInputBuffer,
                        quickPasteClip = quickPasteClip,
                        toolbarExpanded = toolbarExpanded,
                        emojiTab = emojiTab,
                        emojiSearchActive = emojiSearchActive,
                        emojiSearchQuery = emojiSearchBuffer,
                        recentEmojis = if (isSensitiveField || isNoLearningField) emptyList() else config.recentEmojis,
                        recentKaomojis = if (isSensitiveField || isNoLearningField) emptyList() else config.recentKaomojis,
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
                                toolbarExpanded = false
                            },
                            onUndo = ::handlePanelUndo,
                            onRedo = ::handlePanelRedo,
                            onOpenTextEditing = {
                                clipboardInputMode = ClipboardInputMode.None
                                clipboardInputBuffer = ""
                                emojiSearchActive = false
                                emojiSearchBuffer = ""
                                surfaceMode = KeyboardSurfaceMode.TEXT_EDITING
                                isSelectionMode = false
                                refreshSelectionState()
                            },
                            onOpenClipboard = {
                                clipboardInputMode = ClipboardInputMode.None
                                clipboardInputBuffer = ""
                                emojiSearchActive = false
                                emojiSearchBuffer = ""
                                clipboardStorageError = null
                                surfaceMode = KeyboardSurfaceMode.CLIPBOARD
                                serviceScope.launch {
                                    app.clipboardRepository.refresh()
                                }
                            },
                            onQuickPasteRecentClip = { clip ->
                                dismissedQuickPasteClipId = clip.id
                                commitPastedText(clip.text)
                            },
                            onDismissQuickPasteChip = {
                                dismissedQuickPasteClipId = latestRecent?.id
                            },
                            onPastePinnedFromSearch = { pin ->
                                clipboardInputMode = ClipboardInputMode.None
                                clipboardInputBuffer = ""
                                handlePastePinnedClip(pin)
                            },
                            onConfirmClipboardInput = ::confirmClipboardInput,
                            onCancelClipboardInput = ::cancelClipboardInput,
                            onOpenToolsDrawer = {
                                emojiSearchActive = false
                                emojiSearchBuffer = ""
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
                                emojiSearchActive = false
                                emojiSearchBuffer = ""
                                surfaceMode = KeyboardSurfaceMode.RESIZE_OVERLAY
                            },
                            onUpdateConfig = { transform ->
                                serviceScope.launch {
                                    app.settingsRepository.updateConfig(transform)
                                }
                            },
                            onToggleToolbarExpanded = {
                                toolbarExpanded = !toolbarExpanded
                            },
                            onOpenEmojiPanel = {
                                clipboardInputMode = ClipboardInputMode.None
                                clipboardInputBuffer = ""
                                emojiSearchActive = false
                                emojiSearchBuffer = ""
                                surfaceMode = KeyboardSurfaceMode.EMOJI
                            },
                            onSelectEmojiTab = { tab ->
                                emojiTab = tab
                            },
                            onInsertEmoji = ::handleInsertEmoji,
                            onInsertKaomoji = ::handleInsertKaomoji,
                            onStartEmojiSearch = {
                                clipboardInputMode = ClipboardInputMode.None
                                clipboardInputBuffer = ""
                                emojiSearchActive = true
                                emojiSearchBuffer = ""
                                surfaceMode = KeyboardSurfaceMode.KEYBOARD
                                activePage = KeyboardPageId.QWERTY
                            },
                            onCloseEmojiSearch = {
                                emojiSearchActive = false
                                emojiSearchBuffer = ""
                                surfaceMode = KeyboardSurfaceMode.EMOJI
                            },
                            onVoiceTap = {
                                val result = VoiceTypingHelper.handoffToSystemVoiceInput(
                                    context = this@HydraInputMethodService,
                                    service = this@HydraInputMethodService,
                                )
                                if (result is VoiceHandoffResult.Unavailable) {
                                    Toast.makeText(
                                        this@HydraInputMethodService,
                                        result.message,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                            onOneHandedToggle = {
                                serviceScope.launch {
                                    app.settingsRepository.updateConfig { it.copy(oneHandedMode = it.oneHandedMode.toggle()) }
                                }
                            },
                            onOneHandedSwap = {
                                serviceScope.launch {
                                    app.settingsRepository.updateConfig { it.copy(oneHandedMode = it.oneHandedMode.swap()) }
                                }
                            },
                            onOneHandedExpand = {
                                serviceScope.launch {
                                    app.settingsRepository.updateConfig {
                                        it.copy(oneHandedMode = com.hydraboard.ime.model.OneHandedMode.OFF)
                                    }
                                }
                            },
                            onOpenSettings = {
                                emojiSearchActive = false
                                emojiSearchBuffer = ""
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
                        clipboardCallbacks = ClipboardPanelCallbacks(
                            onBack = {
                                clipboardStorageError = null
                                surfaceMode = KeyboardSurfaceMode.KEYBOARD
                            },
                            onSelectTab = { tab ->
                                clipboardTab = tab
                                clipboardStorageError = null
                            },
                            onPasteRecent = { clip ->
                                dismissedQuickPasteClipId = clip.id
                                commitPastedText(clip.text)
                            },
                            onPinRecent = { clip ->
                                serviceScope.launch {
                                    when (val res = app.clipboardRepository.pinFromRecent(clip.id)) {
                                        is ClipboardStorageResult.Success -> clipboardStorageError = null
                                        is ClipboardStorageResult.StorageFull -> clipboardStorageError = res.message
                                        is ClipboardStorageResult.IoFailure -> clipboardStorageError = res.message
                                        is ClipboardStorageResult.InvalidInput -> clipboardStorageError = res.message
                                    }
                                }
                            },
                            onDeleteRecent = { clip ->
                                serviceScope.launch {
                                    app.clipboardRepository.deleteRecent(clip.id)
                                }
                            },
                            onClearAllRecent = {
                                serviceScope.launch {
                                    app.clipboardRepository.clearAllRecent()
                                }
                            },
                            onPinCurrentSystemClipboard = ::handlePinCurrentSystemClipboard,
                            onPastePinned = ::handlePastePinnedClip,
                            onStartEditPinTitle = { pin ->
                                clipboardStorageError = null
                                clipboardInputMode = ClipboardInputMode.EditPinTitle(pin.id)
                                clipboardInputBuffer = pin.title
                                surfaceMode = KeyboardSurfaceMode.KEYBOARD
                                activePage = KeyboardPageId.QWERTY
                            },
                            onMovePinToFolder = { pinId, folderId ->
                                serviceScope.launch {
                                    app.clipboardRepository.movePinToFolder(pinId, folderId)
                                }
                            },
                            onDeletePin = { pin ->
                                serviceScope.launch {
                                    app.clipboardRepository.deletePin(pin.id)
                                }
                            },
                            onStartSearchPins = {
                                clipboardStorageError = null
                                clipboardInputMode = ClipboardInputMode.SearchPins
                                clipboardInputBuffer = clipboardSearchQuery
                                surfaceMode = KeyboardSurfaceMode.KEYBOARD
                                activePage = KeyboardPageId.QWERTY
                            },
                            onClearSearch = {
                                clipboardSearchQuery = ""
                            },
                            onStartCreateFolder = {
                                clipboardStorageError = null
                                clipboardInputMode = ClipboardInputMode.CreateFolder
                                clipboardInputBuffer = ""
                                surfaceMode = KeyboardSurfaceMode.KEYBOARD
                                activePage = KeyboardPageId.QWERTY
                            },
                            onStartRenameFolder = { folder ->
                                clipboardStorageError = null
                                clipboardInputMode = ClipboardInputMode.RenameFolder(folder.id)
                                clipboardInputBuffer = folder.name
                                surfaceMode = KeyboardSurfaceMode.KEYBOARD
                                activePage = KeyboardPageId.QWERTY
                            },
                            onDeleteFolder = { folder ->
                                serviceScope.launch {
                                    app.clipboardRepository.deleteFolder(folder.id)
                                }
                            },
                            onToggleCaptureEnabled = {
                                serviceScope.launch {
                                    app.settingsRepository.updateConfig {
                                        it.copy(clipboardCaptureEnabled = !it.clipboardCaptureEnabled)
                                    }
                                }
                            },
                            onDismissStorageError = {
                                clipboardStorageError = null
                            },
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
        toolbarExpanded = false
        clipboardInputMode = ClipboardInputMode.None
        clipboardInputBuffer = ""
        clipboardStorageError = null
        emojiSearchActive = false
        emojiSearchBuffer = ""
        val app = application as HydraBoardApplication
        if (!isSensitiveField && !isNoLearningField && latestConfig.clipboardCaptureEnabled) {
            app.captureSystemPrimaryClip()
        }
        serviceScope.launch {
            app.clipboardRepository.refresh()
        }
        lastSpaceTapMs = Long.MIN_VALUE
        currentTokenManuallyEdited = false
        resetBackspaceSwipeAnchor()
        if (isSensitiveField || isNoLearningField || !restarting) {
            editHistory.clear()
            syncHistoryFlags()
            (application as HydraBoardApplication).autocorrectEngine.clearSession()
        }
        if (lifecycleRegistry.currentState != Lifecycle.State.RESUMED) {
            lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        }
        refreshSelectionState()
        val before = readBeforeCursor(64)
        refreshContextAndSuggestions(debounceMs = 0L, knownBeforeCursor = before)
        applyAutoCapIfEligible(info, knownBeforeCursor = before)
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

        if (isSensitiveField || isApplyingBackspacePreview) return

        val now = SystemClock.uptimeMillis()
        val isRecentInternalEdit = lastInternalEditUptimeMs != Long.MIN_VALUE &&
            (now - lastInternalEditUptimeMs) in 0..INTERNAL_EDIT_GRACE_MS
        val selectionMoved = oldSelStart != newSelStart || oldSelEnd != newSelEnd
        if (selectionMoved && !isRecentInternalEdit) {
            // User tapped elsewhere in the editor: clear stale per-token state & refresh context
            currentTokenManuallyEdited = false
            lastSpaceTapMs = Long.MIN_VALUE
            resetBackspaceSwipeAnchor()
            refreshContextAndSuggestions(debounceMs = 40L)
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        suggestionJob?.cancel()
        suggestionGeneration++
        shiftState = shiftController.dismissModeMenu()
        surfaceMode = KeyboardSurfaceMode.KEYBOARD
        isSelectionMode = false
        hasSelection = false
        showQuickUndoPill = false
        toolbarExpanded = false
        emojiSearchActive = false
        emojiSearchBuffer = ""
        precedingText = ""
        currentSuggestions = emptyList()
        isSensitiveField = false
        isNoLearningField = false
        lastSpaceTapMs = Long.MIN_VALUE
        currentTokenManuallyEdited = false
        lastInternalEditUptimeMs = Long.MIN_VALUE
        resetBackspaceSwipeAnchor()
        editHistory.clear()
        syncHistoryFlags()
        (application as HydraBoardApplication).autocorrectEngine.clearSession()
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }
    }

    override fun onDestroy() {
        suggestionJob?.cancel()
        precedingText = ""
        currentSuggestions = emptyList()
        isSensitiveField = false
        isNoLearningField = false
        showQuickUndoPill = false
        toolbarExpanded = false
        currentTokenManuallyEdited = false
        clipboardInputMode = ClipboardInputMode.None
        clipboardInputBuffer = ""
        clipboardStorageError = null
        emojiSearchActive = false
        emojiSearchBuffer = ""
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
        if (clipboardInputMode != ClipboardInputMode.None) {
            val transformed = shiftController.transformInput(rawText, clipboardInputBuffer.takeLast(4))
            shiftState = shiftController.currentState()
            val maxLen = when (clipboardInputMode) {
                ClipboardInputMode.CreateFolder, is ClipboardInputMode.RenameFolder -> ClipboardPolicy.MAX_FOLDER_NAME_CHARS
                else -> ClipboardPolicy.MAX_TITLE_CHARS
            }
            clipboardInputBuffer = ClipboardRepository.safeTakeCodeUnits(clipboardInputBuffer + transformed, maxLen)
            return
        }
        if (emojiSearchActive) {
            val transformed = shiftController.transformInput(rawText, emojiSearchBuffer.takeLast(4))
            shiftState = shiftController.currentState()
            emojiSearchBuffer = ClipboardRepository.safeTakeCodeUnits(emojiSearchBuffer + transformed, 40)
            return
        }
        val ic = currentInputConnection ?: return
        val app = application as HydraBoardApplication
        val nowMs = SystemClock.uptimeMillis()
        lastInternalEditUptimeMs = nowMs
        showQuickUndoPill = false
        toolbarExpanded = false

        // Double-space period: two quick spaces after a word -> ". "
        if (rawText == " " && latestConfig.doubleSpacePeriodEnabled && !isSensitiveField) {
            val isQuickDoubleSpace = lastSpaceTapMs != Long.MIN_VALUE &&
                (nowMs - lastSpaceTapMs) in 0..DOUBLE_SPACE_WINDOW_MS
            if (isQuickDoubleSpace) {
                val before = ic.getTextBeforeCursor(4, 0)?.toString().orEmpty()
                if (before.endsWith(" ") && before.length >= 2 && before[before.length - 2].isLetterOrDigit()) {
                    ic.deleteSurroundingText(1, 0)
                    ic.commitText(". ", 1)
                    editHistory.recordEdit(deletedText = " ", insertedText = ". ", isSensitiveField = false)
                    syncHistoryFlags()
                    lastSpaceTapMs = Long.MIN_VALUE
                    currentTokenManuallyEdited = false
                    val afterBefore = readBeforeCursor(64)
                    refreshContextAndSuggestions(debounceMs = 0L, knownBeforeCursor = afterBefore)
                    applyAutoCapIfEligible(currentInputEditorInfo, knownBeforeCursor = afterBefore)
                    return
                }
            }
            lastSpaceTapMs = nowMs
        } else {
            lastSpaceTapMs = Long.MIN_VALUE
        }

        val isWordBoundary = rawText.length == 1 && rawText[0] in WORD_BOUNDARY_TRIGGERS
        if (isWordBoundary && !isSensitiveField) {
            val beforeCursor = ic.getTextBeforeCursor(48, 0)?.toString().orEmpty()
            val currentWord = extractTrailingWord(beforeCursor)
            val wasManuallyEdited = currentTokenManuallyEdited
            currentTokenManuallyEdited = false

            if (currentWord.isNotEmpty()) {
                if (wasManuallyEdited) {
                    app.autocorrectEngine.suppressWord(currentWord)
                }
                val correction = app.autocorrectEngine.bestCorrection(
                    rawWord = currentWord,
                    autocorrectEnabled = latestConfig.autocorrectEnabled && !wasManuallyEdited,
                )
                if (correction != null && correction != currentWord) {
                    ic.deleteSurroundingText(currentWord.length, 0)
                    ic.commitText(correction + rawText, 1)
                    editHistory.recordEdit(
                        deletedText = currentWord,
                        insertedText = correction + rawText,
                        isSensitiveField = false,
                    )
                    syncHistoryFlags()
                    app.dictionaryEngine.recordLearnedWord(
                        word = correction,
                        isSensitiveField = isNoLearningField,
                        learningEnabled = latestConfig.learnTypedWordsEnabled,
                    )
                    val afterBefore = (beforeCursor.dropLast(currentWord.length) + correction + rawText).takeLast(64)
                    refreshContextAndSuggestions(debounceMs = 0L, knownBeforeCursor = afterBefore)
                    if (rawText == " " || rawText in SENTENCE_END_PUNCTUATION) {
                        applyAutoCapIfEligible(currentInputEditorInfo, knownBeforeCursor = afterBefore)
                    }
                    return
                } else {
                    app.dictionaryEngine.recordLearnedWord(
                        word = currentWord,
                        isSensitiveField = isNoLearningField,
                        learningEnabled = latestConfig.learnTypedWordsEnabled,
                    )
                }
            }

            val transformed = shiftController.transformInput(rawText, beforeCursor.takeLast(4))
            shiftState = shiftController.currentState()
            ic.commitText(transformed, 1)
            editHistory.recordEdit(deletedText = "", insertedText = transformed, isSensitiveField = false)
            syncHistoryFlags()

            val afterBefore = (beforeCursor + transformed).takeLast(64)
            refreshContextAndSuggestions(debounceMs = 0L, knownBeforeCursor = afterBefore)
            if (rawText == " " || transformed.endsWith(". ") || transformed.endsWith("! ") || transformed.endsWith("? ")) {
                applyAutoCapIfEligible(currentInputEditorInfo, knownBeforeCursor = afterBefore)
            }
            return
        }

        // Fast path for regular letter/symbol keystrokes: 0 extra Binder IPCs before commitText
        val transformed = shiftController.transformInput(rawText, precedingText)
        shiftState = shiftController.currentState()
        ic.commitText(transformed, 1)
        editHistory.recordEdit(deletedText = "", insertedText = transformed, isSensitiveField = isSensitiveField)
        syncHistoryFlags()

        if (!isSensitiveField) {
            val afterBefore = readBeforeCursor(64)
            refreshContextAndSuggestions(debounceMs = TYPING_SUGGESTION_DEBOUNCE_MS, knownBeforeCursor = afterBefore)
        }
    }

    private fun handleSuggestionTap(item: SuggestionItem) {
        if (clipboardInputMode != ClipboardInputMode.None || emojiSearchActive) return
        val ic = currentInputConnection ?: return
        val app = application as HydraBoardApplication
        lastInternalEditUptimeMs = SystemClock.uptimeMillis()
        lastSpaceTapMs = Long.MIN_VALUE
        showQuickUndoPill = false
        toolbarExpanded = false
        currentTokenManuallyEdited = false

        val before = if (isSensitiveField) "" else ic.getTextBeforeCursor(48, 0)?.toString().orEmpty()
        val composing = extractTrailingWord(before)
        val exactEmoji = if (item.isEmoji && composing.isNotEmpty()) {
            app.dictionaryEngine.lookupExactEmoji(composing)
        } else {
            null
        }
        val edit = resolveSuggestionTapEdit(
            beforeCursor = before,
            item = item,
            exactEmojiForComposing = exactEmoji,
        )
        if (edit.deleteCount > 0) {
            ic.deleteSurroundingText(edit.deleteCount, 0)
        }
        ic.commitText(edit.insertedText, 1)
        editHistory.recordEdit(
            deletedText = edit.deletedText,
            insertedText = edit.insertedText,
            isSensitiveField = isSensitiveField,
        )
        syncHistoryFlags()

        if (!item.isEmoji) {
            app.dictionaryEngine.recordLearnedWord(
                word = item.text,
                isSensitiveField = isNoLearningField,
                learningEnabled = latestConfig.learnTypedWordsEnabled,
            )
        }
        val afterBefore = if (isSensitiveField) {
            ""
        } else {
            (before.dropLast(edit.deleteCount) + edit.insertedText).takeLast(64)
        }
        refreshContextAndSuggestions(debounceMs = 0L, knownBeforeCursor = afterBefore)
    }

    private fun handleBackspace() {
        if (clipboardInputMode != ClipboardInputMode.None) {
            if (clipboardInputBuffer.isNotEmpty()) {
                val len = lastGraphemeClusterLength(clipboardInputBuffer).coerceAtLeast(1)
                clipboardInputBuffer = clipboardInputBuffer.dropLast(len)
            }
            return
        }
        if (emojiSearchActive) {
            if (emojiSearchBuffer.isNotEmpty()) {
                val len = lastGraphemeClusterLength(emojiSearchBuffer).coerceAtLeast(1)
                emojiSearchBuffer = emojiSearchBuffer.dropLast(len)
            }
            return
        }
        val ic = currentInputConnection ?: return
        lastInternalEditUptimeMs = SystemClock.uptimeMillis()
        lastSpaceTapMs = Long.MIN_VALUE
        showQuickUndoPill = false
        toolbarExpanded = false

        if (isSensitiveField) {
            // Dispatch KEYCODE_DEL so password fields delete active selection or last char without IME reading text
            val now = SystemClock.uptimeMillis()
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL, 0))
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL, 0))
            syncHistoryFlags()
            return
        }

        val selected = ic.getSelectedText(0)?.toString().orEmpty()
        if (selected.isNotEmpty()) {
            ic.commitText("", 1)
            editHistory.recordEdit(deletedText = selected, insertedText = "", isSensitiveField = false)
            hasSelection = false
            val afterBefore = readBeforeCursor(64)
            currentTokenManuallyEdited = extractTrailingWord(afterBefore).isNotEmpty()
            syncHistoryFlags()
            refreshContextAndSuggestions(debounceMs = 0L, knownBeforeCursor = afterBefore)
            return
        }

        val before = ic.getTextBeforeCursor(64, 0)?.toString().orEmpty()
        val deleteLen = lastGraphemeClusterLength(before).coerceAtLeast(1)
        val deletedText = if (before.length >= deleteLen) before.takeLast(deleteLen) else before
        ic.deleteSurroundingText(deleteLen, 0)
        editHistory.recordEdit(deletedText = deletedText, insertedText = "", isSensitiveField = false)
        syncHistoryFlags()

        val afterBefore = if (before.length >= deleteLen) before.dropLast(deleteLen) else ""
        currentTokenManuallyEdited = extractTrailingWord(afterBefore).isNotEmpty()
        refreshContextAndSuggestions(debounceMs = TYPING_SUGGESTION_DEBOUNCE_MS, knownBeforeCursor = afterBefore)
    }

    private fun handleSpacebarCursorMove(delta: Int) {
        if (clipboardInputMode != ClipboardInputMode.None || emojiSearchActive) return
        val ic = currentInputConnection ?: return
        lastInternalEditUptimeMs = SystemClock.uptimeMillis()
        lastSpaceTapMs = Long.MIN_VALUE
        showQuickUndoPill = false
        toolbarExpanded = false
        val keyCode = if (delta > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        sendDpadKey(ic, keyCode, shiftHeld = false)
        refreshContextAndSuggestions(debounceMs = 40L)
    }

    private fun handleBackspaceSwipePreview(wordCount: Int) {
        if (clipboardInputMode != ClipboardInputMode.None || emojiSearchActive) {
            resetBackspaceSwipeAnchor()
            return
        }
        val ic = currentInputConnection ?: return
        if (isSensitiveField) return

        if (backspaceSwipeAnchorEnd < 0) {
            val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
            if (extracted != null && extracted.selectionEnd >= 0) {
                backspaceSwipeAnchorEnd = extracted.selectionEnd
                val full = extracted.text?.toString().orEmpty()
                val relEnd = (extracted.selectionEnd - extracted.startOffset).coerceIn(0, full.length)
                val start = (relEnd - 200).coerceAtLeast(0)
                backspaceSwipeSnapshotBefore = full.substring(start, relEnd)
            } else {
                backspaceSwipeSnapshotBefore = ic.getTextBeforeCursor(200, 0)?.toString().orEmpty()
                backspaceSwipeAnchorEnd = -1
            }
        }

        if (backspaceSwipeAnchorEnd < 0) return

        isApplyingBackspacePreview = true
        try {
            if (wordCount <= 0) {
                ic.setSelection(backspaceSwipeAnchorEnd, backspaceSwipeAnchorEnd)
                hasSelection = false
                return
            }

            val selectLen = countCharsForTrailingWords(backspaceSwipeSnapshotBefore, wordCount)
            val selStart = (backspaceSwipeAnchorEnd - selectLen).coerceAtLeast(0)
            ic.setSelection(selStart, backspaceSwipeAnchorEnd)
            hasSelection = selStart != backspaceSwipeAnchorEnd
        } finally {
            isApplyingBackspacePreview = false
        }
    }

    private fun handleBackspaceSwipeDeleteWords(wordCount: Int) {
        if (clipboardInputMode != ClipboardInputMode.None || emojiSearchActive) {
            resetBackspaceSwipeAnchor()
            return
        }
        toolbarExpanded = false
        val ic = currentInputConnection ?: return
        lastInternalEditUptimeMs = SystemClock.uptimeMillis()
        lastSpaceTapMs = Long.MIN_VALUE
        currentTokenManuallyEdited = false
        if (wordCount <= 0) {
            resetBackspaceSwipeAnchor()
            return
        }
        if (isSensitiveField) {
            val now = SystemClock.uptimeMillis()
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL, 0))
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL, 0))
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
        refreshContextAndSuggestions(debounceMs = 0L)
    }

    private fun resetBackspaceSwipeAnchor() {
        backspaceSwipeAnchorEnd = -1
        backspaceSwipeSnapshotBefore = ""
    }

    private fun handlePanelCursorMove(direction: CursorDirection) {
        val ic = currentInputConnection ?: return
        lastInternalEditUptimeMs = SystemClock.uptimeMillis()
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
        refreshContextAndSuggestions(debounceMs = 40L)
    }

    private fun handlePanelCut() {
        if (!hasSelection && !isSelectionMode) return
        val ic = currentInputConnection ?: return
        lastInternalEditUptimeMs = SystemClock.uptimeMillis()
        val selected = if (isSensitiveField) "" else ic.getSelectedText(0)?.toString().orEmpty()
        ic.performContextMenuAction(android.R.id.cut)
        if (selected.isNotEmpty()) {
            editHistory.recordEdit(deletedText = selected, insertedText = "", isSensitiveField = isSensitiveField)
            syncHistoryFlags()
        }
        isSelectionMode = false
        hasSelection = false
        refreshContextAndSuggestions(debounceMs = 0L)
    }

    private fun handlePanelPaste() {
        val ic = currentInputConnection ?: return
        lastInternalEditUptimeMs = SystemClock.uptimeMillis()
        val beforeLen = if (isSensitiveField) 0 else ic.getTextBeforeCursor(200, 0)?.length ?: 0
        val selected = if (isSensitiveField) "" else ic.getSelectedText(0)?.toString().orEmpty()
        ic.performContextMenuAction(android.R.id.paste)
        if (!isSensitiveField && beforeLen < 200) {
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
        refreshContextAndSuggestions(debounceMs = 0L)
    }

    private fun handlePanelUndo() {
        val ic = currentInputConnection ?: return
        val inverse = editHistory.popUndo() ?: return
        lastInternalEditUptimeMs = SystemClock.uptimeMillis()
        applyEditDelta(ic, inverse.deletedText, inverse.insertedText)
        syncHistoryFlags()
        refreshContextAndSuggestions(debounceMs = 0L)
    }

    private fun handlePanelRedo() {
        val ic = currentInputConnection ?: return
        val forward = editHistory.popRedo() ?: return
        lastInternalEditUptimeMs = SystemClock.uptimeMillis()
        applyEditDelta(ic, forward.deletedText, forward.insertedText)
        syncHistoryFlags()
        refreshContextAndSuggestions(debounceMs = 0L)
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
        if (clipboardInputMode != ClipboardInputMode.None) {
            confirmClipboardInput()
            return
        }
        if (emojiSearchActive) {
            emojiSearchActive = false
            emojiSearchBuffer = ""
            surfaceMode = KeyboardSurfaceMode.EMOJI
            return
        }
        val ic = currentInputConnection ?: return
        lastInternalEditUptimeMs = SystemClock.uptimeMillis()
        lastSpaceTapMs = Long.MIN_VALUE
        showQuickUndoPill = false
        toolbarExpanded = false
        currentTokenManuallyEdited = false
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
        refreshContextAndSuggestions(debounceMs = 0L)
    }

    private fun handleInsertEmoji(emoji: String) {
        if (emoji.isEmpty()) return
        val ic = currentInputConnection ?: return
        val app = application as HydraBoardApplication
        lastInternalEditUptimeMs = SystemClock.uptimeMillis()
        lastSpaceTapMs = Long.MIN_VALUE
        showQuickUndoPill = false
        toolbarExpanded = false
        currentTokenManuallyEdited = false
        ic.commitText(emoji, 1)
        editHistory.recordEdit(deletedText = "", insertedText = emoji, isSensitiveField = isSensitiveField)
        syncHistoryFlags()
        if (!isSensitiveField && !isNoLearningField) {
            serviceScope.launch {
                app.settingsRepository.updateConfig { cfg ->
                    cfg.copy(recentEmojis = EmojiRecentsStore.recordRecent(cfg.recentEmojis, emoji))
                }
            }
        }
        if (!isSensitiveField) {
            refreshContextAndSuggestions(debounceMs = 0L)
        }
    }

    private fun handleInsertKaomoji(kaomoji: String) {
        if (kaomoji.isEmpty()) return
        val ic = currentInputConnection ?: return
        val app = application as HydraBoardApplication
        lastInternalEditUptimeMs = SystemClock.uptimeMillis()
        lastSpaceTapMs = Long.MIN_VALUE
        showQuickUndoPill = false
        toolbarExpanded = false
        currentTokenManuallyEdited = false
        ic.commitText(kaomoji, 1)
        editHistory.recordEdit(deletedText = "", insertedText = kaomoji, isSensitiveField = isSensitiveField)
        syncHistoryFlags()
        if (!isSensitiveField && !isNoLearningField) {
            serviceScope.launch {
                app.settingsRepository.updateConfig { cfg ->
                    cfg.copy(recentKaomojis = EmojiRecentsStore.recordRecent(cfg.recentKaomojis, kaomoji))
                }
            }
        }
        if (!isSensitiveField) {
            refreshContextAndSuggestions(debounceMs = 0L)
        }
    }

    private fun commitPastedText(text: String) {
        if (text.isEmpty()) return
        val ic = currentInputConnection ?: return
        lastInternalEditUptimeMs = SystemClock.uptimeMillis()
        lastSpaceTapMs = Long.MIN_VALUE
        showQuickUndoPill = false
        toolbarExpanded = false
        currentTokenManuallyEdited = false

        val selected = if (isSensitiveField) "" else ic.getSelectedText(0)?.toString().orEmpty()
        if (text.length <= PASTE_BINDER_CHUNK_CHARS) {
            ic.commitText(text, 1)
        } else {
            // Chunk large file-backed payloads to stay safely under Android's ~1 MB Binder limit
            ic.beginBatchEdit()
            try {
                var offset = 0
                while (offset < text.length) {
                    var end = (offset + PASTE_BINDER_CHUNK_CHARS).coerceAtMost(text.length)
                    if (end < text.length && Character.isHighSurrogate(text[end - 1])) {
                        end -= 1
                    }
                    if (end <= offset) end = (offset + 1).coerceAtMost(text.length)
                    ic.commitText(text.substring(offset, end), 1)
                    offset = end
                }
            } finally {
                ic.endBatchEdit()
            }
        }
        if (!isSensitiveField && text.length <= MAX_UNDO_PASTE_RECORD_CHARS) {
            editHistory.recordEdit(deletedText = selected, insertedText = text, isSensitiveField = false)
            syncHistoryFlags()
        }
        hasSelection = false
        isSelectionMode = false
        refreshContextAndSuggestions(debounceMs = 0L)
    }

    private fun handlePastePinnedClip(pin: PinnedClip) {
        val app = application as HydraBoardApplication
        serviceScope.launch {
            when (val res = app.clipboardRepository.loadPinnedPayload(pin.id)) {
                is ClipboardStorageResult.Success -> {
                    clipboardStorageError = null
                    commitPastedText(res.value)
                }
                is ClipboardStorageResult.StorageFull -> clipboardStorageError = res.message
                is ClipboardStorageResult.IoFailure -> clipboardStorageError = res.message
                is ClipboardStorageResult.InvalidInput -> clipboardStorageError = res.message
            }
        }
    }

    private fun handlePinCurrentSystemClipboard() {
        val app = application as HydraBoardApplication
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val desc = cm?.primaryClipDescription
        if (ClipboardRepository.isSensitiveClip(desc)) {
            clipboardStorageError = "Sensitive password clips cannot be pinned."
            return
        }
        val clip = try {
            cm?.primaryClip
        } catch (_: SecurityException) {
            null
        }
        val text = if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        } else {
            ""
        }
        if (text.isBlank()) {
            clipboardStorageError = "System clipboard is empty."
            return
        }
        serviceScope.launch {
            when (val res = app.clipboardRepository.pinText(text)) {
                is ClipboardStorageResult.Success -> {
                    clipboardStorageError = null
                    clipboardTab = ClipboardTab.PINNED
                }
                is ClipboardStorageResult.StorageFull -> clipboardStorageError = res.message
                is ClipboardStorageResult.IoFailure -> clipboardStorageError = res.message
                is ClipboardStorageResult.InvalidInput -> clipboardStorageError = res.message
            }
        }
    }

    private fun confirmClipboardInput() {
        val app = application as HydraBoardApplication
        val mode = clipboardInputMode
        val buffer = clipboardInputBuffer
        clipboardInputMode = ClipboardInputMode.None
        clipboardInputBuffer = ""
        when (mode) {
            ClipboardInputMode.SearchPins -> {
                clipboardSearchQuery = buffer.trim()
                surfaceMode = KeyboardSurfaceMode.CLIPBOARD
            }
            is ClipboardInputMode.EditPinTitle -> {
                surfaceMode = KeyboardSurfaceMode.CLIPBOARD
                serviceScope.launch {
                    app.clipboardRepository.updatePinTitle(mode.pinId, buffer)
                }
            }
            ClipboardInputMode.CreateFolder -> {
                clipboardTab = ClipboardTab.ORGANISED
                surfaceMode = KeyboardSurfaceMode.CLIPBOARD
                if (buffer.isNotBlank()) {
                    serviceScope.launch {
                        when (val res = app.clipboardRepository.createFolder(buffer)) {
                            is ClipboardStorageResult.Success -> clipboardStorageError = null
                            is ClipboardStorageResult.StorageFull -> clipboardStorageError = res.message
                            is ClipboardStorageResult.IoFailure -> clipboardStorageError = res.message
                            is ClipboardStorageResult.InvalidInput -> clipboardStorageError = res.message
                        }
                    }
                }
            }
            is ClipboardInputMode.RenameFolder -> {
                surfaceMode = KeyboardSurfaceMode.CLIPBOARD
                if (buffer.isNotBlank()) {
                    serviceScope.launch {
                        app.clipboardRepository.renameFolder(mode.folderId, buffer)
                    }
                }
            }
            ClipboardInputMode.None -> Unit
        }
    }

    private fun cancelClipboardInput() {
        clipboardInputMode = ClipboardInputMode.None
        clipboardInputBuffer = ""
        surfaceMode = KeyboardSurfaceMode.CLIPBOARD
    }

    private fun applyAutoCapIfEligible(info: EditorInfo?, knownBeforeCursor: String? = null) {
        if (!latestConfig.autoCapitalizeEnabled || isSensitiveField) return
        if (shiftState.activeModeId != ShiftModeRegistry.MODE_NORMAL) return
        if (isNoAutoCapInput(info)) return

        val before = knownBeforeCursor ?: readBeforeCursor(8)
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

    private fun readBeforeCursor(length: Int): String {
        if (isSensitiveField) return ""
        return currentInputConnection?.getTextBeforeCursor(length, 0)?.toString().orEmpty()
    }

    private fun refreshContextAndSuggestions(
        debounceMs: Long = 0L,
        knownBeforeCursor: String? = null,
    ) {
        val app = application as HydraBoardApplication
        if (isSensitiveField) {
            suggestionJob?.cancel()
            suggestionGeneration++
            precedingText = ""
            currentSuggestions = emptyList()
            return
        }

        val before = knownBeforeCursor ?: readBeforeCursor(64)
        precedingText = before.takeLast(4)
        val composing = extractTrailingWord(before)
        val previousWord = extractPreviousWord(before, composing)
        val slotCount = latestConfig.suggestionSlotCount
        val emojiEnabled = latestConfig.emojiSuggestionEnabled
        val autocorrectEnabled = latestConfig.autocorrectEnabled && !currentTokenManuallyEdited
        val gen = ++suggestionGeneration

        suggestionJob?.cancel()
        suggestionJob = serviceScope.launch(Dispatchers.Default) {
            if (debounceMs > 0L && composing.isNotEmpty()) {
                delay(debounceMs)
            }
            val built = app.suggestionController.buildSuggestions(
                composingWord = composing,
                previousWord = previousWord,
                slotCount = slotCount,
                emojiSuggestionEnabled = emojiEnabled,
                autocorrectEnabled = autocorrectEnabled,
                isSensitiveField = false,
            )
            withContext(Dispatchers.Main.immediate) {
                if (gen == suggestionGeneration && !isSensitiveField) {
                    currentSuggestions = built
                }
            }
        }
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
        private const val TYPING_SUGGESTION_DEBOUNCE_MS = 18L
        private const val INTERNAL_EDIT_GRACE_MS = 120L
        private const val MAX_UNDO_PASTE_RECORD_CHARS = 4096
        private const val PASTE_BINDER_CHUNK_CHARS = 32_768
        private val WORD_BOUNDARY_TRIGGERS = setOf(' ', '.', ',', '!', '?', ';', ':')
        private val SENTENCE_END_PUNCTUATION = setOf(".", "!", "?")

        private fun Char.isWordChar(): Boolean = isLetter() || this == '\'' || this == '\u2019'

        /**
         * Returns the exact UTF-16 code-unit length of the trailing grapheme cluster in [beforeCursor]
         * so a single Backspace cleanly deletes surrogate-pair emojis, skin-tone modifiers, flags,
         * variation selectors, combining accents, and ZWJ sequences without leaving broken surrogates.
         */
        private fun isClusterTrailingExtend(cp: Int): Boolean {
            if (cp == 0xFE0F || cp == 0xFE0E || cp == 0x20E3) return true
            if (cp in 0x1F3FB..0x1F3FF) return true // Fitzpatrick skin-tone modifiers
            if (cp in 0xE0020..0xE007F) return true // Emoji tag sequences
            val type = Character.getType(cp)
            return type == Character.NON_SPACING_MARK.toInt() ||
                type == Character.ENCLOSING_MARK.toInt() ||
                type == Character.COMBINING_SPACING_MARK.toInt()
        }

        private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

        fun lastGraphemeClusterLength(beforeCursor: String): Int {
            if (beforeCursor.isEmpty()) return 0
            val end = beforeCursor.length
            var idx = end

            fun stepBackOneAtom(): Boolean {
                if (idx <= 0) return false
                // Step over any trailing combining marks, variation selectors, skin tones, keycaps, or tags
                while (idx > 0) {
                    val cp = Character.codePointBefore(beforeCursor, idx)
                    if (isClusterTrailingExtend(cp)) {
                        idx -= Character.charCount(cp)
                    } else {
                        break
                    }
                }
                if (idx <= 0) return true
                // Step over the base code point
                val baseCp = Character.codePointBefore(beforeCursor, idx)
                idx -= Character.charCount(baseCp)

                // Handle Regional Indicator flag pairs (e.g. 🇮🇳 = two consecutive RIs)
                if (isRegionalIndicator(baseCp) && idx > 0) {
                    var riCount = 1
                    var scan = idx
                    while (scan > 0) {
                        val prevCp = Character.codePointBefore(beforeCursor, scan)
                        if (isRegionalIndicator(prevCp)) {
                            riCount++
                            scan -= Character.charCount(prevCp)
                        } else {
                            break
                        }
                    }
                    if (riCount % 2 == 0) {
                        val pairCp = Character.codePointBefore(beforeCursor, idx)
                        idx -= Character.charCount(pairCp)
                    }
                }
                return true
            }

            stepBackOneAtom()

            // Join preceding ZWJ (U+200D) emoji sequences (e.g. 👨‍👩‍👧‍👦)
            while (idx > 0 && Character.codePointBefore(beforeCursor, idx) == 0x200D) {
                idx -= 1 // step over ZWJ
                if (!stepBackOneAtom()) break
            }

            return (end - idx).coerceIn(1, beforeCursor.length)
        }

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

        data class SuggestionTapEdit(
            val deleteCount: Int,
            val deletedText: String,
            val insertedText: String,
        )

        fun resolveSuggestionTapEdit(
            beforeCursor: String,
            item: SuggestionItem,
            exactEmojiForComposing: String?,
        ): SuggestionTapEdit {
            val composing = extractTrailingWord(beforeCursor)
            if (item.isEmoji) {
                val shouldReplace = item.replacesComposingWord &&
                    composing.isNotEmpty() &&
                    beforeCursor.endsWith(composing) &&
                    exactEmojiForComposing == item.text
                return if (shouldReplace) {
                    SuggestionTapEdit(
                        deleteCount = composing.length,
                        deletedText = composing,
                        insertedText = "${item.text} ",
                    )
                } else {
                    val needsLeadingSpace = beforeCursor.isNotEmpty() && !beforeCursor.last().isWhitespace()
                    val insertion = if (needsLeadingSpace) " ${item.text} " else "${item.text} "
                    SuggestionTapEdit(
                        deleteCount = 0,
                        deletedText = "",
                        insertedText = insertion,
                    )
                }
            }
            return SuggestionTapEdit(
                deleteCount = composing.length,
                deletedText = composing,
                insertedText = "${item.text} ",
            )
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
