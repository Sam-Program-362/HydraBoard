package com.hydraboard.ime.shift

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Dynamic, extension-ready casing mode contract.
 * The 1.0s Shift Mode Menu scales its single-row width to the exact number of
 * registered modes in [ShiftModeRegistry] without requiring menu layout changes.
 * Extensions may supply custom [transformChar] and [displayUppercase] hooks.
 */
data class ShiftModeOption(
    val id: String,
    val shortLabel: String,
    val badgeLabel: String,
    val isBuiltIn: Boolean = true,
    val transformChar: ((rawText: String, precedingText: CharSequence) -> String)? = null,
    val displayUppercase: ((precedingText: CharSequence) -> Boolean)? = null,
)

class ShiftModeRegistry {
    private val modes = linkedMapOf<String, ShiftModeOption>()
    private val _modesFlow = MutableStateFlow<List<ShiftModeOption>>(emptyList())
    val modesFlow: StateFlow<List<ShiftModeOption>> = _modesFlow.asStateFlow()

    fun registerMode(option: ShiftModeOption) {
        modes[option.id] = option
        _modesFlow.value = modes.values.toList()
    }

    fun unregisterMode(id: String): Boolean {
        if (modes[id]?.isBuiltIn == true) return false
        val removed = modes.remove(id) != null
        if (removed) {
            _modesFlow.value = modes.values.toList()
        }
        return removed
    }

    fun findMode(id: String): ShiftModeOption? = modes[id]

    fun allModes(): List<ShiftModeOption> = modes.values.toList()

    companion object {
        const val MODE_NORMAL = "normal"
        const val MODE_SINGLE_CAP = "single_cap"
        const val MODE_CAPS_LOCK = "caps_lock"
        const val MODE_TITLE = "title_mode"

        fun withBuiltInDefaults(): ShiftModeRegistry = ShiftModeRegistry().apply {
            registerMode(ShiftModeOption(MODE_NORMAL, "Normal", "ab", isBuiltIn = true))
            registerMode(ShiftModeOption(MODE_CAPS_LOCK, "CAPS", "AB", isBuiltIn = true))
            registerMode(ShiftModeOption(MODE_TITLE, "Title", "Aa", isBuiltIn = true))
        }
    }
}

data class ShiftState(
    val activeModeId: String = ShiftModeRegistry.MODE_NORMAL,
    val isModeMenuOpen: Boolean = false,
) {
    val isCapsLock: Boolean get() = activeModeId == ShiftModeRegistry.MODE_CAPS_LOCK
    val isSingleCap: Boolean get() = activeModeId == ShiftModeRegistry.MODE_SINGLE_CAP
    val isTitleMode: Boolean get() = activeModeId == ShiftModeRegistry.MODE_TITLE

    fun shouldDisplayUppercaseKeys(
        precedingText: CharSequence = "",
        registry: ShiftModeRegistry? = null,
    ): Boolean = when (activeModeId) {
        ShiftModeRegistry.MODE_SINGLE_CAP,
        ShiftModeRegistry.MODE_CAPS_LOCK -> true
        ShiftModeRegistry.MODE_TITLE -> ShiftModeController.isWordStart(precedingText)
        else -> registry?.findMode(activeModeId)?.displayUppercase?.invoke(precedingText) ?: false
    }
}

/**
 * Pure state machine for HydraBoard's Shift key:
 * - Single tap: Normal <-> Single Cap; exits CAPS LOCK, Title Mode, or custom modes back to Normal.
 * - Double tap (within [doubleTapWindowMs]): enters CAPS LOCK (NEVER Title Mode).
 * - 1.0s hold ([HOLD_MENU_DURATION_MS]): opens the single-row dynamic Shift Mode Menu.
 */
