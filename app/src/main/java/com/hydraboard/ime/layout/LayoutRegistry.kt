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
        keys = listOf(
            sym("1", listOf("¹", "½", "⅓", "¼")),
            sym("2", listOf("²", "⅔")),
            sym("3", listOf("³", "¾", "⅜")),
            sym("4", listOf("⁴")),
            sym("5", listOf("⁵", "⅝")),
            sym("6", listOf("⁶")),
            sym("7", listOf("⁷", "⅞")),
            sym("8", listOf("⁸")),
            sym("9", listOf("⁹")),
            sym("0", listOf("⁰", "∅")),
        ).map { it.copy(id = "num_${it.primaryLabel}") }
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
                            letter("q", "1", listOf("1")),
                            letter("w", "2", listOf("2")),
                            letter("e", "3", listOf("3", "è", "é", "ê", "ë", "ē")),
                            letter("r", "4", listOf("4")),
                            letter("t", "5", listOf("5", "þ")),
                            letter("y", "6", listOf("6", "ÿ")),
                            letter("u", "7", listOf("7", "ù", "ú", "û", "ü", "ū")),
                            letter("i", "8", listOf("8", "ì", "í", "î", "ï", "ī")),
                            letter("o", "9", listOf("9", "ò", "ó", "ô", "ö", "œ", "ø", "ō")),
                            letter("p", "0", listOf("0")),
                        )
                    ),
                    KeyboardRow(
                        horizontalInsetWeight = 0.45f,
                        keys = listOf(
                            letter("a", "@", listOf("@", "à", "á", "â", "ä", "æ", "ã", "å", "ā")),
                            letter("s", "#", listOf("#", "ß", "ś", "š")),
                            letter("d", "₹", listOf("₹", "$", "€", "£", "¥")),
                            letter("f", "_", listOf("_")),
                            letter("g", "&", listOf("&")),
                            letter("h", "-", listOf("-", "–", "—")),
                            letter("j", "+", listOf("+", "±")),
                            letter("k", "(", listOf("(", "[", "{", "<")),
                            letter("l", ")", listOf(")", "]", "}", ">")),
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
                            letter("z", "*", listOf("*", "ž", "ź", "ż")),
                            letter("x", "\"", listOf("\"", "“", "”", "«", "»")),
                            letter("c", "'", listOf("'", "ç", "ć", "č")),
                            letter("v", ":", listOf(":")),
                            letter("b", ";", listOf(";")),
                            letter("n", "!", listOf("!", "ñ", "ń", "¡")),
                            letter("m", "?", listOf("?", "¿")),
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
                        keys = listOf(
                            sym("1", listOf("¹", "½", "⅓", "¼", "⅛")),
                            sym("2", listOf("²", "⅔")),
                            sym("3", listOf("³", "¾", "⅜")),
                            sym("4", listOf("⁴")),
                            sym("5", listOf("⁵", "⅝")),
                            sym("6", listOf("⁶")),
                            sym("7", listOf("⁷", "⅞")),
                            sym("8", listOf("⁸")),
                            sym("9", listOf("⁹")),
                            sym("0", listOf("⁰", "∅")),
                        )
                    ),
                    KeyboardRow(
                        keys = listOf(
                            sym("@"),
                            sym("#", listOf("№")),
                            sym("₹", listOf("$", "€", "£", "¥", "¢", "₱")),
                            sym("_"),
                            sym("&"),
                            sym("-", listOf("–", "—", "·")),
                            sym("+", listOf("±")),
                            sym("(", listOf("[", "{", "<")),
                            sym(")", listOf("]", "}", ">")),
                            sym("/", listOf("\\")),
                        )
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
                            sym("*", listOf("†", "‡", "★", "☆")),
                            sym("\"", listOf("“", "”", "«", "»")),
                            sym("'", listOf("‘", "’", "`")),
                            sym(":"),
                            sym(";"),
                            sym("!", listOf("¡")),
                            sym("?", listOf("¿")),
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
                        keys = listOf(
                            sym("~"),
                            sym("`"),
                            sym("|"),
                            sym("•", listOf("♪", "♥", "♠", "♦", "♣")),
                            sym("√"),
                            sym("π"),
                            sym("÷"),
                            sym("×"),
                            sym("§", listOf("¶")),
                            sym("Δ"),
                        )
                    ),
                    KeyboardRow(
                        keys = listOf(
                            sym("£"),
                            sym("¢"),
                            sym("€"),
                            sym("¥"),
                            sym("^", listOf("↑", "↓", "←", "→")),
                            sym("°", listOf("′", "″")),
                            sym("=", listOf("≠", "≈", "∞")),
                            sym("{"),
                            sym("}"),
                            sym("\\"),
                        )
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
                            sym("%", listOf("‰")),
                            sym("©"),
                            sym("®"),
                            sym("™"),
                            sym("✓", listOf("✗", "✔")),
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
                        secondKey = KeySpec(
                            id = "sym_lt",
                            primaryLabel = "<",
                            outputText = "<",
                            popupAlternates = listOf("<", "≤", "«"),
                            keyType = KeyType.SYMBOL,
                            weight = 0.95f,
                        ),
                    ),
                )
            )

            // Complete 5-row Gboard-grade Number Pad:
            // Row 1: distinct modifier-tinted operator bar (+ - * / ( ) % =)
            // Rows 2-4: crisp 3x3 digit pad with modifier-tinted right utility rail (, . ⌫)
            // Row 5: ABC | ?123 | 0 | Space | Enter
            val numpad = KeyboardPage(
                id = KeyboardPageId.NUMBER_PAD,
                rows = listOf(
                    KeyboardRow(
                        keys = listOf(
                            modSym("+", listOf("±", "+")),
                            modSym("-", listOf("–", "—", "-")),
                            modSym("*", listOf("×", "*")),
                            modSym("/", listOf("÷", "\\", "/")),
                            modSym("(", listOf("[", "{", "<", "(")),
                            modSym(")", listOf("]", "}", ">", ")")),
                            modSym("%", listOf("‰", "%")),
                            modSym("=", listOf("≠", "≈", "=")),
                        )
                    ),
                    KeyboardRow(
                        keys = listOf(
                            sym("1").copy(weight = 1.25f),
                            sym("2").copy(weight = 1.25f),
                            sym("3").copy(weight = 1.25f),
                            modSym(",", listOf(";", ",")).copy(weight = 0.95f),
                        )
                    ),
                    KeyboardRow(
                        keys = listOf(
                            sym("4").copy(weight = 1.25f),
                            sym("5").copy(weight = 1.25f),
                            sym("6").copy(weight = 1.25f),
                            modSym(".", listOf(":", ".")).copy(weight = 0.95f),
                        )
                    ),
                    KeyboardRow(
                        keys = listOf(
                            sym("7").copy(weight = 1.25f),
                            sym("8").copy(weight = 1.25f),
                            sym("9").copy(weight = 1.25f),
                            KeySpec(
                                id = "backspace",
                                primaryLabel = "⌫",
                                outputText = "",
                                keyType = KeyType.BACKSPACE,
                                weight = 0.95f,
                            ),
                        )
                    ),
                    KeyboardRow(
                        keys = listOf(
                            KeySpec(
                                id = "to_qwerty",
                                primaryLabel = "ABC",
                                outputText = "",
                                keyType = KeyType.SYMBOLS_TOGGLE,
                                weight = 1.05f,
                                isPill = true,
                            ),
                            KeySpec(
                                id = "to_symbols_1",
                                primaryLabel = "?123",
                                outputText = "",
                                keyType = KeyType.SYMBOLS_TOGGLE,
                                weight = 1.0f,
                            ),
                            sym("0", listOf("+", "0")).copy(weight = 1.2f),
                            KeySpec(
                                id = "space",
                                primaryLabel = "␣",
                                outputText = " ",
                                keyType = KeyType.SPACE,
                                weight = 0.95f,
                            ),
                            KeySpec(
                                id = "enter",
                                primaryLabel = "↵",
                                outputText = "\n",
                                keyType = KeyType.ENTER,
                                weight = 1.05f,
                                isPill = true,
                            ),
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

        private fun letter(
            char: String,
            hint: String,
            alternates: List<String> = listOf(hint),
        ): KeySpec = KeySpec(
            id = "key_$char",
            primaryLabel = char,
            outputText = char,
            secondaryHint = hint,
            secondaryOutput = hint,
            popupAlternates = alternates,
            keyType = KeyType.LETTER,
        )

        private fun sym(
            char: String,
            alternates: List<String> = emptyList(),
        ): KeySpec {
            val distinctHint = alternates.firstOrNull { it != char }
            return KeySpec(
                id = "sym_$char",
                primaryLabel = char,
                outputText = char,
                secondaryHint = distinctHint,
                secondaryOutput = distinctHint,
                popupAlternates = alternates,
                keyType = KeyType.SYMBOL,
            )
        }

        private fun modSym(
            char: String,
            alternates: List<String> = emptyList(),
        ): KeySpec {
            val distinctHint = alternates.firstOrNull { it != char }
            return KeySpec(
                id = "mod_sym_$char",
                primaryLabel = char,
                outputText = char,
                secondaryHint = distinctHint,
                secondaryOutput = distinctHint,
                popupAlternates = alternates,
                keyType = KeyType.MODIFIER,
            )
        }

        private fun bottomSpaceRow(
            leftToggleLabel: String,
            leftToggleId: String,
            leftToggleType: KeyType,
            spacebarLabel: String,
            secondKey: KeySpec = KeySpec(
                id = "comma",
                primaryLabel = ",",
                outputText = ",",
                popupAlternates = listOf(",", ";", ":", "'", "\""),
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
                    popupAlternates = listOf(".", ",", "?", "!", "'", "\"", "-", "_", "/", ":", ";", "@"),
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
