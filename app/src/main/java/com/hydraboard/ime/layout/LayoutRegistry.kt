package com.hydraboard.ime.layout

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

import com.hydraboard.ime.model.KeySpec
import com.hydraboard.ime.model.KeyType
import com.hydraboard.ime.model.KeyboardLayoutPack
import com.hydraboard.ime.model.KeyboardPage
import com.hydraboard.ime.model.KeyboardPageId
import com.hydraboard.ime.model.KeyboardRow

/**
 * Extension-ready registry of keyboard layout packs.
 * Built-in English QWERTY runs through the exact same contract as future `.hbx` extensions.
 */
class LayoutRegistry {
    private val packs = linkedMapOf<String, KeyboardLayoutPack>()
    private val _activePackIdFlow = MutableStateFlow(DEFAULT_ENGLISH_PACK_ID)
    val activePackIdFlow: StateFlow<String> = _activePackIdFlow.asStateFlow()
    private var activePackId: String
        get() = _activePackIdFlow.value
        set(value) { _activePackIdFlow.value = value }

    fun registerPack(pack: KeyboardLayoutPack) {
        packs[pack.packId] = pack
    }

    fun unregisterPack(packId: String): Boolean {
        if (packId == DEFAULT_ENGLISH_PACK_ID) return false
        val removed = packs.remove(packId) != null
        if (removed && activePackId == packId) {
            activePackId = DEFAULT_ENGLISH_PACK_ID
        }
        return removed
    }

    fun listPacks(): List<KeyboardLayoutPack> = packs.values.toList()

    fun setActivePack(packId: String): Boolean {
        if (!packs.containsKey(packId)) return false
        activePackId = packId
        return true
    }

    fun getActivePack(): KeyboardLayoutPack =
        packs[activePackId] ?: error("Active layout pack '$activePackId' is missing")

    fun getPage(pageId: KeyboardPageId): KeyboardPage {
        val pack = getActivePack()
        return pack.pages[pageId]
            ?: pack.pages[KeyboardPageId.QWERTY]
            ?: error("Layout pack '${pack.packId}' has no QWERTY page")
    }

    fun numberRow(): KeyboardRow = KeyboardRow(
        keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map { digit ->
            KeySpec(
                id = "num_$digit",
                primaryLabel = digit,
                outputText = digit,
                keyType = KeyType.SYMBOL,
            )
        }
    )

