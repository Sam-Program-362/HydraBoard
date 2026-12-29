package com.hydraboard.ime.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Locale
import java.util.UUID

private val Context.customDictDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "hydraboard_custom_dictionary"
)

data class CustomDictionaryEntry(
    val id: String,
    val word: String,
    val shortcut: String = "",
)

/**
 * On-device repository for user-defined custom dictionary words and text shortcuts.
 * Stored as an escaped line-delimited table in app-private Preferences DataStore.
 */
class CustomDictionaryRepository(private val context: Context) {
    private object Keys {
        val ENTRIES_BLOB = stringPreferencesKey("custom_entries_v1")
    }

    val entriesFlow: Flow<List<CustomDictionaryEntry>> = context.customDictDataStore.data.map { prefs ->
        decodeEntries(prefs[Keys.ENTRIES_BLOB].orEmpty())
    }

    suspend fun addEntry(rawWord: String, rawShortcut: String = ""): Boolean {
        val word = rawWord.trim().take(MAX_WORD_LEN)
        val shortcut = rawShortcut.trim().lowercase(Locale.ROOT).take(MAX_SHORTCUT_LEN)
        if (word.isEmpty()) return false

        context.customDictDataStore.edit { prefs ->
            val current = decodeEntries(prefs[Keys.ENTRIES_BLOB].orEmpty()).toMutableList()
            current.removeAll {
                it.word.equals(word, ignoreCase = true) ||
                    (shortcut.isNotEmpty() && it.shortcut.equals(shortcut, ignoreCase = true))
            }
            if (current.size >= MAX_ENTRIES) {
                current.removeAt(current.lastIndex)
            }
            current.add(0, CustomDictionaryEntry(id = UUID.randomUUID().toString(), word = word, shortcut = shortcut))
            prefs[Keys.ENTRIES_BLOB] = encodeEntries(current)
        }
        return true
    }

    suspend fun removeEntry(id: String) {
        context.customDictDataStore.edit { prefs ->
            val current = decodeEntries(prefs[Keys.ENTRIES_BLOB].orEmpty())
            val filtered = current.filterNot { it.id == id }
            prefs[Keys.ENTRIES_BLOB] = encodeEntries(filtered)
        }
    }

    suspend fun readAllEntries(): List<CustomDictionaryEntry> = entriesFlow.first()

    suspend fun replaceAllEntries(entries: List<CustomDictionaryEntry>) {
        val clean = entries
            .mapNotNull { entry ->
                val word = entry.word.trim().take(MAX_WORD_LEN)
                if (word.isEmpty()) null
                else CustomDictionaryEntry(
                    id = entry.id.ifBlank { UUID.randomUUID().toString() },
                    word = word,
                    shortcut = entry.shortcut.trim().lowercase(Locale.ROOT).take(MAX_SHORTCUT_LEN),
                )
            }
            .distinctBy { it.word.lowercase(Locale.ROOT) }
            .take(MAX_ENTRIES)
        context.customDictDataStore.edit { prefs ->
            prefs[Keys.ENTRIES_BLOB] = encodeEntries(clean)
        }
    }

    companion object {
        const val MAX_WORD_LEN = 128
        const val MAX_SHORTCUT_LEN = 32
        const val MAX_ENTRIES = 1000

        private fun escapeField(value: String): String =
            value
                .replace("\\", "\\\\")
                .replace("\t", "\\t")
                .replace("\n", "\\n")
                .replace("\r", "\\r")

        private fun unescapeField(value: String): String {
            val sb = StringBuilder(value.length)
            var i = 0
            while (i < value.length) {
                val c = value[i]
                if (c == '\\' && i + 1 < value.length) {
                    when (value[i + 1]) {
                        't' -> sb.append('\t')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        '\\' -> sb.append('\\')
                        else -> sb.append(value[i + 1])
                    }
                    i += 2
                } else {
                    sb.append(c)
                    i++
                }
            }
            return sb.toString()
        }

        internal fun encodeEntries(entries: List<CustomDictionaryEntry>): String =
            entries.take(MAX_ENTRIES).joinToString("\n") { entry ->
                "${escapeField(entry.id)}\t${escapeField(entry.word)}\t${escapeField(entry.shortcut)}"
            }

        internal fun decodeEntries(blob: String): List<CustomDictionaryEntry> {
            if (blob.isBlank()) return emptyList()
            return blob.lineSequence().mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size < 2) return@mapNotNull null
                val id = unescapeField(parts[0])
                val word = unescapeField(parts[1])
                val shortcut = if (parts.size >= 3) unescapeField(parts[2]) else ""
                if (id.isBlank() || word.isBlank()) null else CustomDictionaryEntry(id, word, shortcut)
            }.take(MAX_ENTRIES).toList()
        }
    }
}
