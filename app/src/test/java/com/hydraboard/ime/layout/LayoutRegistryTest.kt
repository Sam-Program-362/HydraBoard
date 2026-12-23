package com.hydraboard.ime.layout

import com.hydraboard.ime.model.KeyboardLayoutPack
import com.hydraboard.ime.model.KeyboardPageId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutRegistryTest {

    @Test
    fun defaultEnglishPackMatchesGboardHintsIncludingRupeeOnD() {
        val registry = LayoutRegistry.withBuiltInDefaults()
        val qwerty = registry.getPage(KeyboardPageId.QWERTY)

        assertEquals(4, qwerty.rows.size)
        assertEquals(10, qwerty.rows[0].keys.size)
        assertEquals(9, qwerty.rows[1].keys.size)

        val dKey = qwerty.rows[1].keys.first { it.primaryLabel == "d" }
        assertEquals("₹", dKey.secondaryHint)
        assertEquals("₹", dKey.secondaryOutput)
    }

    @Test
    fun registrySupportsExtensionPacksAndProtectsBuiltInDefault() {
        val registry = LayoutRegistry.withBuiltInDefaults()
        val basePack = registry.getActivePack()

        val coderPack = KeyboardLayoutPack(
            packId = "ext.coder_keyboard",
            displayName = "Coder-Keyboard",
            languageTag = "en-US",
            spacebarLabel = "Coder",
            pages = basePack.pages,
            isBuiltIn = false,
        )

        registry.registerPack(coderPack)
        assertTrue(registry.setActivePack("ext.coder_keyboard"))
        assertEquals("Coder", registry.getActivePack().spacebarLabel)

        // Built-in default cannot be removed
        assertFalse(registry.unregisterPack(LayoutRegistry.DEFAULT_ENGLISH_PACK_ID))

        // Removing active extension falls back cleanly to built-in English
        assertTrue(registry.unregisterPack("ext.coder_keyboard"))
        assertEquals(LayoutRegistry.DEFAULT_ENGLISH_PACK_ID, registry.getActivePack().packId)
    }
}
