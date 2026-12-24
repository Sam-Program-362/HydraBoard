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
 * Pure-Kotlin, extension-ready offline dictionary engine optimized for 35K+ words
 * with sub-millisecond prefix & length-bucketed lookup.
 */
class DictionaryEngine {
    private val baseWords = ConcurrentHashMap<String, Int>()
    private val bigrams = ConcurrentHashMap<String, List<String>>()
    private val emojiMap = ConcurrentHashMap<String, String>()
    private val customWords = ConcurrentHashMap<String, String>() // lower -> original casing
    private val customShortcuts = ConcurrentHashMap<String, String>() // lower shortcut -> expansion
    private val learnedWords = ConcurrentHashMap<String, Int>()

    // Pre-sorted lookup indexes rebuilt after bulk dictionary load/register
    @Volatile
    private var lengthBuckets: Map<Int, List<Pair<String, Int>>> = emptyMap()

    @Volatile
    private var prefix2Buckets: Map<String, List<Pair<String, Int>>> = emptyMap()

    @Volatile
    private var prefix1Buckets: Map<Char, List<Pair<String, Int>>> = emptyMap()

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
            rebuildIndexes()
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
        rebuildIndexes()
    }

    private fun rebuildIndexes() {
        val byLen = HashMap<Int, ArrayList<Pair<String, Int>>>()
        val byP1 = HashMap<Char, ArrayList<Pair<String, Int>>>()
        val byP2 = HashMap<String, ArrayList<Pair<String, Int>>>()

        baseWords.forEach { (word, score) ->
            val pair = word to score
            byLen.getOrPut(word.length) { ArrayList() }.add(pair)
            if (word.isNotEmpty()) {
                byP1.getOrPut(word[0]) { ArrayList() }.add(pair)
            }
            if (word.length >= 2) {
                byP2.getOrPut(word.substring(0, 2)) { ArrayList() }.add(pair)
            }
        }

        val scoreDesc = compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first }
        lengthBuckets = byLen.mapValues { (_, list) ->
            list.sortedWith(scoreDesc)
        }
        prefix1Buckets = byP1.mapValues { (_, list) ->
            list.sortedWith(scoreDesc).take(MAX_PREFIX_BUCKET)
        }
        prefix2Buckets = byP2.mapValues { (_, list) ->
            list.sortedWith(scoreDesc)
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

    fun baseWordCount(): Int = baseWords.size

    fun containsExact(word: String): Boolean {
        val lower = word.lowercase(Locale.ROOT)
        return customWords.containsKey(lower) ||
            baseWords.containsKey(lower) ||
            (learnedWords[lower] ?: 0) >= 2
    }

    fun lookupShortcut(token: String): String? = customShortcuts[token.lowercase(Locale.ROOT)]

    fun lookupExactEmoji(word: String): String? {
        val lower = word.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return null
        return emojiMap[lower]
    }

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
        val candidates = ArrayList<RankedWord>(limit * 3)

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

        // Indexed O(bucket) scan instead of scanning all 35K words
        val bucket = if (lower.length >= 2) {
            prefix2Buckets[lower.substring(0, 2)].orEmpty()
        } else {
            prefix1Buckets[lower[0]].orEmpty()
        }

        var addedFromBase = 0
        for ((k, score) in bucket) {
            if (k.startsWith(lower) && !customWords.containsKey(k)) {
                val exactBoost = if (k == lower) 5_000 else 0
                candidates.add(RankedWord(k, score + exactBoost))
                addedFromBase++
                if (addedFromBase >= limit * 4) break
            }
        }

        return candidates
            .sortedWith(compareByDescending<RankedWord> { it.score }.thenBy { it.word.length })
            .distinctBy { it.word.lowercase(Locale.ROOT) }
            .take(limit)
    }

    fun candidateWordsForCorrection(length: Int): List<Pair<String, Int>> {
        val minLen = (length - 1).coerceAtLeast(1)
        val maxLen = length + 1
        val result = ArrayList<Pair<String, Int>>(512)
        customWords.forEach { (k, orig) ->
            if (k.length in (length - 2)..(length + 2)) result.add(orig to 25_000)
        }
        learnedWords.forEach { (k, count) ->
            if (count >= 2 && k.length in (length - 2)..(length + 2) && !customWords.containsKey(k)) {
                result.add(k to (11_000 + count * 20))
            }
        }
        for (len in minLen..maxLen) {
            val bucket = lengthBuckets[len].orEmpty()
            val cap = if (len == length) MAX_SAME_LEN_CANDIDATES else MAX_ADJ_LEN_CANDIDATES
            val limit = minOf(bucket.size, cap)
            for (i in 0 until limit) {
                val pair = bucket[i]
                if (!customWords.containsKey(pair.first)) {
                    result.add(pair)
                }
            }
        }
        return result
    }

    companion object {
        const val MAX_LEARNED_WORDS = 2000
        private const val MAX_PREFIX_BUCKET = 80
        private const val MAX_SAME_LEN_CANDIDATES = 1200
        private const val MAX_ADJ_LEN_CANDIDATES = 600

        fun withMinimalJvmDefaults(): DictionaryEngine = DictionaryEngine().apply {
            registerWords(
                mapOf(
                    "the" to 10000, "to" to 9900, "and" to 9800, "you" to 9700, "that" to 9600,
                    "for" to 9500, "hello" to 9200, "world" to 9100, "type" to 9000, "typing" to 8900,
                    "name" to 8900, "sam" to 7600, "make" to 7060, "same" to 6178,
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
