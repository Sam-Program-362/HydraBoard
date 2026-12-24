package com.hydraboard.ime.dictionary

import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.model.SuggestionItem
import java.util.Locale

/**
 * Computes the ordered suggestion strip items for HydraBoard.
 *
 * Locked invariant:
 * When [emojiSuggestionEnabled] is true AND [slotCount] > 3 (i.e., 4 or 5),
 * the rightmost slot is strictly reserved for a contextual emoji suggestion.
 * When [slotCount] <= 3 OR [emojiSuggestionEnabled] is false, all slots are text-only.
 */
class SuggestionStripController(
    private val dictionary: DictionaryEngine,
    private val autocorrect: SpatialAutocorrectEngine,
) {
    fun buildSuggestions(
        composingWord: String,
        previousWord: String,
        slotCount: Int,
        emojiSuggestionEnabled: Boolean,
        autocorrectEnabled: Boolean,
        isSensitiveField: Boolean = false,
    ): List<SuggestionItem> {
        if (isSensitiveField) return emptyList()

        val clampedSlots = slotCount.coerceIn(
            KeyboardGeometryConfig.MIN_SUGGESTION_SLOTS,
            KeyboardGeometryConfig.MAX_SUGGESTION_SLOTS,
        )
        val reserveRightmostEmoji = emojiSuggestionEnabled && clampedSlots > 3
        val textSlotCount = if (reserveRightmostEmoji) clampedSlots - 1 else clampedSlots

        val textItems = if (composingWord.isBlank()) {
            buildNextWordItems(previousWord = previousWord, limit = textSlotCount)
        } else {
            buildComposingItems(
                composingWord = composingWord.trim(),
                limit = textSlotCount,
                autocorrectEnabled = autocorrectEnabled,
            )
        }

        if (!reserveRightmostEmoji) return textItems

        val trimmedComposing = composingWord.trim()
        val exactComposingEmoji = if (trimmedComposing.isNotEmpty()) {
            dictionary.lookupExactEmoji(trimmedComposing)
        } else {
            null
        }
        val contextualEmoji = exactComposingEmoji
            ?: dictionary.lookupEmoji(trimmedComposing.ifBlank { previousWord })
            ?: DEFAULT_CONTEXTUAL_EMOJI

        return textItems + SuggestionItem(
            text = contextualEmoji,
            isPrimary = false,
            isEmoji = true,
            replacesComposingWord = exactComposingEmoji != null,
        )
    }

    private fun buildNextWordItems(previousWord: String, limit: Int): List<SuggestionItem> {
        if (limit <= 0) return emptyList()
        return dictionary.nextWordPredictions(previousWord, limit).map { word ->
            SuggestionItem(text = word, isPrimary = false)
        }
    }

    private fun buildComposingItems(
        composingWord: String,
        limit: Int,
        autocorrectEnabled: Boolean,
    ): List<SuggestionItem> {
        if (limit <= 0) return emptyList()
        val items = ArrayList<SuggestionItem>(limit)
        val seen = HashSet<String>()

        fun tryAdd(
            text: String,
            isPrimary: Boolean = false,
            isShortcut: Boolean = false,
            isLiteral: Boolean = false,
        ) {
            if (items.size >= limit) return
            val key = text.lowercase(Locale.ROOT)
            if (seen.add(key)) {
                items.add(
                    SuggestionItem(
                        text = text,
                        isPrimary = isPrimary,
                        isShortcutExpansion = isShortcut,
                        isLiteral = isLiteral,
                    )
                )
            }
        }

        // 1. Custom shortcut expansion always takes Slot 1
        val shortcutExpansion = dictionary.lookupShortcut(composingWord)
        if (shortcutExpansion != null) {
            tryAdd(shortcutExpansion, isPrimary = true, isShortcut = true)
        }

        val bestFix = autocorrect.bestCorrection(composingWord, autocorrectEnabled)
        val hasDifferentFix = bestFix != null && !bestFix.equals(composingWord, ignoreCase = true)

        // 2. When composing an unrecognized word with >= 2 slots, keep the literal typed word
        //    tappable in Slot 1 (leftmost) and place the primary autocorrect in Slot 2 (center)
        //    so users can always keep exact names/slang without fighting autocorrect.
        if (shortcutExpansion == null && hasDifferentFix && limit >= 2) {
            tryAdd(composingWord, isPrimary = false, isLiteral = true)
            tryAdd(bestFix!!, isPrimary = true)
        } else if (hasDifferentFix) {
            tryAdd(bestFix!!, isPrimary = true)
        }

        // 3. Prefix completions from custom + learned + offline dictionary
        val prefixes = dictionary.prefixMatches(composingWord, limit = limit + 2)
        for (match in prefixes) {
            val cased = SpatialAutocorrectEngine.applyCasingPattern(composingWord, match.word)
            val primary = items.isEmpty() && match.word.equals(composingWord, ignoreCase = true)
            tryAdd(cased, isPrimary = primary)
        }

        // 4. Secondary spatial corrections if slots remain
        if (items.size < limit && autocorrectEnabled) {
            val corrections = autocorrect.rankedCorrections(composingWord, limit = limit)
            for (cand in corrections) {
                val cased = SpatialAutocorrectEngine.applyCasingPattern(composingWord, cand.word)
                tryAdd(cased, isPrimary = items.isEmpty())
            }
        }

        // 5. Ensure the literal typed word is always selectable if slots remain
        if (items.size < limit) {
            tryAdd(composingWord, isPrimary = false, isLiteral = true)
        }

        return items
    }

    companion object {
        const val DEFAULT_CONTEXTUAL_EMOJI = "😊"
    }
}