class ShiftModeController(
    private val registry: ShiftModeRegistry = ShiftModeRegistry.withBuiltInDefaults(),
    private val doubleTapWindowMs: Long = 350L,
) {
    private var state: ShiftState = ShiftState()
    private var lastTapTimestampMs: Long = Long.MIN_VALUE

    fun currentState(): ShiftState = state

    fun availableMenuModes(): List<ShiftModeOption> = registry.allModes()

    /**
     * Programmatic auto-capitalization transition from Normal -> Single Cap without
     * polluting [lastTapTimestampMs] (preventing accidental double-tap CAPS LOCK)
     * or dismissing an open Shift Mode Menu.
     */
    fun enableSingleCapIfNormal(): ShiftState {
        if (state.activeModeId == ShiftModeRegistry.MODE_NORMAL && !state.isModeMenuOpen) {
            state = state.copy(activeModeId = ShiftModeRegistry.MODE_SINGLE_CAP)
        }
        return state
    }

    fun onShiftTap(nowMs: Long): ShiftState {
        if (state.isModeMenuOpen) {
            state = state.copy(isModeMenuOpen = false)
            return state
        }

        val isDoubleTap = lastTapTimestampMs != Long.MIN_VALUE &&
            (nowMs - lastTapTimestampMs) in 0..doubleTapWindowMs

        state = when {
            state.activeModeId != ShiftModeRegistry.MODE_NORMAL &&
                state.activeModeId != ShiftModeRegistry.MODE_SINGLE_CAP -> {
                lastTapTimestampMs = Long.MIN_VALUE
                state.copy(activeModeId = ShiftModeRegistry.MODE_NORMAL)
            }
            isDoubleTap && state.isSingleCap -> {
                lastTapTimestampMs = Long.MIN_VALUE
                state.copy(activeModeId = ShiftModeRegistry.MODE_CAPS_LOCK)
            }
            state.isSingleCap -> {
                lastTapTimestampMs = nowMs
                state.copy(activeModeId = ShiftModeRegistry.MODE_NORMAL)
            }
            else -> {
                lastTapTimestampMs = nowMs
                state.copy(activeModeId = ShiftModeRegistry.MODE_SINGLE_CAP)
            }
        }
        return state
    }

    fun onShiftHoldTriggered(): ShiftState {
        lastTapTimestampMs = Long.MIN_VALUE
        state = state.copy(isModeMenuOpen = true)
        return state
    }

    fun dismissModeMenu(): ShiftState {
        state = state.copy(isModeMenuOpen = false)
        return state
    }

    fun selectModeFromMenu(modeId: String): ShiftState {
        val valid = registry.findMode(modeId) != null
        state = if (valid) {
            ShiftState(activeModeId = modeId, isModeMenuOpen = false)
        } else {
            state.copy(isModeMenuOpen = false)
        }
        lastTapTimestampMs = Long.MIN_VALUE
        return state
    }

    fun transformInput(rawText: String, precedingText: CharSequence): String {
        if (rawText.isEmpty()) return rawText

        return when (state.activeModeId) {
            ShiftModeRegistry.MODE_CAPS_LOCK -> rawText.uppercase(Locale.getDefault())
            ShiftModeRegistry.MODE_SINGLE_CAP -> {
                val out = rawText.uppercase(Locale.getDefault())
                if (rawText.any { it.isLetter() }) {
                    state = state.copy(activeModeId = ShiftModeRegistry.MODE_NORMAL)
                }
                out
            }
            ShiftModeRegistry.MODE_TITLE -> {
                if (rawText.length == 1 && rawText[0].isLetter()) {
                    if (isWordStart(precedingText)) {
                        rawText.uppercase(Locale.getDefault())
                    } else {
                        rawText.lowercase(Locale.getDefault())
                    }
                } else {
                    rawText
                }
            }
            else -> {
                val custom = registry.findMode(state.activeModeId)?.transformChar
                custom?.invoke(rawText, precedingText) ?: rawText
            }
        }
    }

    companion object {
        const val HOLD_MENU_DURATION_MS: Long = 1000L

        private val WORD_BOUNDARY_PREFIXES = setOf('(', '[', '{', '"', '\'', '-', '/', '\n', '\t')

        fun isWordStart(precedingText: CharSequence): Boolean {
            if (precedingText.isEmpty()) return true
            val lastChar = precedingText.last()
            return lastChar.isWhitespace() || lastChar in WORD_BOUNDARY_PREFIXES
        }
    }
}
