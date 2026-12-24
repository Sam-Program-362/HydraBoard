package com.hydraboard.ime.dictionary

import com.hydraboard.ime.data.CustomDictionaryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestionStripControllerTest {

    @Test
    fun threeSlotsNeverShowsEmojiEvenWhenEnabled() {
        val dict = DictionaryEngine.withMinimalJvmDefaults()
        val controller = SuggestionStripController(dict, SpatialAutocorrectEngine(dict))

        val items = controller.buildSuggestions(
            composingWord = "happy",
            previousWord = "",
            slotCount = 3,
            emojiSuggestionEnabled = true,
            autocorrectEnabled = true,
        )

        assertTrue(items.size <= 3)
        assertTrue(items.none { it.isEmoji })
    }

    @Test
    fun fourAndFiveSlotsReserveRightmostEmojiWhenEnabled() {
        val dict = DictionaryEngine.withMinimalJvmDefaults()
        val controller = SuggestionStripController(dict, SpatialAutocorrectEngine(dict))

        val fourSlots = controller.buildSuggestions(
            composingWord = "happy",
            previousWord = "",
            slotCount = 4,
            emojiSuggestionEnabled = true,
            autocorrectEnabled = true,
        )

        assertTrue(fourSlots.last().isEmoji)
        assertEquals("😊", fourSlots.last().text)
        assertTrue(fourSlots.dropLast(1).none { it.isEmoji })

        val fiveSlots = controller.buildSuggestions(
            composingWord = "",
            previousWord = "good",
            slotCount = 5,
            emojiSuggestionEnabled = true,
            autocorrectEnabled = true,
        )
        assertEquals(5, fiveSlots.size)
        assertTrue(fiveSlots.last().isEmoji)
        assertEquals("👍", fiveSlots.last().text)
        assertEquals("morning", fiveSlots.first().text)
    }

    @Test
    fun fourSlotsTextOnlyWhenEmojiSuggestionDisabled() {
        val dict = DictionaryEngine.withMinimalJvmDefaults()
        val controller = SuggestionStripController(dict, SpatialAutocorrectEngine(dict))

        val items = controller.buildSuggestions(
            composingWord = "",
            previousWord = "good",
            slotCount = 4,
            emojiSuggestionEnabled = false,
            autocorrectEnabled = true,
        )

        assertEquals(4, items.size)
        assertTrue(items.none { it.isEmoji })
    }

    @Test
    fun suppressesAllSuggestionsInSensitiveFields() {
        val dict = DictionaryEngine.withMinimalJvmDefaults()
        val controller = SuggestionStripController(dict, SpatialAutocorrectEngine(dict))

        val items = controller.buildSuggestions(
            composingWord = "happy",
            previousWord = "good",
            slotCount = 5,
            emojiSuggestionEnabled = true,
            autocorrectEnabled = true,
            isSensitiveField = true,
        )
        assertTrue(items.isEmpty())
    }

    @Test
    fun customShortcutTakesPrimaryFirstSlot() {
        val dict = DictionaryEngine.withMinimalJvmDefaults()
        dict.updateCustomEntries(listOf(CustomDictionaryEntry("1", "On my way!", shortcut = "omw")))
        val controller = SuggestionStripController(dict, SpatialAutocorrectEngine(dict))

        val items = controller.buildSuggestions(
            composingWord = "omw",
            previousWord = "",
            slotCount = 3,
            emojiSuggestionEnabled = true,
            autocorrectEnabled = true,
        )

        assertEquals("On my way!", items.first().text)
        assertTrue(items.first().isPrimary)
        assertTrue(items.first().isShortcutExpansion)
        assertFalse(items.first().isEmoji)
    }

    @Test
    fun unknownComposingWordKeepsLiteralInSlotOneAndPrimaryFixInSlotTwo() {
        val dict = DictionaryEngine.withMinimalJvmDefaults()
        val controller = SuggestionStripController(dict, SpatialAutocorrectEngine(dict))

        val items = controller.buildSuggestions(
            composingWord = "teh",
            previousWord = "",
            slotCount = 3,
            emojiSuggestionEnabled = true,
            autocorrectEnabled = true,
        )

        assertEquals("teh", items[0].text)
        assertTrue(items[0].isLiteral)
        assertEquals("the", items[1].text)
        assertTrue(items[1].isPrimary)
    }

    @Test
    fun emojiReplacesComposingWordOnlyOnExactKeywordMatch() {
        val dict = DictionaryEngine.withMinimalJvmDefaults()
        val controller = SuggestionStripController(dict, SpatialAutocorrectEngine(dict))

        val exactMatch = controller.buildSuggestions(
            composingWord = "happy",
            previousWord = "",
            slotCount = 4,
            emojiSuggestionEnabled = true,
            autocorrectEnabled = true,
        )
        assertTrue(exactMatch.last().isEmoji)
        assertTrue(exactMatch.last().replacesComposingWord)

        val unrelatedWord = controller.buildSuggestions(
            composingWord = "Sam",
            previousWord = "",
            slotCount = 4,
            emojiSuggestionEnabled = true,
            autocorrectEnabled = true,
        )
        assertTrue(unrelatedWord.last().isEmoji)
        assertFalse(unrelatedWord.last().replacesComposingWord)

        val prefixOnly = controller.buildSuggestions(
            composingWord = "hap",
            previousWord = "",
            slotCount = 4,
            emojiSuggestionEnabled = true,
            autocorrectEnabled = true,
        )
        assertTrue(prefixOnly.last().isEmoji)
        assertFalse(prefixOnly.last().replacesComposingWord)

        val afterSpace = controller.buildSuggestions(
            composingWord = "",
            previousWord = "happy",
            slotCount = 4,
            emojiSuggestionEnabled = true,
            autocorrectEnabled = true,
        )
        assertTrue(afterSpace.last().isEmoji)
        assertFalse(afterSpace.last().replacesComposingWord)
    }
}