    companion object {
        const val DEFAULT_ENGLISH_PACK_ID = "builtin.en_us.qwerty"

        fun withBuiltInDefaults(): LayoutRegistry = LayoutRegistry().apply {
            registerPack(buildDefaultEnglishPack())
        }

        fun buildDefaultEnglishPack(): KeyboardLayoutPack {
            val qwerty = KeyboardPage(
                id = KeyboardPageId.QWERTY,
                rows = listOf(
                    KeyboardRow(
                        keys = listOf(
                            letter("q", "1"),
                            letter("w", "2"),
                            letter("e", "3"),
                            letter("r", "4"),
                            letter("t", "5"),
                            letter("y", "6"),
                            letter("u", "7"),
                            letter("i", "8"),
                            letter("o", "9"),
                            letter("p", "0"),
                        )
                    ),
                    KeyboardRow(
                        horizontalInsetWeight = 0.45f,
                        keys = listOf(
                            letter("a", "@"),
                            letter("s", "#"),
                            letter("d", "₹"),
                            letter("f", "_"),
                            letter("g", "&"),
                            letter("h", "-"),
                            letter("j", "+"),
                            letter("k", "("),
                            letter("l", ")"),
                        )
                    ),
                    KeyboardRow(
                        keys = listOf(
                            KeySpec(
                                id = "shift",
                                primaryLabel = "⇧",
                                outputText = "",
                                keyType = KeyType.SHIFT,
                                weight = 1.48f,
                            ),
                            letter("z", "*"),
                            letter("x", "\""),
                            letter("c", "'"),
                            letter("v", ":"),
                            letter("b", ";"),
                            letter("n", "!"),
                            letter("m", "?"),
                            KeySpec(
                                id = "backspace",
                                primaryLabel = "⌫",
                                outputText = "",
                                keyType = KeyType.BACKSPACE,
                                weight = 1.48f,
                            ),
                        )
                    ),
                    bottomSpaceRow(
                        leftToggleLabel = "?123",
                        leftToggleId = "to_symbols_1",
                        leftToggleType = KeyType.SYMBOLS_TOGGLE,
                        spacebarLabel = "English",
                    ),
                )
            )

            val symbols1 = KeyboardPage(
                id = KeyboardPageId.SYMBOLS_1,
                rows = listOf(
                    KeyboardRow(
                        keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map { sym(it) }
                    ),
                    KeyboardRow(
                        keys = listOf("@", "#", "₹", "_", "&", "-", "+", "(", ")", "/").map { sym(it) }
                    ),
                    KeyboardRow(
                        keys = listOf(
                            KeySpec(
                                id = "to_symbols_2",
                                primaryLabel = "=\\<",
                                outputText = "",
                                keyType = KeyType.SYMBOLS_TOGGLE,
                                weight = 1.48f,
                            ),
                            sym("*"),
                            sym("\""),
                            sym("'"),
                            sym(":"),
                            sym(";"),
                            sym("!"),
                            sym("?"),
                            KeySpec(
                                id = "backspace",
                                primaryLabel = "⌫",
                                outputText = "",
                                keyType = KeyType.BACKSPACE,
                                weight = 1.48f,
                            ),
                        )
                    ),
                    bottomSpaceRow(
                        leftToggleLabel = "ABC",
                        leftToggleId = "to_qwerty",
                        leftToggleType = KeyType.SYMBOLS_TOGGLE,
                        spacebarLabel = "English",
                        secondKey = KeySpec(
                            id = "to_numpad",
                            primaryLabel = "123",
                            outputText = "",
                            keyType = KeyType.NUMPAD_TOGGLE,
                            weight = 0.95f,
                        ),
                    ),
                )
            )

            val symbols2 = KeyboardPage(
                id = KeyboardPageId.SYMBOLS_2,
                rows = listOf(
                    KeyboardRow(
                        keys = listOf("~", "`", "|", "•", "√", "π", "÷", "×", "§", "Δ").map { sym(it) }
                    ),
                    KeyboardRow(
                        keys = listOf("£", "¢", "€", "¥", "^", "°", "=", "{", "}", "\\").map { sym(it) }
                    ),
                    KeyboardRow(
                        keys = listOf(
                            KeySpec(
                                id = "to_symbols_1",
                                primaryLabel = "?123",
                                outputText = "",
                                keyType = KeyType.SYMBOLS_TOGGLE,
                                weight = 1.48f,
                            ),
                            sym("%"),
                            sym("©"),
                            sym("®"),
                            sym("™"),
                            sym("✓"),
                            sym("["),
                            sym("]"),
                            KeySpec(
                                id = "backspace",
                                primaryLabel = "⌫",
                                outputText = "",
                                keyType = KeyType.BACKSPACE,
                                weight = 1.48f,
                            ),
                        )
                    ),
                    bottomSpaceRow(
                        leftToggleLabel = "ABC",
                        leftToggleId = "to_qwerty",
                        leftToggleType = KeyType.SYMBOLS_TOGGLE,
                        spacebarLabel = "English",
                        secondKey = KeySpec("sym_lt", "<", "<", keyType = KeyType.SYMBOL, weight = 0.95f),
                    ),
                )
            )

            val numpad = KeyboardPage(
                id = KeyboardPageId.NUMBER_PAD,
                rows = listOf(
                    KeyboardRow(keys = listOf(sym("+"), sym("1"), sym("2"), sym("3"), sym("-"))),
                    KeyboardRow(keys = listOf(sym("*"), sym("4"), sym("5"), sym("6"), sym("/"))),
                    KeyboardRow(keys = listOf(sym("("), sym("7"), sym("8"), sym("9"), KeySpec("backspace", "⌫", "", keyType = KeyType.BACKSPACE))),
                    KeyboardRow(
                        keys = listOf(
                            KeySpec("to_qwerty", "ABC", "", keyType = KeyType.SYMBOLS_TOGGLE, isPill = true),
                            sym(","),
                            sym("0"),
                            sym("."),
                            KeySpec("enter", "↵", "\n", keyType = KeyType.ENTER, isPill = true),
                        )
                    ),
                )
            )

            return KeyboardLayoutPack(
                packId = DEFAULT_ENGLISH_PACK_ID,
                displayName = "English (US)",
                languageTag = "en-US",
                spacebarLabel = "English",
                pages = mapOf(
                    KeyboardPageId.QWERTY to qwerty,
                    KeyboardPageId.SYMBOLS_1 to symbols1,
                    KeyboardPageId.SYMBOLS_2 to symbols2,
                    KeyboardPageId.NUMBER_PAD to numpad,
                ),
                isBuiltIn = true,
            )
        }

        private fun letter(char: String, hint: String): KeySpec = KeySpec(
            id = "key_$char",
            primaryLabel = char,
            outputText = char,
            secondaryHint = hint,
            secondaryOutput = hint,
            keyType = KeyType.LETTER,
        )

        private fun sym(char: String): KeySpec = KeySpec(
            id = "sym_$char",
            primaryLabel = char,
            outputText = char,
            keyType = KeyType.SYMBOL,
        )

        private fun bottomSpaceRow(
            leftToggleLabel: String,
            leftToggleId: String,
            leftToggleType: KeyType,
            spacebarLabel: String,
            secondKey: KeySpec = KeySpec(
                id = "comma",
                primaryLabel = ",",
                outputText = ",",
                keyType = KeyType.MODIFIER,
                weight = 0.95f,
            ),
        ): KeyboardRow = KeyboardRow(
            keys = listOf(
                KeySpec(
                    id = leftToggleId,
                    primaryLabel = leftToggleLabel,
                    outputText = "",
                    keyType = leftToggleType,
                    weight = 1.45f,
                    isPill = true,
                ),
                secondKey,
                KeySpec(
                    id = "emoji",
                    primaryLabel = "☺",
                    outputText = "",
                    keyType = KeyType.EMOJI,
                    weight = 1.0f,
                ),
                KeySpec(
                    id = "space",
                    primaryLabel = spacebarLabel,
                    outputText = " ",
                    keyType = KeyType.SPACE,
                    weight = 4.2f,
                ),
                KeySpec(
                    id = "period",
                    primaryLabel = ".",
                    outputText = ".",
                    keyType = KeyType.MODIFIER,
                    weight = 0.95f,
                ),
                KeySpec(
                    id = "enter",
                    primaryLabel = "↵",
                    outputText = "\n",
                    keyType = KeyType.ENTER,
                    weight = 1.45f,
                    isPill = true,
                ),
            )
        )
    }
}
