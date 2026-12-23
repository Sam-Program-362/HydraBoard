package com.hydraboard.ime.service

import org.junit.Assert.assertEquals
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
}
