package com.hydraboard.ime.emoji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiKaomojiCatalogTest {

    @Test
    fun allNonRecentEmojiCategoriesAndAllKaomojiCategoriesArePopulated() {
        for (cat in EmojiCategory.entries) {
            if (cat == EmojiCategory.RECENTS) continue
            assertTrue("Category $cat should not be empty", EmojiKaomojiCatalog.emojisForCategory(cat, emptyList()).isNotEmpty())
        }
        for (cat in KaomojiCategory.entries) {
            if (cat == KaomojiCategory.RECENTS) continue
            assertTrue("Kaomoji category $cat should not be empty", EmojiKaomojiCatalog.kaomojiForCategory(cat).isNotEmpty())
        }
        assertTrue("Expected 300+ unique kaomojis", EmojiKaomojiCatalog.kaomoji.size >= 300)
        val recents = EmojiKaomojiCatalog.kaomojiForCategory(KaomojiCategory.RECENTS, listOf("(◕‿◕)", "¯\\_(ツ)_/¯"))
        assertEquals(2, recents.size)
    }

    @Test
    fun emojiSearchFindsExactAndKeywordMatches() {
        val smileMatches = EmojiKaomojiCatalog.searchEmojis("smile")
        assertTrue(smileMatches.any { it.emoji == "😊" })
        val rocketMatches = EmojiKaomojiCatalog.searchEmojis("rocket")
        assertEquals("🚀", rocketMatches.first().emoji)
        assertTrue(EmojiKaomojiCatalog.searchEmojis("zzz_no_match_xyz").isEmpty())
    }

    @Test
    fun kaomojiSearchFindsShrugAndTableflip() {
        val shrug = EmojiKaomojiCatalog.searchKaomoji("shrug")
        assertTrue(shrug.any { it.text.contains("ツ") })
        val flip = EmojiKaomojiCatalog.searchKaomoji("flip")
        assertTrue(flip.any { it.text.contains("┻━┻") })
    }

    @Test
    fun skinToneVariantsReturnSixOptionsWhenSupported() {
        val thumbsUp = EmojiKaomojiCatalog.emojis.first { it.emoji == "👍" }
        val variants = EmojiKaomojiCatalog.skinToneVariants(thumbsUp)
        assertEquals(6, variants.size)
        assertEquals("👍", variants.first())

        val fire = EmojiKaomojiCatalog.emojis.first { it.emoji == "🔥" }
        assertEquals(listOf("🔥"), EmojiKaomojiCatalog.skinToneVariants(fire))
    }

    @Test
    fun catalogGlyphsAreUniqueAndVictoryHandStripsVs16ForSkinTones() {
        val emojiGlyphs = EmojiKaomojiCatalog.emojis.map { it.emoji }
        assertEquals(emojiGlyphs.size, emojiGlyphs.distinct().size)

        val kaomojiTexts = EmojiKaomojiCatalog.kaomoji.map { it.text }
        assertEquals(kaomojiTexts.size, kaomojiTexts.distinct().size)

        val victory = EmojiKaomojiCatalog.emojis.first { it.emoji == "✌️" }
        val variants = EmojiKaomojiCatalog.skinToneVariants(victory)
        assertEquals(6, variants.size)
        assertEquals("✌️", variants.first())
        assertTrue(variants.drop(1).all { !it.contains('\uFE0F') })
    }

    @Test
    fun recentsStoreDeduplicatesCapsAt32AndPreservesComplexEmojis() {
        val complex = "👍🏽"
        var list = emptyList<String>()
        repeat(40) { i ->
            list = EmojiRecentsStore.recordRecent(list, "e$i")
        }
        assertEquals(EmojiRecentsStore.MAX_RECENTS, list.size)
        list = EmojiRecentsStore.recordRecent(list, complex)
        assertEquals(complex, list.first())
        assertEquals(EmojiRecentsStore.MAX_RECENTS, list.size)

        val roundTrip = EmojiRecentsStore.decode(EmojiRecentsStore.encode(list))
        assertEquals(list, roundTrip)
        assertTrue(EmojiRecentsStore.decode(null).isEmpty())
        assertTrue(EmojiRecentsStore.decode("").isEmpty())
    }
}
