package com.hydraboard.ime.shift

import java.util.Locale

/**
 * Dynamic, extension-ready casing mode contract.
 * The 1.3s Shift Mode Menu scales its single-row width to the exact number of
 * registered modes in [ShiftModeRegistry] without requiring menu layout changes.
 */
data class ShiftModeOption(
    val id: String,
    val shortLabel: String,
    val badgeLabel: String,
    val isBuiltIn: Boolean = true,
)

class ShiftModeRegistry {
    private val modes = linkedMapOf<String, ShiftModeOption>()

    fun registerMode(option: ShiftModeOption) {
        modes[option.id] = option
    }

    fun unregisterMode(id: String): Boolean {
        if (modes[id]?.isBuiltIn == true) return false
        return modes.remove(id) != null
    }

    fun allModes(): List<ShiftModeOption> = modes.values.toList()

    companion object {
        const val MODE_NORMAL = "normal"
        const val MODE_SINGLE_CAP = "single_cap"
        const val MODE_CAPS_LOCK = "caps_lock"
        const val MODE_TITLE = "title_mode"

        fun withBuiltInDefaults(): ShiftModeRegistry = ShiftModeRegistry().apply {
            registerMode(ShiftModeOption(MODE_NORMAL, "Normal", "⇧", isBuiltIn = true))
            registerMode(ShiftModeOption(MODE_CAPS_LOCK, "CAPS", "⇪", isBuiltIn = true))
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

    fun shouldDisplayUppercaseKeys(precedingText: CharSequence = ""): Boolean = when (activeModeId) {
        ShiftModeRegistry.MODE_SINGLE_CAP,
        ShiftModeRegistry.MODE_CAPS_LOCK -> true
        ShiftModeRegistry.MODE_TITLE -> ShiftModeController.isWordStart(precedingText)
        else -> false
    }
}

/**
 * Pure state machine for HydraBoard's Shift key:
 * - Single tap: Normal <-> Single Cap; exits CAPS LOCK or Title Mode back to Normal.
 * - Double tap (within [doubleTapWindowMs]): enters CAPS LOCK (NEVER Title Mode).
 * - 1.3s hold ([HOLD_MENU_DURATION_MS]): opens the single-row dynamic Shift Mode Menu.
 */
class ShiftModeController(
    private val registry: ShiftModeRegistry = ShiftModeRegistry.withBuiltInDefaults(),
    private val doubleTapWindowMs: Long = 350L,
) {
    private var state: ShiftState = ShiftState()
    private var lastTapTimestampMs: Long = Long.MIN_VALUE

    fun currentState(): ShiftState = state

    fun availableMenuModes(): List<ShiftModeOption> = registry.allModes()

    fun onShiftTap(nowMs: Long): ShiftState {
        if (state.isModeMenuOpen) {
            state = state.copy(isModeMenuOpen = false)
            return state
        }

        val isDoubleTap = lastTapTimestampMs != Long.MIN_VALUE &&
            (nowMs - lastTapTimestampMs) in 0..doubleTapWindowMs

        state = when {
            state.isTitleMode -> {
                lastTapTimestampMs = Long.MIN_VALUE
                state.copy(activeModeId = ShiftModeRegistry.MODE_NORMAL)
            }
            state.isCapsLock -> {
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
        val valid = registry.allModes().any { it.id == modeId }
        state = if (valid) {
            ShiftState(activeModeId = modeId, isModeMenuOpen = false)
        } else {
            state.copy(isModeMenuOpen = false)
        }
        lastTapTimestampMs = Long.MIN_VALUE
        return state
    }

    /**
     * Transforms a single committed character according to the active shift mode.
     * Automatically consumes SINGLE_CAP after emitting an alphabetic character.
     */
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
            else -> rawText
        }
    }

    companion object {
        const val HOLD_MENU_DURATION_MS: Long = 1300L

        private val WORD_BOUNDARY_PREFIXES = setOf('(', '[', '{', '"', '\'', '-', '/', '\n', '\t')

        fun isWordStart(precedingText: CharSequence): Boolean {
            if (precedingText.isEmpty()) return true
            val lastChar = precedingText.last()
            return lastChar.isWhitespace() || lastChar in WORD_BOUNDARY_PREFIXES
        }
    }
}
