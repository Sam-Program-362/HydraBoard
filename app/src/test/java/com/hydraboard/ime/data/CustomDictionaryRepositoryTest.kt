package com.hydraboard.ime.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomDictionaryRepositoryTest {

    @Test
    fun roundTripsEscapedControlCharactersCleanly() {
        val entries = listOf(
            CustomDictionaryEntry("id-1", "Line1\nLine2\r\nTabbed\tBackslash\\", "sc\t1"),
            CustomDictionaryEntry("id-2", "On my way!", "omw"),
        )
        val encoded = CustomDictionaryRepository.encodeEntries(entries)
        val decoded = CustomDictionaryRepository.decodeEntries(encoded)

        assertEquals(2, decoded.size)
        assertEquals(entries[0], decoded[0])
        assertEquals(entries[1], decoded[1])
    }

    @Test
    fun ignoresBlankOrMalformedLinesAndCapsMaxEntries() {
        val malformed = "\n\nonlyonecolumn\n\tmissingid\nid-ok\tHydraBoard\thb\n"
        val decoded = CustomDictionaryRepository.decodeEntries(malformed)
        assertEquals(1, decoded.size)
        assertEquals("HydraBoard", decoded[0].word)
        assertEquals("hb", decoded[0].shortcut)

        val oversized = (1..(CustomDictionaryRepository.MAX_ENTRIES + 25)).joinToString("\n") { idx ->
            "id-$idx\tword$idx\tsc$idx"
        }
        val capped = CustomDictionaryRepository.decodeEntries(oversized)
        assertEquals(CustomDictionaryRepository.MAX_ENTRIES, capped.size)
        assertTrue(CustomDictionaryRepository.decodeEntries("   ").isEmpty())
    }
}
