package com.hydraboard.ime.service

import org.junit.Assert.assertEquals
import com.hydraboard.ime.model.SuggestionItem
import org.junit.Test

class HydraInputMethodServiceHelperTest {

    @Test
    fun lastGraphemeClusterLengthHandlesAsciiAndMultiCodeUnitEmojis() {
        assertEquals(0, HydraInputMethodService.lastGraphemeClusterLength(""))
        assertEquals(1, HydraInputMethodService.lastGraphemeClusterLength("smile"))

        // Surrogate-pair emoji (2 UTF-16 code units)
        val withSmile = "smile😊"
        val smileLen = HydraInputMethodService.lastGraphemeClusterLength(withSmile)
        assertEquals(2, smileLen)
        assertEquals("smile", withSmile.dropLast(smileLen))

        // Heart + Variation Selector-16 (2 UTF-16 code units)
        val withHeart = "hi ❤️"
        val heartLen = HydraInputMethodService.lastGraphemeClusterLength(withHeart)
        assertEquals(2, heartLen)
        assertEquals("hi ", withHeart.dropLast(heartLen))

        // Skin-tone modifier emoji (4 UTF-16 code units)
        val withWave = "wave 👋🏽"
        val waveLen = HydraInputMethodService.lastGraphemeClusterLength(withWave)
        assertEquals(4, waveLen)
        assertEquals("wave ", withWave.dropLast(waveLen))

        // Regional indicator flag (4 UTF-16 code units)
        val withFlag = "flag 🇮🇳"
        val flagLen = HydraInputMethodService.lastGraphemeClusterLength(withFlag)
        assertEquals(4, flagLen)
        assertEquals("flag ", withFlag.dropLast(flagLen))

        // ZWJ family emoji sequence (11 UTF-16 code units)
        val withFamily = "fam 👨‍👩‍👧‍👦"
        val familyLen = HydraInputMethodService.lastGraphemeClusterLength(withFamily)
        assertEquals(11, familyLen)
        assertEquals("fam ", withFamily.dropLast(familyLen))

        // Combining diacritic (e + combining acute accent = 2 UTF-16 code units)
        val withAccent = "cafe\u0301"
        val accentLen = HydraInputMethodService.lastGraphemeClusterLength(withAccent)
        assertEquals(2, accentLen)
        assertEquals("caf", withAccent.dropLast(accentLen))
    }

    @Test
    fun emojiSuggestionTapReplacesExactMatchAndAppendsWithSpaceOtherwise() {
        // Exact match: "Smile" + tap 😊 -> "😊 "
        val exactItem = SuggestionItem(text = "😊", isEmoji = true, replacesComposingWord = true)
        val exactEdit = HydraInputMethodService.resolveSuggestionTapEdit(
            beforeCursor = "Smile",
            item = exactItem,
            exactEmojiForComposing = "😊",
        )
        assertEquals(5, exactEdit.deleteCount)
        assertEquals("Smile", exactEdit.deletedText)
        assertEquals("😊 ", exactEdit.insertedText)

        // Unrelated word: "Sam" + tap 😊 -> "Sam 😊 " (never replaces "Sam" and never glues "Sam😊")
        val fallbackItem = SuggestionItem(text = "😊", isEmoji = true, replacesComposingWord = false)
        val appendWithSpace = HydraInputMethodService.resolveSuggestionTapEdit(
            beforeCursor = "Sam",
            item = fallbackItem,
            exactEmojiForComposing = null,
        )
        assertEquals(0, appendWithSpace.deleteCount)
        assertEquals("", appendWithSpace.deletedText)
        assertEquals(" 😊 ", appendWithSpace.insertedText)

        // Already followed by a space: "Sam " + tap 🥞 -> "Sam 🥞 " (no double space)
        val pancakeItem = SuggestionItem(text = "🥞", isEmoji = true, replacesComposingWord = false)
        val afterSpace = HydraInputMethodService.resolveSuggestionTapEdit(
            beforeCursor = "Sam ",
            item = pancakeItem,
            exactEmojiForComposing = null,
        )
        assertEquals(0, afterSpace.deleteCount)
        assertEquals("🥞 ", afterSpace.insertedText)

        // Empty field: "" + tap 😊 -> "😊 "
        val emptyField = HydraInputMethodService.resolveSuggestionTapEdit(
            beforeCursor = "",
            item = fallbackItem,
            exactEmojiForComposing = null,
        )
        assertEquals(0, emptyField.deleteCount)
        assertEquals("😊 ", emptyField.insertedText)

        // Stale flag race guard: item had replacesComposingWord=true but live word changed to "Sam"
        val staleRace = HydraInputMethodService.resolveSuggestionTapEdit(
            beforeCursor = "Sam",
            item = exactItem,
            exactEmojiForComposing = null,
        )
        assertEquals(0, staleRace.deleteCount)
        assertEquals(" 😊 ", staleRace.insertedText)
    }
}
