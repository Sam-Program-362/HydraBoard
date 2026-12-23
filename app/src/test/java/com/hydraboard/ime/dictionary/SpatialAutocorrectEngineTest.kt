package com.hydraboard.ime.dictionary

import com.hydraboard.ime.data.CustomDictionaryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpatialAutocorrectEngineTest {

    @Test
    fun correctsTranspositionsAndSpatialTypos() {
        val dict = DictionaryEngine.withMinimalJvmDefaults()
        val engine = SpatialAutocorrectEngine(dict)

        assertEquals("the", engine.bestCorrection("teh", autocorrectEnabled = true))
        assertEquals("hello", engine.bestCorrection("helo", autocorrectEnabled = true))
        assertEquals("receive", engine.bestCorrection("recieve", autocorrectEnabled = true))
        assertEquals("type", engine.bestCorrection("tpye", autocorrectEnabled = true))
    }

    @Test
    fun preservesCommonWordsAndNamesWithoutHijacking() {
        val dict = DictionaryEngine.withMinimalJvmDefaults()
        val engine = SpatialAutocorrectEngine(dict)

        assertNull(engine.bestCorrection("Name", autocorrectEnabled = true))
        assertNull(engine.bestCorrection("Sam", autocorrectEnabled = true))
        assertNull(engine.bestCorrection("name", autocorrectEnabled = true))
        assertNull(engine.bestCorrection("sam", autocorrectEnabled = true))
    }

    @Test
    fun preservesCapitalizationStyle() {
        val dict = DictionaryEngine.withMinimalJvmDefaults()
        val engine = SpatialAutocorrectEngine(dict)

        assertEquals("The", engine.bestCorrection("Teh", autocorrectEnabled = true))
        assertEquals("THE", engine.bestCorrection("TEH", autocorrectEnabled = true))
    }

    @Test
    fun respectsDisabledAutocorrectToggle() {
        val dict = DictionaryEngine.withMinimalJvmDefaults()
        val engine = SpatialAutocorrectEngine(dict)

        assertNull(engine.bestCorrection("teh", autocorrectEnabled = false))
    }

    @Test
    fun expandsCustomShortcutAndRespectsCustomWord() {
        val dict = DictionaryEngine.withMinimalJvmDefaults()
        dict.updateCustomEntries(
            listOf(
                CustomDictionaryEntry("1", "On my way!", shortcut = "omw"),
                CustomDictionaryEntry("2", "HydraBoard", shortcut = ""),
            )
        )
        val engine = SpatialAutocorrectEngine(dict)

        assertEquals("On my way!", engine.bestCorrection("omw", autocorrectEnabled = true))
        // Custom word is already exact -> should not be autocorrected away
        assertNull(engine.bestCorrection("HydraBoard", autocorrectEnabled = true))
    }

    @Test
    fun suppressesLearnedWordsInSensitivePasswordFields() {
        val dict = DictionaryEngine.withMinimalJvmDefaults()
        dict.recordLearnedWord("MySecretPass", isSensitiveField = true, learningEnabled = true)
        dict.recordLearnedWord("MySecretPass", isSensitiveField = true, learningEnabled = true)

        assertEquals(0, dict.learnedWordCount())
        assertTrue(!dict.containsExact("MySecretPass"))

        dict.recordLearnedWord("hydralayout", isSensitiveField = false, learningEnabled = true)
        dict.recordLearnedWord("hydralayout", isSensitiveField = false, learningEnabled = true)
        assertEquals(1, dict.learnedWordCount())
        assertTrue(dict.containsExact("hydralayout"))
    }

    @Test
    fun backspaceUndoSuppressesReAutocorrectLoopInSession() {
        val dict = DictionaryEngine.withMinimalJvmDefaults()
        val engine = SpatialAutocorrectEngine(dict)

        assertEquals("the", engine.bestCorrection("teh", autocorrectEnabled = true))
        engine.recordAutoCorrect(rawWord = "teh", correctedWord = "the", trailingSeparator = " ")

        val undo = engine.consumeUndo()
        assertEquals("teh", undo?.rawWord)
        assertEquals("the", undo?.correctedWord)
        assertEquals(" ", undo?.trailingSeparator)
        assertNull(engine.consumeUndo())

        // After Backspace-to-Undo, pressing Space again must NEVER loop back to "the"
        assertTrue(engine.isSuppressedInSession("teh"))
        assertNull(engine.bestCorrection("teh", autocorrectEnabled = true))

        // Clearing session restores normal behavior for the next input field
        engine.clearSession()
        assertFalse(engine.isSuppressedInSession("teh"))
        assertEquals("the", engine.bestCorrection("teh", autocorrectEnabled = true))
    }
}
