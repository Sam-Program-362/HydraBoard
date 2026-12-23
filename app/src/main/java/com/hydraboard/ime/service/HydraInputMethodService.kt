package com.hydraboard.ime.service

import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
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
import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.model.KeyboardPageId
import com.hydraboard.ime.shift.ShiftModeController
import com.hydraboard.ime.shift.ShiftState
import com.hydraboard.ime.ui.keyboard.HydraKeyboardCallbacks
import com.hydraboard.ime.ui.keyboard.HydraKeyboardSurface
import com.hydraboard.ime.ui.theme.HydraBoardTheme

class HydraInputMethodService :
    InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private lateinit var shiftController: ShiftModeController
    private var shiftState by mutableStateOf(ShiftState())
    private var activePage by mutableStateOf(KeyboardPageId.QWERTY)
    private var precedingText by mutableStateOf<CharSequence>("")
    private var isSensitiveField: Boolean = false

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
                        ),
                    )
                }
            }
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        isSensitiveField = isPasswordInput(info)
        if (lifecycleRegistry.currentState != Lifecycle.State.RESUMED) {
            lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        }
        refreshPrecedingText()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        shiftState = shiftController.dismissModeMenu()
        precedingText = ""
        isSensitiveField = false
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }
    }

    override fun onDestroy() {
        precedingText = ""
        isSensitiveField = false
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        store.clear()
        super.onDestroy()
    }

    private fun handleCommitText(rawText: String) {
        val ic = currentInputConnection ?: return
        refreshPrecedingText()
        val transformed = shiftController.transformInput(rawText, precedingText)
        shiftState = shiftController.currentState()
        ic.commitText(transformed, 1)
        if (!isSensitiveField) {
            precedingText = (precedingText.toString() + transformed).takeLast(4)
        }
    }

    private fun handleBackspace() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
        refreshPrecedingText()
    }

    private fun handleEnter() {
        val ic = currentInputConnection ?: return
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
        refreshPrecedingText()
    }

    private fun refreshPrecedingText() {
        precedingText = if (isSensitiveField) {
            ""
        } else {
            currentInputConnection?.getTextBeforeCursor(4, 0) ?: ""
        }
    }

    companion object {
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
    }
}
