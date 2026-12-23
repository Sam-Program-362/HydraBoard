package com.hydraboard.ime.dictionary

import android.content.Context
import com.hydraboard.ime.data.CustomDictionaryEntry
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class RankedWord(
    val word: String,
    val score: Int,
    val isCustom: Boolean = false,
)

/**
 * Pure-Kotlin, extension-ready offline dictionary engine.
 * Combines:
 * 1. Base frequency dictionary (loaded from bundled assets or extension `.hbx` packs)
 * 2. Bigram next-word table
 * 3. Contextual emoji keyword map
 * 4. User Custom Dictionary (words + shortcuts — highest precedence)
 * 5. On-device Learned Words (strictly suppressed in password/sensitive fields)
 */
class DictionaryEngine {
    private val baseWords = ConcurrentHashMap<String, Int>()
    private val bigrams = ConcurrentHashMap<String, List<String>>()
    private val emojiMap = ConcurrentHashMap<String, String>()
    private val customWords = ConcurrentHashMap<String, String>() // lower -> original casing
    private val customShortcuts = ConcurrentHashMap<String, String>() // lower shortcut -> expansion
    private val learnedWords = ConcurrentHashMap<String, Int>()

    @Volatile
    private var loadedFromAssets: Boolean = false

    fun loadDefaultAssets(context: Context) {
        if (loadedFromAssets) return
        synchronized(this) {
            if (loadedFromAssets) return
            runCatching {
                context.assets.open("dictionaries/en_us_freq.tsv").bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        val tab = line.indexOf('\t')
                        if (tab > 0) {
                            val word = line.substring(0, tab).trim().lowercase(Locale.ROOT)
                            val score = line.substring(tab + 1).trim().toIntOrNull() ?: 100
                            if (word.isNotEmpty()) baseWords[word] = score
                        }
                    }
                }
            }
            runCatching {
                context.assets.open("dictionaries/en_us_bigrams.tsv").bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        val tab = line.indexOf('\t')
                        if (tab > 0) {
                            val prev = line.substring(0, tab).trim().lowercase(Locale.ROOT)
                            val nexts = line.substring(tab + 1).split(',').map { it.trim() }.filter { it.isNotEmpty() }
                            if (prev.isNotEmpty() && nexts.isNotEmpty()) bigrams[prev] = nexts
                        }
                    }
                }
            }
            runCatching {
                context.assets.open("dictionaries/en_us_emoji.tsv").bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        val tab = line.indexOf('\t')
                        if (tab > 0) {
                            val kw = line.substring(0, tab).trim().lowercase(Locale.ROOT)
                            val em = line.substring(tab + 1).trim()
                            if (kw.isNotEmpty() && em.isNotEmpty()) emojiMap[kw] = em
                        }
                    }
                }
            }
            loadedFromAssets = baseWords.isNotEmpty()
        }
    }

    /**
     * Allows pure JVM tests or `.hbx` language extensions to register words, bigrams, and emoji keywords.
     */
    fun registerWords(words: Map<String, Int>) {
        words.forEach { (w, score) ->
            val key = w.trim().lowercase(Locale.ROOT)
            if (key.isNotEmpty()) {
                val existing = baseWords[key]
                if (existing == null || score > existing) {
                    baseWords[key] = score
                }
            }
        }
    }

    fun registerBigrams(pairs: Map<String, List<String>>) {
        pairs.forEach { (prev, nexts) ->
            val key = prev.trim().lowercase(Locale.ROOT)
            if (key.isNotEmpty() && nexts.isNotEmpty()) {
                bigrams[key] = nexts
            }
        }
    }

    fun registerEmojiKeywords(mappings: Map<String, String>) {
        mappings.forEach { (kw, emoji) ->
            val key = kw.trim().lowercase(Locale.ROOT)
            if (key.isNotEmpty() && emoji.isNotEmpty()) {
                emojiMap[key] = emoji
            }
        }
    }

    fun updateCustomEntries(entries: List<CustomDictionaryEntry>) {
        customWords.clear()
        customShortcuts.clear()
        entries.forEach { entry ->
            val word = entry.word.trim()
            if (word.isNotEmpty()) {
                customWords[word.lowercase(Locale.ROOT)] = word
            }
            val shortcut = entry.shortcut.trim().lowercase(Locale.ROOT)
            if (shortcut.isNotEmpty() && word.isNotEmpty()) {
                customShortcuts[shortcut] = word
            }
        }
    }

    /**
     * Records a typed word in the on-device learned vocabulary.
     * Strictly suppressed when [isSensitiveField] is true or [learningEnabled] is false.
     */
    fun recordLearnedWord(word: String, isSensitiveField: Boolean, learningEnabled: Boolean) {
        if (isSensitiveField || !learningEnabled) return
        val clean = word.trim()
        if (clean.length !in 2..48) return
        if (!clean.all { it.isLetter() || it == '\'' }) return
        val lower = clean.lowercase(Locale.ROOT)
        if (learnedWords.size >= MAX_LEARNED_WORDS && !learnedWords.containsKey(lower)) return
        val nextCount = (learnedWords[lower] ?: 0) + 1
        learnedWords[lower] = nextCount.coerceAtMost(500)
    }

    fun learnedWordCount(): Int = learnedWords.size

    fun containsExact(word: String): Boolean {
        val lower = word.lowercase(Locale.ROOT)
        return customWords.containsKey(lower) ||
            baseWords.containsKey(lower) ||
            (learnedWords[lower] ?: 0) >= 2
    }

    fun lookupShortcut(token: String): String? = customShortcuts[token.lowercase(Locale.ROOT)]

    fun lookupEmoji(wordOrPrefix: String): String? {
        val lower = wordOrPrefix.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return null
        emojiMap[lower]?.let { return it }
        if (lower.length >= 3) {
            emojiMap.entries.firstOrNull { it.key.startsWith(lower) }?.let { return it.value }
        }
        return null
    }

    fun nextWordPredictions(previousWord: String, limit: Int): List<String> {
        if (limit <= 0) return emptyList()
        val prev = previousWord.trim().lowercase(Locale.ROOT)
        val fromBigram = if (prev.isNotEmpty()) bigrams[prev].orEmpty() else emptyList()
        if (fromBigram.size >= limit) return fromBigram.take(limit)
        val fallback = listOf("the", "to", "and", "is", "you", "for", "that", "in")
        return (fromBigram + fallback).distinct().take(limit)
    }

    fun prefixMatches(prefix: String, limit: Int): List<RankedWord> {
        if (prefix.isEmpty() || limit <= 0) return emptyList()
        val lower = prefix.lowercase(Locale.ROOT)
        val candidates = ArrayList<RankedWord>()

        customWords.forEach { (k, orig) ->
            if (k.startsWith(lower)) {
                val boost = if (k == lower) 50_000 else 30_000
                candidates.add(RankedWord(orig, boost, isCustom = true))
            }
        }
        learnedWords.forEach { (k, count) ->
            if (count >= 2 && k.startsWith(lower) && !customWords.containsKey(k)) {
                candidates.add(RankedWord(k, 12_000 + count * 20))
            }
        }
        baseWords.forEach { (k, score) ->
            if (k.startsWith(lower) && !customWords.containsKey(k)) {
                val exactBoost = if (k == lower) 5_000 else 0
                candidates.add(RankedWord(k, score + exactBoost))
            }
        }

        return candidates
            .sortedWith(compareByDescending<RankedWord> { it.score }.thenBy { it.word.length })
            .distinctBy { it.word.lowercase(Locale.ROOT) }
            .take(limit)
    }

    fun candidateWordsForCorrection(length: Int): List<Pair<String, Int>> {
        val minLen = (length - 2).coerceAtLeast(1)
        val maxLen = length + 2
        val result = ArrayList<Pair<String, Int>>(256)
        customWords.forEach { (k, orig) ->
            if (k.length in minLen..maxLen) result.add(orig to 25_000)
        }
        learnedWords.forEach { (k, count) ->
            if (count >= 2 && k.length in minLen..maxLen && !customWords.containsKey(k)) {
                result.add(k to (11_000 + count * 20))
            }
        }
        baseWords.forEach { (k, score) ->
            if (k.length in minLen..maxLen && !customWords.containsKey(k)) {
                result.add(k to score)
            }
        }
        return result
    }

    companion object {
        const val MAX_LEARNED_WORDS = 2000

        fun withMinimalJvmDefaults(): DictionaryEngine = DictionaryEngine().apply {
            registerWords(
                mapOf(
                    "the" to 10000, "to" to 9900, "and" to 9800, "you" to 9700, "that" to 9600,
                    "for" to 9500, "hello" to 9200, "world" to 9100, "type" to 9000, "typing" to 8900,
                    "receive" to 8800, "believe" to 8700, "happy" to 8600, "love" to 8500,
                    "thanks" to 8400, "morning" to 8300, "coffee" to 8200, "keyboard" to 8100,
                    "good" to 8000, "great" to 7900, "awesome" to 7800, "fire" to 7700,
                    "project" to 7600, "today" to 7500, "tomorrow" to 7400, "friend" to 7300,
                )
            )
            registerBigrams(
                mapOf(
                    "good" to listOf("morning", "night", "job", "idea"),
                    "thank" to listOf("you", "goodness"),
                    "to" to listOf("the", "be", "do", "you"),
                )
            )
            registerEmojiKeywords(
                mapOf(
                    "happy" to "😊", "love" to "❤️", "fire" to "🔥",
                    "coffee" to "☕", "thanks" to "🙏", "good" to "👍",
                )
            )
        }
    }
}
