package com.hydraboard.ime.dictionary

import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

data class AutoCorrectCandidate(
    val word: String,
    val distance: Double,
    val frequency: Int,
)

data class AutoCorrectUndoState(
    val rawWord: String,
    val correctedWord: String,
    val trailingSeparator: String,
)

/**
 * Spatial QWERTY tap-proximity autocorrect engine with weighted Damerau-Levenshtein distance,
 * Backspace-to-Undo tracking, and session-scoped undone-word suppression so an undone word
 * never re-autocorrects in a loop.
 */
class SpatialAutocorrectEngine(
    private val dictionary: DictionaryEngine,
) {
    private var lastAutoCorrectUndo: AutoCorrectUndoState? = null
    private val sessionSuppressedWords = HashSet<String>()

    fun pendingUndo(): AutoCorrectUndoState? = lastAutoCorrectUndo

    fun clearUndo() {
        lastAutoCorrectUndo = null
    }

    /**
     * Clears both pending undo state and session-suppressed words (called on field exit / destroy).
     */
    fun clearSession() {
        lastAutoCorrectUndo = null
        sessionSuppressedWords.clear()
    }

    fun recordAutoCorrect(rawWord: String, correctedWord: String, trailingSeparator: String) {
        if (rawWord == correctedWord) {
            lastAutoCorrectUndo = null
            return
        }
        lastAutoCorrectUndo = AutoCorrectUndoState(
            rawWord = rawWord,
            correctedWord = correctedWord,
            trailingSeparator = trailingSeparator,
        )
    }

    /**
     * Consumes the pending autocorrect undo and suppresses [AutoCorrectUndoState.rawWord]
     * for the rest of this input session so pressing Space again won't re-correct it.
     */
    fun consumeUndo(): AutoCorrectUndoState? {
        val current = lastAutoCorrectUndo ?: return null
        lastAutoCorrectUndo = null
        sessionSuppressedWords.add(current.rawWord.trim().lowercase(Locale.ROOT))
        return current
    }

    fun isSuppressedInSession(rawWord: String): Boolean =
        sessionSuppressedWords.contains(rawWord.trim().lowercase(Locale.ROOT))

    /**
     * Resolves the best replacement for [rawWord] on space/punctuation commit:
     * 1. User custom shortcut expansions always resolve (even if autocorrect is disabled or 1-char).
     * 2. Session-suppressed words (recently undone via Backspace) are never re-autocorrected.
     * 3. Spatial autocorrect resolves when [autocorrectEnabled] is true and [rawWord] is not exact.
     */
    fun bestCorrection(rawWord: String, autocorrectEnabled: Boolean): String? {
        val trimmed = rawWord.trim()
        if (trimmed.isEmpty()) return null

        // Exact shortcut expansion always takes top priority
        dictionary.lookupShortcut(trimmed)?.let { return it }

        if (!autocorrectEnabled || trimmed.length < 2) return null
        if (!trimmed.all { it.isLetter() || it == '\'' }) return null
        if (sessionSuppressedWords.contains(trimmed.lowercase(Locale.ROOT))) return null
        if (dictionary.containsExact(trimmed)) return null

        val top = rankedCorrections(trimmed, limit = 1).firstOrNull() ?: return null
        val maxThreshold = if (trimmed.length <= 3) 0.92 else 1.55
        if (top.distance > maxThreshold) return null
        if (top.frequency < MIN_AUTOCORRECT_FREQUENCY) return null
        return applyCasingPattern(rawWord = trimmed, target = top.word)
    }

    fun rankedCorrections(rawWord: String, limit: Int = 3): List<AutoCorrectCandidate> {
        val lower = rawWord.trim().lowercase(Locale.ROOT)
        if (lower.length < 2 || limit <= 0) return emptyList()
        if (!lower.all { it.isLetter() || it == '\'' }) return emptyList()

        val maxAllowed = if (lower.length <= 3) 1.25 else 2.0
        val candidates = dictionary.candidateWordsForCorrection(lower.length)
        val scored = ArrayList<AutoCorrectCandidate>(16)

        for ((word, freq) in candidates) {
            val targetLower = word.lowercase(Locale.ROOT)
            if (targetLower == lower) continue
            if (abs(targetLower.length - lower.length) > 1) continue

            val dist = weightedDamerauDistance(lower, targetLower)
            if (dist <= maxAllowed) {
                scored.add(AutoCorrectCandidate(word = word, distance = dist, frequency = freq))
            }
        }

        return scored
            .sortedWith(
                compareBy<AutoCorrectCandidate> { it.distance - (it.frequency / 45_000.0) }
                    .thenByDescending { it.frequency }
            )
            .take(limit)
    }

    companion object {
        private const val MIN_AUTOCORRECT_FREQUENCY = 1000

        private val KEY_COORDS: Map<Char, Pair<Double, Double>> = mapOf(
            'q' to (0.0 to 0.0), 'w' to (1.0 to 0.0), 'e' to (2.0 to 0.0), 'r' to (3.0 to 0.0),
            't' to (4.0 to 0.0), 'y' to (5.0 to 0.0), 'u' to (6.0 to 0.0), 'i' to (7.0 to 0.0),
            'o' to (8.0 to 0.0), 'p' to (9.0 to 0.0),
            'a' to (0.5 to 1.0), 's' to (1.5 to 1.0), 'd' to (2.5 to 1.0), 'f' to (3.5 to 1.0),
            'g' to (4.5 to 1.0), 'h' to (5.5 to 1.0), 'j' to (6.5 to 1.0), 'k' to (7.5 to 1.0),
            'l' to (8.5 to 1.0),
            'z' to (1.5 to 2.0), 'x' to (2.5 to 2.0), 'c' to (3.5 to 2.0), 'v' to (4.5 to 2.0),
            'b' to (5.5 to 2.0), 'n' to (6.5 to 2.0), 'm' to (7.5 to 2.0),
        )

        fun substitutionCost(a: Char, b: Char): Double {
            val la = a.lowercaseChar()
            val lb = b.lowercaseChar()
            if (la == lb) return 0.0
            val pa = KEY_COORDS[la]
            val pb = KEY_COORDS[lb]
            if (pa == null || pb == null) return 1.0
            val dist = hypot(pa.first - pb.first, pa.second - pb.second)
            return when {
                dist <= 1.25 -> 0.45 // immediate neighbor key slip
                dist <= 2.10 -> 0.78 // near-neighbor slip
                else -> 1.0
            }
        }

        fun weightedDamerauDistance(a: String, b: String): Double {
            val sa = a.lowercase(Locale.ROOT)
            val sb = b.lowercase(Locale.ROOT)
            val n = sa.length
            val m = sb.length
            if (n == 0) return m.toDouble()
            if (m == 0) return n.toDouble()

            val dp = Array(n + 1) { DoubleArray(m + 1) }
            for (i in 0..n) dp[i][0] = i.toDouble()
            for (j in 0..m) dp[0][j] = j.toDouble()

            for (i in 1..n) {
                for (j in 1..m) {
                    val subCost = substitutionCost(sa[i - 1], sb[j - 1])
                    var best = min(
                        min(dp[i - 1][j] + 0.9, dp[i][j - 1] + 0.9),
                        dp[i - 1][j - 1] + subCost,
                    )
                    if (i > 1 && j > 1 && sa[i - 1] == sb[j - 2] && sa[i - 2] == sb[j - 1]) {
                        best = min(best, dp[i - 2][j - 2] + 0.55)
                    }
                    dp[i][j] = best
                }
            }
            return dp[n][m]
        }

        fun applyCasingPattern(rawWord: String, target: String): String {
            if (rawWord.isEmpty() || target.isEmpty()) return target
            return when {
                rawWord.length > 1 && rawWord.all { !it.isLetter() || it.isUpperCase() } ->
                    target.uppercase(Locale.ROOT)
                rawWord.first().isUpperCase() ->
                    target.replaceFirstChar { it.titlecase(Locale.ROOT) }
                else -> target
            }
        }
    }
}
